"""Regression test for launcher JAR conflict detection (no launcher deps required)."""
from __future__ import annotations

import ast
import os
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LAUNCHER = ROOT / "launcher" / "borsh_launcher.py"
TREE = ast.parse(LAUNCHER.read_text(encoding="utf-8"))
FUNCTION = next(
    node for node in TREE.body
    if isinstance(node, ast.FunctionDef) and node.name == "jar_has_conflicting_wearable_renderer"
)
NS = {"Path": Path, "zipfile": zipfile}
exec(compile(ast.Module(body=[FUNCTION], type_ignores=[]), str(LAUNCHER), "exec"), NS)
detect = NS["jar_has_conflicting_wearable_renderer"]

with tempfile.TemporaryDirectory() as temp_dir:
    temp = Path(temp_dir)

    pulse = temp / "pulse-cosmetics.jar"
    with zipfile.ZipFile(pulse, "w") as archive:
        archive.writestr("fabric.mod.json", '{"id":"pulsecos","name":"Pulse Cosmetics"}')
        archive.writestr("ru/pulse/cosmetic/render/CosmeticFeatureRenderer.class", b"test")
        archive.writestr("ru/pulse/cosmetic/geckolib/GeckolibCosmeticRenderer.class", b"test")
    assert detect(pulse), "Pulse Cosmetics renderer was not detected"

    old_borsh = temp / "old-borsh-renamed.jar"
    with zipfile.ZipFile(old_borsh, "w") as archive:
        archive.writestr("fabric.mod.json", '{"id":"renamed_mod"}')
        archive.writestr("ua/borsh/ModelCosmetics.class", b"test")
    assert detect(old_borsh), "renamed Borsh renderer was not detected"

    unrelated = temp / "unrelated.jar"
    with zipfile.ZipFile(unrelated, "w") as archive:
        archive.writestr("com/example/Unrelated.class", b"test")
    assert not detect(unrelated), "unrelated JAR was treated as a wearable conflict"

# Optional real reference JAR supplied by the audit runner; not needed on user PCs.
reference = os.getenv("BORSH_PULSE_REFERENCE_JAR")
if reference:
    assert detect(Path(reference)), "the supplied Pulse Cosmetics reference was not detected"

print("PASS: Pulse Cosmetics, renamed Borsh renderer and unrelated JAR cases checked")
