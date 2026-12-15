#!/usr/bin/env python3
"""Собирает каталог аксессуаров из PulseVisuals bundle.json:
 - launcher/web/assets/cosmetics/pulse-model-catalog.json (для лаунчера: модели + плащи)
 - src/main/resources/assets/borshvisual/cosmetics/catalog.json.gz (для мода: чтобы рисовать аксессуары друзей)
Запуск: python tools/build_cosmetic_catalog.py путь/к/bundle.json"""
import base64, gzip, io, json, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "launcher/web/assets/cosmetics/pulse-model-catalog.json"
MOD_CATALOG = ROOT / "src/main/resources/assets/borshvisual/cosmetics/catalog.json.gz"
RENAME = {"free": "Плащ Free"}

def cape_ok(png: bytes):
    w, h = Image.open(io.BytesIO(png)).size
    return w >= 64 and h >= 32 and w * 32 == h * 64  # обычная раскладка 64x32 в любом масштабе

def main(bundle_path):
    bundle = json.loads(Path(bundle_path).read_text(encoding="utf-8"))["data"]
    cat = json.loads(CATALOG.read_text(encoding="utf-8"))
    items = [x for x in cat["items"] if x["type"] != "cape"]
    seen = {}
    capes = []
    for x in bundle:
        if x["type"] != "cape" or not x.get("image_base64"):
            continue
        png = base64.b64decode(x["image_base64"])
        if not cape_ok(png):
            print("пропуск (анимированная полоса/не 64x32):", x["name"]); continue
        name = RENAME.get(x["name"], x["name"]).replace("  ", " ")
        seen[name] = seen.get(name, 0) + 1
        if seen[name] > 1 or name == "Плащ PulseVisuals":
            name = f"{name} {seen[name]}"
        capes.append({"id": int(x["id"]), "name": name, "type": "cape", "author": "PulseVisuals", "texture": x["image_base64"]})
    capes.sort(key=lambda c: c["name"])
    cat["items"] = items + capes
    cat["count"] = len(cat["items"])
    CATALOG.write_text(json.dumps(cat, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    slim = []
    for it in cat["items"]:
        e = {"id": int(it["id"]), "type": it["type"], "name": it["name"]}
        if it["type"] == "cape": e["texture"] = it["texture"]
        else: e["model_json"] = it["model_json"]
        slim.append(e)
    MOD_CATALOG.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(MOD_CATALOG, "wt", encoding="utf-8", compresslevel=9) as f:
        json.dump(slim, f, ensure_ascii=False, separators=(",", ":"))
    ids = [int(i["id"]) for i in cat["items"]]
    assert len(ids) == len(set(ids)), "дубликаты id"
    print("моделей:", len(items), "плащей:", len(capes), "| каталог мода:", MOD_CATALOG.stat().st_size // 1024, "КБ")

if __name__ == "__main__":
    main(sys.argv[1])
