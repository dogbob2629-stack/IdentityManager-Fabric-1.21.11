import SwiftUI
import Network
import UIKit

@main
struct IdentityManagerApp: App {
    var body: some Scene {
        WindowGroup { ContentView() }
    }
}

struct ContentView: View {
    @State private var nickname = UserDefaults.standard.string(forKey: "im.nickname") ?? ""
    @State private var server = ""
    @State private var port = "25565"
    @State private var status = "Введите адрес сервера и нажмите «Проверить»."
    @State private var checking = false
    @State private var showAbout = false

    private var uuid: String {
        let key = "im.install.uuid"
        if let saved = UserDefaults.standard.string(forKey: key) { return saved }
        let value = UUID().uuidString.lowercased()
        UserDefaults.standard.set(value, forKey: key)
        return value
    }

    var body: some View {
        NavigationStack {
            ZStack {
                LinearGradient(colors: [Color(red: 0.035, green: 0.055, blue: 0.12), Color(red: 0.10, green: 0.08, blue: 0.23)], startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 18) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("IDENTITY").font(.system(size: 13, weight: .black, design: .rounded)).tracking(4).foregroundStyle(.cyan)
                            Text("IdentityManager").font(.system(size: 30, weight: .bold, design: .rounded)).foregroundStyle(.white)
                            Text("Помощник для Minecraft Java / Bedrock").font(.subheadline).foregroundStyle(.white.opacity(0.65))
                        }.frame(maxWidth: .infinity, alignment: .leading).padding(.top, 12)

                        panel("ПРОФИЛЬ ИГРОКА", icon: "person.crop.circle") {
                            TextField("Твой игровой ник", text: $nickname).textInputAutocapitalization(.never).autocorrectionDisabled().padding(12).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
                                .onChange(of: nickname) { value in UserDefaults.standard.set(value, forKey: "im.nickname") }
                            VStack(alignment: .leading, spacing: 5) {
                                Text("Локальный ID устройства").font(.caption).foregroundStyle(.white.opacity(0.55))
                                Text(uuid).font(.system(.footnote, design: .monospaced)).foregroundStyle(.cyan).textSelection(.enabled)
                            }
                            Button { UIPasteboard.general.string = uuid } label: { Label("Копировать ID", systemImage: "doc.on.doc").frame(maxWidth: .infinity) }.buttonStyle(PrimaryButton())
                        }

                        panel("ПРОВЕРКА СЕРВЕРА", icon: "server.rack") {
                            TextField("Адрес сервера (например, play.example.net)", text: $server).textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.URL).padding(12).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
                            TextField("Порт", text: $port).keyboardType(.numberPad).padding(12).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
                            Button {
                                checkServer()
                            } label: {
                                HStack { if checking { ProgressView().tint(.black) }; Text(checking ? "Проверяем…" : "Проверить доступность") }.frame(maxWidth: .infinity)
                            }.buttonStyle(PrimaryButton()).disabled(checking || server.trimmingCharacters(in: .whitespaces).isEmpty)
                            Text(status).font(.footnote).foregroundStyle(.white.opacity(0.78)).frame(maxWidth: .infinity, alignment: .leading)
                            Text("Проверка TCP показывает доступность порта, но не подтверждает вход, наличие бана или совместимость сервера.").font(.caption2).foregroundStyle(.white.opacity(0.48))
                        }

                        panel("GEYSER И FLOODGATE", icon: "arrow.left.arrow.right") {
                            Text("Geyser позволяет Bedrock-игрокам подключаться к Java-серверам. Floodgate помогает серверу распознавать Bedrock-игроков без Java-аккаунта.").font(.subheadline).foregroundStyle(.white.opacity(0.8))
                            Text("Приложение не может проверить серверную конфигурацию удалённо — это может сделать администратор.").font(.caption).foregroundStyle(.white.opacity(0.5))
                        }

                        panel("ОБРАЩЕНИЕ АДМИНИСТРАЦИИ", icon: "envelope") {
                            Text("Составь вежливое обращение с просьбой пересмотреть блокировку.").font(.subheadline).foregroundStyle(.white.opacity(0.75))
                            Button { UIPasteboard.general.string = appeal; status = "Текст обращения скопирован." } label: { Label("Скопировать заявление", systemImage: "doc.on.doc").frame(maxWidth: .infinity) }.buttonStyle(PrimaryButton())
                        }
                        Text("IdentityManager Companion • Не обходит баны и не меняет данные Microsoft-аккаунта.").font(.caption2).foregroundStyle(.white.opacity(0.4)).padding(.bottom, 24)
                    }.padding(.horizontal, 18)
                }
            }.toolbar(.hidden, for: .navigationBar)
        }
    }

    private var appeal: String {
        "Здравствуйте! Прошу пересмотреть блокировку моего аккаунта на сервере \(server.isEmpty ? "________" : server). Мой игровой ник: \(nickname.isEmpty ? "________" : nickname). Готов соблюдать правила сервера. Пожалуйста, сообщите причину блокировки и возможность её пересмотра. Спасибо."
    }

    private func panel<Content: View>(_ title: String, icon: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 13) {
            Label(title, systemImage: icon).font(.caption.weight(.bold)).tracking(1).foregroundStyle(.cyan)
            content()
        }.padding(16).frame(maxWidth: .infinity, alignment: .leading).background(.white.opacity(0.075), in: RoundedRectangle(cornerRadius: 20)).overlay(RoundedRectangle(cornerRadius: 20).stroke(.white.opacity(0.09), lineWidth: 1))
            .foregroundStyle(.white)
    }

    private func checkServer() {
        guard let p = UInt16(port), p > 0 else { status = "Укажи корректный порт от 1 до 65535."; return }
        let host = NWEndpoint.Host(server.trimmingCharacters(in: .whitespacesAndNewlines))
        let connection = NWConnection(host: host, port: NWEndpoint.Port(rawValue: p)!, using: .tcp)
        checking = true
        status = "Проверяем TCP-подключение…"
        connection.stateUpdateHandler = { state in
            DispatchQueue.main.async {
                switch state {
                case .ready: status = "Порт доступен. Это ещё не означает, что вход на сервер разрешён."
                case .failed(let error): status = "Не удалось подключиться: \(error.localizedDescription)"
                case .waiting(let error): status = "Ожидание сети: \(error.localizedDescription)"
                default: break
                }
                if state == .ready || { if case .failed = state { return true }; return false }() {
                    checking = false
                    connection.cancel()
                }
            }
        }
        connection.start(queue: .global(qos: .userInitiated))
        DispatchQueue.main.asyncAfter(deadline: .now() + 8) {
            if checking { checking = false; status = "Истекло время ожидания. Проверь адрес, порт и интернет."; connection.cancel() }
        }
    }
}

struct PrimaryButton: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.system(.subheadline, design: .rounded).weight(.bold)).foregroundStyle(Color.black).padding(13).background(LinearGradient(colors: [.cyan, Color(red: 0.35, green: 0.65, blue: 1)], startPoint: .leading, endPoint: .trailing), in: RoundedRectangle(cornerRadius: 12)).opacity(configuration.isPressed ? 0.78 : 1)
    }
}
