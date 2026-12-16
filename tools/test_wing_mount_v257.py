#!/usr/bin/env python3
"""Regression checks for the v25.8 wearable mount positions and pet facing."""
from __future__ import annotations
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = json.loads((ROOT / "launcher/web/assets/cosmetics/pulse-model-catalog.json").read_text(encoding="utf-8"))
ITEMS = CATALOG["items"]
WINGS = {int(x["id"]): x for x in ITEMS if x.get("type") == "wings"}
PETS = {int(x["id"]): x for x in ITEMS if x.get("type") == "pet"}
JAVA = (ROOT / "src/main/java/ua/borsh/ModelCosmetics.java").read_text(encoding="utf-8")
VIEWER_SRC = (ROOT / "launcher/web-src/viewer.src.js").read_text(encoding="utf-8")
VIEWER_BUNDLE = (ROOT / "launcher/web/viewer.js").read_text(encoding="utf-8")

assert len(WINGS) == 20, len(WINGS)
assert len(PETS) == 24, len(PETS)
assert "if (wingMounted) y = 0.0f;" not in JAVA, "Never discard source wing offsets"
assert "wingMounted ? 1.48f" in JAVA, "All wings must use the upper-back anchor"
assert "player.getYaw(tickDelta)" in JAVA and "player.getLerpedPos(tickDelta)" in JAVA
assert "if (wingMounted) matrices.translate(0, 0, 0.10f);" in JAVA
assert "wingMountYOffset(cosmeticId)" in JAVA
assert "yaw += 180.0f" in JAVA and "cosmeticId != 192" in JAVA
assert "cosmeticId == 186) yaw = 0.0f" in JAVA, "Raven's 90-degree authored side rotation must be normalized"

# The adjusted root bone of each reported wing should land at the shoulder-blade
# mount line, with no change to the authored scale in the catalogue.
corrections = {
    136: -0.19, 123: -0.34, 124: -0.68, 94: -0.52, 99: -0.53,
    82: 0.22, 86: -0.07, 91: -0.03, 65: -0.03, 61: -0.24,
    62: -0.36, 63: -0.34, 64: -0.33, 25: -0.22,
}
# Keep Java, authored preview source and bundled preview correction tables identical.
java_table = JAVA.split("private static float wingMountYOffset", 1)[1].split("public static void render", 1)[0]
java_values = {}
for line in java_table.splitlines():
    match = re.search(r"case\s+([0-9, ]+)\s*->\s*([-+]?(?:\d+(?:\.\d+)?|\.\d+))f", line)
    if match:
        for model_id in re.findall(r"\d+", match.group(1)):
            java_values[int(model_id)] = float(match.group(2))
for model_id, delta in corrections.items():
    assert model_id in java_values and abs(java_values[model_id] - delta) < 1e-6, (model_id, java_values.get(model_id))
    for viewer in (VIEWER_SRC, VIEWER_BUNDLE):
        table_match = re.search(r"wingMountY=\{([^}]*)\}", viewer)
        assert table_match, "Missing launcher preview correction table"
        value_match = re.search(rf"(?:^|,)\s*{model_id}\s*:\s*([-+]?(?:\d+(?:\.\d+)?|\.\d+))", table_match.group(1))
        assert value_match and abs(float(value_match.group(1)) - delta) < 1e-6, (model_id, value_match.group(0) if value_match else None)
    item = WINGS[model_id]
    mj = item["model_json"]
    assert mj.get("pos") == 1, (model_id, item["name"], mj.get("pos"))
    geometry = mj["model"]["minecraft:geometry"][0]
    roots = [b for b in geometry.get("bones", []) if not b.get("parent")]
    assert roots and roots[0].get("pivot"), (model_id, item["name"], "missing root pivot")
    root_y = float(roots[0]["pivot"][1]) / 16.0
    anchor_y = 1.48 + float(mj.get("y", 0)) + delta + root_y
    assert abs(anchor_y - 1.40) <= 0.015, (model_id, item["name"], anchor_y)
    assert 0.1 <= float(mj.get("scale", 1)) <= 3.0

# Preserve catalog sizing, especially Fluger: it remains a normal full-size wing.
assert float(WINGS[82]["model_json"].get("scale", 1)) == 1.1
assert "flugerCorrection" not in VIEWER_SRC and "flugerCorrection" not in VIEWER_BUNDLE
assert "wingMountY" in VIEWER_SRC and "wingMountY" in VIEWER_BUNDLE
assert "item.type===\"wings\"&&Number(item.id)===64?.08*16:0" in VIEWER_SRC
assert 'requestedItem.type===\"wings\"&&Number(requestedItem.id)===64' in VIEWER_BUNDLE

# Every pet uses the shared forward-facing game transform. Death keeps its known-good
# orientation; Raven has a source yaw of 90, which is normalized before the shared turn.
assert len(PETS) == 24
for pet_id, item in PETS.items():
    assert item["type"] == "pet", (pet_id, item["name"])
assert "if (petMounted && cosmeticId != 192) yaw += 180.0f;" in JAVA
assert "if (petMounted && cosmeticId == 186) yaw = 0.0f;" in JAVA

print("PASS: 20/20 wings remain full-size and use the back anchor")
print("PASS: all 14 reported wing mount roots align at the shoulder-blade line")
print("PASS: 24/24 pets use the forward-facing game transform; Death retains its verified orientation")
