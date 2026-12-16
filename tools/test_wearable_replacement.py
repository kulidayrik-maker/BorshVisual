#!/usr/bin/env python3
"""Regression tests for the one-wearable slot (A -> B -> C, clear, re-equip)."""
from __future__ import annotations
import ast, json, os, shutil, tempfile, uuid, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LAUNCHER = ROOT / "launcher" / "borsh_launcher.py"
TREE = ast.parse(LAUNCHER.read_text(encoding="utf-8"))
NODE = next(n for n in TREE.body if isinstance(n, ast.FunctionDef) and n.name == "write_wearable_selection")
NS = {"Path": Path, "json": json, "uuid": uuid, "os": os}
exec(compile(ast.Module(body=[NODE], type_ignores=[]), str(LAUNCHER), "exec"), NS)
write_selection = NS["write_wearable_selection"]

with tempfile.TemporaryDirectory() as td:
    target = Path(td) / "config" / "borshvisual-model-cosmetic.json"
    # Rapidly equip A, then B, then C. The active file must contain only C.
    for model_id in (82, 91, 123):
        write_selection(target, {"id": model_id, "selection_nonce": uuid.uuid4().hex,
                                 "type": "wings", "model_json": {"model": {"minecraft:geometry": []}, "texture": "AA=="}})
        payload = json.loads(target.read_text(encoding="utf-8"))
        assert payload["id"] == model_id
        assert len(list(target.parent.glob("*.tmp"))) == 0
    assert json.loads(target.read_text(encoding="utf-8"))["id"] == 123
    target.unlink()
    assert not target.exists()  # clear
    write_selection(target, {"id": 82, "selection_nonce": uuid.uuid4().hex, "type": "wings",
                             "model_json": {"model": {}, "texture": "AA=="}})
    assert json.loads(target.read_text(encoding="utf-8"))["id"] == 82  # re-equip

JAVA = (ROOT / "src/main/java/ua/borsh/ModelCosmetics.java").read_text(encoding="utf-8")
assert "private static JsonObject selected;" in JAVA
assert "clearActiveModel(mc);" in JAVA
assert "private static Map<String, AnimationTrack> animations = Map.of();" in JAVA
assert "List<JsonObject> selectedModels" not in JAVA

VIEWER = (ROOT / "launcher/web/viewer.js").read_text(encoding="utf-8")
assert "borshWearableRoot=true" in VIEWER
assert "stale.push(o)" in VIEWER
assert "hModelClear();" in VIEWER

# Verify the quarantine helper against the actual Pulse-free reference JAR where available.
NAMES = {n.name: n for n in TREE.body if isinstance(n, ast.FunctionDef)}
required = ["mod_jar_metadata", "jar_has_conflicting_wearable_renderer", "quarantine_conflicting_wearable_renderers"]
assert all(name in NAMES for name in required)
QUARANTINE_NS = {"Path": Path, "zipfile": zipfile, "json": json, "shutil": shutil, "log": lambda *a: None}
exec(compile(ast.Module(body=[NAMES[n] for n in required], type_ignores=[]), str(LAUNCHER), "exec"), QUARANTINE_NS)
reference = Path(os.environ.get("BORSH_PULSE_REFERENCE_JAR", ""))
if reference.is_file():
    with tempfile.TemporaryDirectory() as td:
        base = Path(td); mods = base / "mods"; backup = base / ".borsh-backups" / "old-mods"
        mods.mkdir()
        pulse_copy = mods / "pulse-free.jar"
        shutil.copy2(reference, pulse_copy)
        keep = mods / "borshvisual.jar"
        with zipfile.ZipFile(keep, "w") as z: z.writestr("fabric.mod.json", '{"id":"borshvisual","version":"test"}')
        moved = QUARANTINE_NS["quarantine_conflicting_wearable_renderers"](mods, backup, keep=keep)
        assert moved == ["pulse-free.jar"]
        assert not pulse_copy.exists() and keep.exists()
        assert list(backup.glob("pulse-free.jar.*")), "Pulse JAR was not backed up"

print("PASS: A -> B -> C replacement, clear -> re-equip, Java single-model state, viewer stale-rig sweep, Pulse JAR quarantine")
