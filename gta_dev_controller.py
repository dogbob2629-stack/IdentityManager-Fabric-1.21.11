#!/usr/bin/env python3
"""GTA Dev Controller — Russian GitHub Actions launcher. Python 3.10+, stdlib only."""
import json, queue, threading, urllib.request, urllib.error, urllib.parse, uuid
from pathlib import Path
import tkinter as tk
from tkinter import ttk, messagebox

API = "https://api.github.com"
CFG = Path.home() / ".gta_dev_controller" / "settings.json"
DEFAULT_REPO = "dogbob2629-stack/GTA-6"

class GitHub:
    def __init__(self, token): self.token = token.strip()
    def call(self, method, path, body=None):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(API + path, data=data, method=method, headers={
            "Accept":"application/vnd.github+json", "Authorization":"Bearer "+self.token,
            "X-GitHub-Api-Version":"2022-11-28", "User-Agent":"GTA-Dev-Controller",
            **({"Content-Type":"application/json"} if data else {})})
        try:
            with urllib.request.urlopen(req, timeout=25) as r:
                raw=r.read(); return json.loads(raw) if raw else {}
        except urllib.error.HTTPError as e:
            try: msg=json.loads(e.read()).get("message", str(e))
            except Exception: msg=str(e)
            raise RuntimeError(f"GitHub HTTP {e.code}: {msg}")
        except urllib.error.URLError as e: raise RuntimeError(f"Сеть: {e.reason}")
    def workflows(self, repo):
        o,n=repo.split("/",1)
        return self.call("GET",f"/repos/{o}/{n}/actions/workflows?per_page=100").get("workflows",[])
    def dispatch(self, repo, workflow_id, branch, inputs=None):
        o,n=repo.split("/",1)
        payload={"ref":branch}
        if inputs:
            payload["inputs"]={str(k):str(v) for k,v in inputs.items()}
        self.call("POST",f"/repos/{o}/{n}/actions/workflows/{workflow_id}/dispatches",payload)
    def workflow_runs(self, repo, workflow_id, branch):
        o,n=repo.split("/",1)
        q=urllib.parse.urlencode({"event":"workflow_dispatch","branch":branch,"per_page":20})
        return self.call("GET",f"/repos/{o}/{n}/actions/workflows/{workflow_id}/runs?{q}").get("workflow_runs",[])
    def latest_run_id(self, repo, workflow_id, branch):
        runs=self.workflow_runs(repo,workflow_id,branch)
        return max((int(r["id"]) for r in runs),default=0)
    def run_state(self, repo, run_id):
        o,n=repo.split("/",1)
        return self.call("GET",f"/repos/{o}/{n}/actions/runs/{run_id}")
    def wait_for_run(self, repo, workflow_id, branch, after_id, request_id, stop_event, timeout=1800):
        import time
        deadline=time.monotonic()+timeout
        while time.monotonic()<deadline:
            if stop_event.is_set(): return None
            runs=self.workflow_runs(repo,workflow_id,branch)
            expected=f"GTA Dev Controller · {request_id}"
            matched=[r for r in runs if int(r.get("id",0))>after_id and r.get("display_title")==expected]
            if matched: return max(matched,key=lambda r:int(r["id"]))
            stop_event.wait(8)
        raise RuntimeError(f"GitHub не создал запуск с идентификатором {request_id} за 30 минут. Проверьте Actions и доступность runner.")
    def wait_for_completion(self, repo, run_id, stop_event, timeout=21600):
        import time
        deadline=time.monotonic()+timeout
        while time.monotonic()<deadline:
            if stop_event.is_set(): return "stopped"
            run=self.run_state(repo,run_id)
            if run.get("status")=="completed":
                return run.get("conclusion") or "unknown"
            stop_event.wait(10)
        raise RuntimeError("Workflow не завершился за 6 часов; цикл остановлен.")

