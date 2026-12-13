import json, os, shutil, tkinter as tk
from pathlib import Path
from tkinter import filedialog, messagebox

GAME = Path(os.getenv("APPDATA", str(Path.home()))) / ".minecraft"
CFG = Path.home() / "borsh_launcher.json"
BG, CARD, ACC, FG = "#13121a", "#1f1d28", "#c2185b", "#f5f0e6"
try: cfg = json.loads(CFG.read_text(encoding="utf-8"))
except (OSError, ValueError): cfg = {}

root = tk.Tk(); root.title("Borsh Launcher"); root.geometry("760x500"); root.configure(bg=BG); root.resizable(False, False)

def button(text, cmd, x, y, w=200, h=36, color=CARD):
    tk.Button(root, text=text, command=cmd, bg=color, fg=FG, activebackground=ACC, activeforeground=FG,
              relief="flat", font=("Segoe UI", 11, "bold"), cursor="hand2").place(x=x, y=y, width=w, height=h)

def save(): CFG.write_text(json.dumps(cfg), encoding="utf-8")

canvas = tk.Canvas(root, width=300, height=330, bg=CARD, highlightthickness=0); canvas.place(x=230, y=60)

def preview():
    canvas.delete("all")
    path = cfg.get("skin")
    if not path or not os.path.exists(path):
        canvas.create_text(150, 165, text="Выбери скин", fill=FG, font=("Segoe UI", 14)); return
    try: skin = tk.PhotoImage(file=path)
    except tk.TclError:
        canvas.create_text(150, 165, text="Нужен PNG скин", fill=FG); return
    canvas.parts = []
    # x1, y1, x2, y2 на скине, позиция на холсте (масштаб 9)
    for x1, y1, x2, y2, px, py in [(8,8,16,16,114,20), (20,20,28,32,114,92), (44,20,48,32,78,92),
                                   (36,52,40,64,186,92), (4,20,8,32,114,200), (20,52,24,64,150,200)]:
        if y2 > skin.height(): x1, y1, x2, y2 = (44,20,48,32) if x1 == 36 else (4,20,8,32)
        part = tk.PhotoImage(); part.tk.call(part, "copy", skin, "-from", x1, y1, x2, y2, "-zoom", 9)
        canvas.parts.append(part); canvas.create_image(px, py, image=part, anchor="nw")

def pick_skin():
    path = filedialog.askopenfilename(filetypes=[("Скин PNG", "*.png")])
    if path: cfg["skin"] = path; save(); preview()

def play():
    try:
        (GAME / "config").mkdir(parents=True, exist_ok=True)
        (GAME / "config" / "borshpet.txt").write_text(str(pet.get()), encoding="utf-8")
        jar = cfg.get("jar")
        if not jar or not os.path.exists(jar):
            jar = filedialog.askopenfilename(title="Выбери borshvisual.jar", filetypes=[("Мод", "*.jar")])
        if not jar: return
        cfg["jar"] = jar; (GAME / "mods").mkdir(exist_ok=True)
        if Path(jar).resolve() != (GAME / "mods" / "borshvisual.jar").resolve():
            shutil.copy(jar, GAME / "mods" / "borshvisual.jar")
        exe = cfg.get("exe")
        if not exe or not os.path.exists(exe):
            exe = filedialog.askopenfilename(title="Выбери свой лаунчер Minecraft", filetypes=[("Программы", "*.exe *.lnk *.jar")])
        if not exe: return
        cfg["exe"] = exe; cfg["pet"] = pet.get(); save(); os.startfile(exe)
    except OSError as e:
        messagebox.showerror("Borsh Launcher", str(e))

tk.Label(root, text="✦ BORSH LAUNCHER", bg=BG, fg=ACC, font=("Segoe UI", 18, "bold")).place(x=20, y=14)
button("Загрузить скин", pick_skin, 20, 70)
tk.Label(root, text="Питомец", bg=BG, fg=FG, font=("Segoe UI", 12, "bold")).place(x=550, y=62)
pet = tk.IntVar(value=cfg.get("pet", 0))
for i, name in enumerate(["Без питомца", "Огонёк", "Сердечко", "Нотка"]):
    tk.Radiobutton(root, text=name, variable=pet, value=i, bg=BG, fg=FG, selectcolor=CARD,
                   activebackground=BG, activeforeground=ACC, font=("Segoe UI", 11)).place(x=550, y=92 + i * 32)
button("▶  Играть", play, 260, 420, 240, 54, ACC)
preview(); root.mainloop()
