import SwiftUI
import Security

@main
struct GTADevControllerApp: App {
    var body: some Scene { WindowGroup { ContentView() } }
}

struct Workflow: Decodable, Identifiable {
    let id: Int
    let name: String
    let path: String
    let state: String
}

struct WorkflowResponse: Decodable { let workflows: [Workflow] }
struct WorkflowRun: Decodable { let id: Int; let status: String; let conclusion: String?; let display_title: String }
struct WorkflowRunsResponse: Decodable { let workflow_runs: [WorkflowRun] }

enum GitHubError: LocalizedError {
    case badURL, http(Int, String), invalidResponse
    var errorDescription: String? {
        switch self {
        case .badURL: return "Некорректный адрес GitHub API."
        case .http(let code, let message): return "GitHub HTTP \(code): \(message)"
        case .invalidResponse: return "Не удалось прочитать ответ GitHub."
        }
    }
}

final class GitHubClient {
    let token: String
    init(token: String) { self.token = token.trimmingCharacters(in: .whitespacesAndNewlines) }
    func request<T: Decodable>(_ path: String, method: String = "GET", body: [String: Any]? = nil) async throws -> T {
        guard let url = URL(string: "https://api.github.com" + path) else { throw GitHubError.badURL }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("2022-11-28", forHTTPHeaderField: "X-GitHub-Api-Version")
        req.setValue("GTA-Dev-Controller-iOS", forHTTPHeaderField: "User-Agent")
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let (data, response) = try await URLSession.shared.data(for: req)
        guard let http = response as? HTTPURLResponse else { throw GitHubError.invalidResponse }
        guard (200...299).contains(http.statusCode) else {
            let message = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])?["message"] as? String ?? "Неизвестная ошибка"
            throw GitHubError.http(http.statusCode, message)
        }
        if T.self == EmptyResponse.self { return EmptyResponse() as! T }
        return try JSONDecoder().decode(T.self, from: data)
    }
    func workflows(repo: String) async throws -> [Workflow] {
        let parts = repo.split(separator: "/")
        guard parts.count == 2 else { throw GitHubError.badURL }
        let result: WorkflowResponse = try await request("/repos/\(parts[0])/\(parts[1])/actions/workflows?per_page=100")
        return result.workflows.filter { $0.state == "active" }
    }
    func dispatch(repo: String, workflow: Int, branch: String, task: String, cycle: Int, total: Int, requestID: String) async throws {
        let parts = repo.split(separator: "/")
        guard parts.count == 2, let url = URL(string: "https://api.github.com/repos/\(parts[0])/\(parts[1])/actions/workflows/\(workflow)/dispatches") else { throw GitHubError.badURL }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("2022-11-28", forHTTPHeaderField: "X-GitHub-Api-Version")
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: ["ref": branch, "inputs": ["task": task, "cycle": String(cycle), "total_cycles": String(total), "request_id": requestID]])
        let (_, response) = try await URLSession.shared.data(for: req)
        guard let http = response as? HTTPURLResponse else { throw GitHubError.invalidResponse }
        guard http.statusCode == 204 else { throw GitHubError.http(http.statusCode, "Запуск workflow отклонён. Проверь inputs task/cycle/total_cycles и права токена.") }
    }
    func workflowRuns(repo: String, workflow: Int, branch: String) async throws -> [WorkflowRun] {
        let parts = repo.split(separator: "/")
        guard parts.count == 2, let encoded = branch.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) else { throw GitHubError.badURL }
        let result: WorkflowRunsResponse = try await request("/repos/\(parts[0])/\(parts[1])/actions/workflows/\(workflow)/runs?event=workflow_dispatch&branch=\(encoded)&per_page=20")
        return result.workflow_runs
    }
    func latestRunID(repo: String, workflow: Int, branch: String) async throws -> Int {
        return try await workflowRuns(repo: repo, workflow: workflow, branch: branch).map(\.id).max() ?? 0
    }
    func waitForNewRun(repo: String, workflow: Int, branch: String, after: Int, requestID: String) async throws -> Int {
        let expected = "GTA Dev Controller · \(requestID)"
        for _ in 0..<225 {
            let runs = try await workflowRuns(repo: repo, workflow: workflow, branch: branch)
            if let match = runs.first(where: { $0.id > after && $0.display_title == expected }) { return match.id }
            try await Task.sleep(nanoseconds: 8_000_000_000)
        }
        throw GitHubError.http(408, "GitHub не создал запуск с ID \(requestID) за 30 минут. Проверь Actions.")
    }
    func waitForCompletion(repo: String, runID: Int) async throws -> String {
        let parts = repo.split(separator: "/")
        guard parts.count == 2 else { throw GitHubError.badURL }
        for _ in 0..<2160 {
            let run: WorkflowRun = try await request("/repos/\(parts[0])/\(parts[1])/actions/runs/\(runID)")
            if run.status == "completed" { return run.conclusion ?? "unknown" }
            try await Task.sleep(nanoseconds: 10_000_000_000)
        }
        throw GitHubError.http(408, "Workflow не завершился за 6 часов.")
    }
}
struct EmptyResponse: Decodable {}

