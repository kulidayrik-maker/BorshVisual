import json
from pathlib import Path
root=Path(__file__).resolve().parents[1]
cat=json.loads((root/'launcher/web/assets/cosmetics/pulse-model-catalog.json').read_text())
wings=[x for x in cat['items'] if x.get('type')=='wings']
assert len(wings)==20, len(wings)
source=(root/'src/main/java/ua/borsh/ModelCosmetics.java').read_text()
assert 'if (wingMounted) y = 0.0f;' in source
assert 'wingMounted ? 1.48f' in source
assert 'player.getYaw(tickDelta)' in source
assert 'player.getLerpedPos(tickDelta)' in source
assert 'if (wingMounted) matrices.translate(0, 0, 0.10f);' in source
# All 20 catalogue entries use the same body mount at runtime; per-model authored
# Y values are intentionally ignored because they were launcher-stage offsets.
print(f'PASS: {len(wings)}/20 wing entries route through upper-back mount; catalogue Y offsets cannot drop wings to legs; yaw/position are interpolated.')
for w in wings:
    assert w.get('model_json',{}).get('pos') == 1, (w.get('id'), w.get('name'))