class App(tk.Tk):
    def __init__(self):
        super().__init__(); self.title("GTA DEV CONTROLLER"); self.geometry("920x680"); self.minsize(800,600)
        self.configure(bg="#09111f"); self.events=queue.Queue(); self.api=None; self.wfs={}; self.stop_flag=threading.Event(); self.running=False
        self.token=tk.StringVar(); self.repo=tk.StringVar(value=DEFAULT_REPO); self.branch=tk.StringVar(value="main")
        self.task=tk.StringVar(value=("Работай над dogbob2629-stack/GTA-6 (Vice Coast), Godot 4.4.1 / GDScript. Сначала изучи README.md, GAME_SCOPE.md, GAME_SYSTEMS.md и SYSTEM_PROGRESS.md, затем проверь актуальные исходники и историю коммитов. Выбери одну наиболее полезную незавершённую игровую задачу, учитывая зависимости и уже реализованные функции. Не повторяй сделанное. Внеси реальное интегрированное изменение без заглушек и без удаления существующего поведения. Добавь или обнови регрессионные smoke-тесты. Запусти импорт Godot, запуск главной сцены, save smoke и world smoke. Исправь ошибки, проверь diff и обнови документацию только по подтверждённым результатам. Не повышай процент готовности за документацию или тесты без нового игрового функционала. Если выбранный workflow не умеет редактировать код с помощью ИИ, честно выполни только его проверки и не заявляй о реализации задачи."))
        self.count=tk.StringVar(value="1"); self.pause=tk.StringVar(value="10")
        self._style(); self._ui(); self._load(); self.after(120,self._poll)
    def _style(self):
        s=ttk.Style(self); s.theme_use("clam")
        s.configure("TFrame",background="#111d31"); s.configure("TLabel",background="#111d31",foreground="#e9f0ff",font=("Segoe UI",10))
        s.configure("Title.TLabel",background="#09111f",foreground="#fff",font=("Segoe UI",22,"bold"))
        s.configure("TEntry",fieldbackground="#081426",foreground="#fff",insertcolor="#fff",padding=8)
        s.configure("TCombobox",fieldbackground="#081426",foreground="#fff",padding=8)
        s.map("TCombobox",fieldbackground=[("readonly","#081426")],foreground=[("readonly","#fff")])
        s.configure("Go.TButton",background="#2868ee",foreground="white",padding=11,font=("Segoe UI",10,"bold"))
        s.configure("Stop.TButton",background="#a52d4c",foreground="white",padding=11,font=("Segoe UI",10,"bold"))
    def panel(self, parent, title):
        f=ttk.Frame(parent,padding=15); f.pack(fill="x",padx=20,pady=(8,4)); ttk.Label(f,text=title,font=("Segoe UI",11,"bold")).pack(anchor="w",pady=(0,8)); return f
    def entry(self,p,label,var,show=None):
        ttk.Label(p,text=label).pack(anchor="w"); ttk.Entry(p,textvariable=var,show=show).pack(fill="x",pady=(3,8))
    def _ui(self):
        tk.Label(self,text="GTA DEV CONTROLLER",bg="#09111f",fg="white",font=("Segoe UI",23,"bold")).pack(anchor="w",padx=24,pady=(20,2))
        tk.Label(self,text="Управление проверками и ручными циклами GitHub Actions для Vice Coast",bg="#09111f",fg="#91a4c7").pack(anchor="w",padx=24,pady=(0,10))
        p=self.panel(self,"01 · ПОДКЛЮЧЕНИЕ")
        self.entry(p,"GitHub token (хранится локально на этом устройстве)",self.token,"•")
        self.entry(p,"Репозиторий owner/name",self.repo); self.entry(p,"Ветка",self.branch)
        row=ttk.Frame(p); row.pack(fill="x"); ttk.Button(row,text="Проверить и загрузить workflow",command=self.connect).pack(side="left"); ttk.Button(row,text="Сохранить",command=self.save).pack(side="left",padx=8)
        p=self.panel(self,"02 · ЗАДАЧА")
        ttk.Label(p,text="Активный workflow").pack(anchor="w"); self.choice=ttk.Combobox(p,state="readonly"); self.choice.pack(fill="x",pady=(3,8))
        ttk.Label(p,text="Текст задачи (сохраняется здесь; workflow должен сам поддерживать нужные inputs)").pack(anchor="w")
        ttk.Entry(p,textvariable=self.task).pack(fill="x",pady=(3,8))
        row=ttk.Frame(p); row.pack(anchor="w")
        ttk.Label(row,text="Циклы (1–20)").pack(side="left"); ttk.Spinbox(row,from_=1,to=20,textvariable=self.count,width=5).pack(side="left",padx=(6,18))
        ttk.Label(row,text="Пауза, мин").pack(side="left"); ttk.Spinbox(row,from_=1,to=1440,textvariable=self.pause,width=6).pack(side="left",padx=6)
        p=self.panel(self,"03 · УПРАВЛЕНИЕ")
        row=ttk.Frame(p); row.pack(fill="x")
        self.start=ttk.Button(row,text="▶ СТАРТ",style="Go.TButton",command=self.run); self.start.pack(side="left",fill="x",expand=True)
        self.stop=ttk.Button(row,text="■ СТОП",style="Stop.TButton",command=self.halt,state="disabled"); self.stop.pack(side="left",fill="x",expand=True,padx=8)
        self.status=tk.StringVar(value="Ожидание подключения"); ttk.Label(p,textvariable=self.status,font=("Segoe UI",11,"bold")).pack(anchor="w",pady=8)
        self.log=tk.Text(p,height=9,bg="#071221",fg="#dce8fb",relief="flat",font=("Consolas",9)); self.log.pack(fill="both",expand=True)
        tk.Label(self,text="Бесплатно • без сторонних библиотек • лимиты GitHub Actions действуют",bg="#09111f",fg="#7083a6").pack(pady=10)
    def logline(self,msg): self.log.insert("end",msg+"\n"); self.log.see("end")
    def _load(self):
        try:
            d=json.loads(CFG.read_text("utf-8")); self.token.set(d.get("token","")); self.repo.set(d.get("repo",DEFAULT_REPO)); self.branch.set(d.get("branch","main"))
        except Exception: pass
    def save(self):
        CFG.parent.mkdir(parents=True,exist_ok=True)
        CFG.write_text(json.dumps({"token":self.token.get(),"repo":self.repo.get(),"branch":self.branch.get()},ensure_ascii=False,indent=2),"utf-8")
        self.logline("Настройки сохранены локально.")
    def connect(self):
        if not self.token.get().strip(): messagebox.showwarning("Токен","Вставь GitHub token с правом Actions: read/write."); return
        self.api=GitHub(self.token.get()); self.status.set("Проверяю GitHub…")
        def work():
            try:
                self.api.call("GET","/user"); self.events.put(("log","GitHub подключён."))
                self.events.put(("wf",self.api.workflows(self.repo.get().strip())))
            except Exception as e:self.events.put(("error",str(e)))
        threading.Thread(target=work,daemon=True).start()
    def run(self):
        if not self.api or not self.choice.get(): messagebox.showwarning("Нет workflow","Сначала подключись и выбери workflow."); return
        try: count=int(self.count.get()); pause=int(self.pause.get())
        except ValueError: messagebox.showerror("Параметры","Введи целые числа."); return
        task=self.task.get().strip()
        if not task: messagebox.showerror("Задача","Опиши задачу перед запуском."); return
        if len(task)>10000: messagebox.showerror("Задача","Максимальная длина задачи — 10 000 символов."); return
        if not 1<=count<=20 or pause<1: messagebox.showerror("Параметры","Допустимо 1–20 циклов и пауза от 1 минуты."); return
        wf=self.wfs[self.choice.get()]; self.stop_flag.clear(); self.running=True
        self.start.configure(state="disabled"); self.stop.configure(state="normal"); self.save()
        threading.Thread(target=self._cycles,args=(count,pause,wf,task),daemon=True).start()
    def _cycles(self,count,pause,wf,task):
        repo=self.repo.get().strip(); branch=self.branch.get().strip() or "main"
        try:
            baseline=self.api.latest_run_id(repo,wf["id"],branch)
            for i in range(count):
                if self.stop_flag.is_set(): break
                self.events.put(("status",f"Отправляю цикл {i+1}/{count}…"))
                request_id=uuid.uuid4().hex
                self.api.dispatch(repo,wf["id"],branch,{"task":task,"cycle":i+1,"total_cycles":count,"request_id":request_id})
                self.events.put(("log",f"Цикл {i+1}/{count}: отправлено (ID {request_id}). Жду именно свой запуск GitHub Actions…"))
                run=self.api.wait_for_run(repo,wf["id"],branch,baseline,request_id,self.stop_flag)
                if run is None: break
                run_id=int(run["id"]); baseline=run_id
                self.events.put(("log",f"Цикл {i+1}/{count}: GitHub run #{run_id}, статус {run.get('status')}. Ожидаю завершения…"))
                result=self.api.wait_for_completion(repo,run_id,self.stop_flag)
                if result=="stopped": break
                self.events.put(("log",f"Цикл {i+1}/{count}: результат — {result}."))
                if result!="success":
                    raise RuntimeError(f"Цикл {i+1} завершился с результатом «{result}». Следующие циклы остановлены, чтобы не продолжать после ошибки.")
                if i<count-1 and self.stop_flag.wait(pause*60): break
        except Exception as e:
            self.events.put(("error",str(e)))
            self.stop_flag.set()
        finally:
            self.events.put(("done",None))
    def halt(self):
        self.stop_flag.set(); self.status.set("Остановка: новые циклы не будут отправляться.")
        self.logline("Стоп запрошен. Уже запущенный Actions run продолжит работу.")
    def _poll(self):
        try:
            while True:
                k,v=self.events.get_nowait()
                if k=="log":self.logline(v)
                elif k=="status":self.status.set(v)
                elif k=="wf":
                    self.wfs={f'{w["name"]} · {w["path"]}':w for w in v if w.get("state")=="active"}
                    self.choice["values"]=list(self.wfs); self.status.set(f"Доступно workflow: {len(self.wfs)}")
                elif k=="error":self.status.set("Ошибка"); self.logline("ОШИБКА: "+v); messagebox.showerror("GitHub",v)
                elif k=="done":
                    self.running=False; self.start.configure(state="normal"); self.stop.configure(state="disabled")
                    self.status.set("Остановлено" if self.stop_flag.is_set() else "Отправка циклов завершена")
        except queue.Empty: pass
        self.after(120,self._poll)

if __name__=="__main__": App().mainloop()