enum TokenStore {
    static let service = "com.dogbob2629.gtadevcontroller"
    static func save(_ token: String) {
        let data = Data(token.utf8)
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service]
        SecItemDelete(query as CFDictionary)
        var item = query; item[kSecValueData as String] = data
        SecItemAdd(item as CFDictionary, nil)
    }
    static func load() -> String {
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecReturnData as String: true, kSecMatchLimit as String: kSecMatchLimitOne]
        var result: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess, let data = result as? Data else { return "" }
        return String(data: data, encoding: .utf8) ?? ""
    }
}

struct ContentView: View {
    @State private var token = TokenStore.load()
    @State private var repo = "dogbob2629-stack/GTA-6"
    @State private var branch = "main"
    @State private var task = "Работай над dogbob2629-stack/GTA-6 (Vice Coast), Godot 4.4.1 / GDScript. Изучи README.md, GAME_SCOPE.md, GAME_SYSTEMS.md, SYSTEM_PROGRESS.md, актуальные исходники и историю коммитов. Выбери одну полезную незавершённую игровую задачу, не повторяй уже сделанное, реализуй её без заглушек и без удаления функций, добавь регрессионные smoke-тесты, запусти все проверки Godot, исправь ошибки и проверь diff. Обновляй прогресс только по подтверждённой реализации. Если workflow не умеет писать код с ИИ, честно выполни только проверки."
    @State private var workflows: [Workflow] = []
    @State private var selectedID: Int?
    @State private var cycles = 1
    @State private var status = "Готово к подключению"
    @State private var busy = false
    @State private var stopRequested = false
    @State private var alertText: String?
    private let bg = Color(red: 0.035, green: 0.065, blue: 0.12)
    var body: some View {
        NavigationStack {
            ZStack {
                bg.ignoresSafeArea()
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        VStack(alignment: .leading, spacing: 5) {
                            Text("GTA DEV CONTROLLER").font(.system(size: 25, weight: .black, design: .rounded)).foregroundStyle(.white)
                            Text("iOS • GitHub Actions • Vice Coast").font(.subheadline).foregroundStyle(.cyan)
                        }.padding(.top, 12)
                        section("ПОДКЛЮЧЕНИЕ") {
                            SecureField("GitHub token", text: $token).textInputAutocapitalization(.never).autocorrectionDisabled()
                            TextField("owner/repository", text: $repo).textInputAutocapitalization(.never).autocorrectionDisabled()
                            TextField("Ветка", text: $branch).textInputAutocapitalization(.never)
                            Button(action: loadWorkflows) { label("Проверить подключение", icon: "arrow.triangle.2.circlepath") }.disabled(busy || token.isEmpty)
                        }
                        section("ЗАДАЧА") {
                            if workflows.isEmpty {
                                Text("Сначала загрузи список workflow.").foregroundStyle(.secondary)
                            } else {
                                Picker("Workflow", selection: $selectedID) {
                                    ForEach(workflows) { w in Text("\(w.name) · \(w.path)").tag(Optional(w.id)) }
                                }.pickerStyle(.menu).tint(.cyan)
                            }
                            TextEditor(text: $task).frame(minHeight: 125).scrollContentBackground(.hidden).padding(7).background(Color.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 12))
                            Stepper("Количество запусков: \(cycles)", value: $cycles, in: 1...20)
                            Button(action: startRun) { label("ЗАПУСТИТЬ WORKFLOW", icon: "play.fill") }.disabled(busy || selectedID == nil || task.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                            if busy {
                                Button(action: stopCycles) { Label("ОСТАНОВИТЬ ПОСЛЕ ТЕКУЩЕГО ЗАПУСКА", systemImage: "stop.fill").font(.subheadline).frame(maxWidth: .infinity).padding(12).background(Color.red.opacity(0.85), in: RoundedRectangle(cornerRadius: 12)) }
                                    .foregroundStyle(.white)
                            }
                        }
                        section("СОСТОЯНИЕ") {
                            HStack { if busy { ProgressView().tint(.cyan) }; Text(status).foregroundStyle(.white).fontWeight(.medium) }
                            Text("Токен хранится в iOS Keychain. Приложение не создаёт ИИ-код само: выбранный workflow должен поддерживать inputs task, cycle и total_cycles.").font(.footnote).foregroundStyle(.secondary)
                        }
                    }.padding(.horizontal, 16).padding(.bottom, 28)
                }
            }
            .toolbar(.hidden, for: .navigationBar)
            .alert("Сообщение", isPresented: Binding(get: { alertText != nil }, set: { if !$0 { alertText = nil } })) { Button("OK", role: .cancel) {} } message: { Text(alertText ?? "") }
        }.preferredColorScheme(.dark)
    }
    @ViewBuilder private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title).font(.caption.weight(.bold)).tracking(1.3).foregroundStyle(.cyan)
            content()
        }.padding(16).frame(maxWidth: .infinity, alignment: .leading).background(Color(red: 0.07, green: 0.11, blue: 0.18), in: RoundedRectangle(cornerRadius: 18)).overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.white.opacity(0.08)))
    }
    private func label(_ text: String, icon: String) -> some View {
        Label(text, systemImage: icon).font(.headline).frame(maxWidth: .infinity).padding(13).background(Color.blue, in: RoundedRectangle(cornerRadius: 12))
    }
    private func loadWorkflows() {
        busy = true; status = "Подключаюсь к GitHub…"; TokenStore.save(token)
        Task {
            do {
                let client = GitHubClient(token: token)
                let _: UserResponse = try await client.request("/user")
                let found = try await client.workflows(repo: repo)
                await MainActor.run {
                    workflows = found; selectedID = found.first?.id
                    status = "Подключено. Workflow: \(found.count)"
                    if found.isEmpty { alertText = "В репозитории нет активных workflow." }
                    busy = false
                }
            } catch { await MainActor.run { status = "Ошибка подключения"; alertText = error.localizedDescription; busy = false } }
        }
    }
    private func stopCycles() {
        stopRequested = true
        status = "Остановка запрошена. Текущий Workflow завершится, новые циклы не отправятся."
    }
    private func startRun() {
        guard let id = selectedID else { return }
        busy = true; stopRequested = false; status = "Подготавливаю последовательный запуск…"
        let total = cycles
        let selectedRepo = repo
        let selectedBranch = branch
        let selectedTask = task
        Task {
            do {
                let client = GitHubClient(token: token)
                var baseline = try await client.latestRunID(repo: selectedRepo, workflow: id, branch: selectedBranch)
                var completed = 0
                for i in 1...total {
                    let shouldStop = await MainActor.run { stopRequested }
                    if shouldStop { break }
                    await MainActor.run { status = "Отправляю цикл \(i)/\(total)…" }
                    let requestID = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
                    try await client.dispatch(repo: selectedRepo, workflow: id, branch: selectedBranch, task: selectedTask, cycle: i, total: total, requestID: requestID)
                    await MainActor.run { status = "Цикл \(i)/\(total): жду запуска GitHub Actions…" }
                    let runID = try await client.waitForNewRun(repo: selectedRepo, workflow: id, branch: selectedBranch, after: baseline, requestID: requestID)
                    baseline = runID
                    await MainActor.run { status = "Цикл \(i)/\(total): выполняется GitHub run #\(runID)…" }
                    let conclusion = try await client.waitForCompletion(repo: selectedRepo, runID: runID)
                    guard conclusion == "success" else {
                        throw GitHubError.http(422, "Цикл \(i) завершился: \(conclusion). Следующие циклы остановлены.")
                    }
                    completed = i
                    await MainActor.run { status = "Успешно завершено: \(completed)/\(total)" }
                }
                await MainActor.run {
                    status = stopRequested ? "Остановлено после \(completed) циклов." : "Готово: успешно завершено \(completed)/\(total) циклов."
                    busy = false
                }
            } catch {
                await MainActor.run { status = "Цикл остановлен из-за ошибки"; alertText = error.localizedDescription; busy = false }
            }
        }
    }
}
struct UserResponse: Decodable { let login: String }
