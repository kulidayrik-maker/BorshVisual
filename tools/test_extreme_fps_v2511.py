from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]

def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')

perf = read('src/main/java/ua/borsh/PerformanceOptimizer.java')
assert 'EXTREME' in re.search(r'enum Profile \{([^}]+)\}', perf).group(1)
for required in (
    'GraphicsMode.FAST', 'CloudRenderMode.OFF', 'ParticlesMode.MINIMAL',
    'getEnableVsync().setValue(false)', 'getEntityShadows().setValue(false)',
    'getAo().setValue(false)', 'getMaxFps().setValue(260)',
    'getBiomeBlendRadius().setValue(0)', 'getViewDistance().setValue',
    'getEntityDistanceScaling().setValue', 'optionSnapshot.apply(options)',
    'options.write()', 'snapshot.captured'):
    assert required in perf, f'Missing reversible game option behavior: {required}'
assert 'case EXTREME -> 6' in perf
assert 'case EXTREME -> 12.0' in perf
for required in ('allowDecorativeEffects()', 'allowExtraHud()', 'allowBorshParticles()', 'case EXTREME -> 6', 'refreshStats(now)', 'lastStatsRefresh'):
    assert required in perf, f'Missing max-FPS / telemetry optimization: {required}'
low_method = re.search(r'public static synchronized double onePercentLowFps\(\) \{([^}]+)\}', perf, re.S).group(1)
assert 'Arrays.sort' not in low_method and 'new long[' not in low_method, 'FPS monitor must not allocate/sort every frame'

world_visuals = read('src/main/java/ua/borsh/WorldVisuals.java')
assert 'PerformanceOptimizer.extreme() && !ModelCosmetics.isEquipped()' in world_visuals
assert 'if (PerformanceOptimizer.extreme()) return;' in world_visuals
assert 'try {\n            matrices.translate(-camera.x, -camera.y, -camera.z);' in world_visuals
assert '} finally {\n            matrices.pop();\n        }' in world_visuals
assert 'World visuals pass skipped after render error' in world_visuals
hud = read('src/main/java/ua/borsh/Hud.java')
assert 'if (!PerformanceOptimizer.allowExtraHud()) return;' in hud
hud_target = read('src/main/java/ua/borsh/TargetHud.java')
assert 'if (!PerformanceOptimizer.allowExtraHud()) return;' in hud_target
cosmetics = read('src/main/java/ua/borsh/Cosmetics.java')
assert 'if (!PerformanceOptimizer.allowBorshParticles()) return;' in cosmetics
model_cosmetics = read('src/main/java/ua/borsh/ModelCosmetics.java')
assert 'PerformanceOptimizer.extreme() ? 20 : 5' in model_cosmetics

borsh = read('src/main/java/ua/borsh/Borsh.java')
assert 'PerformanceOptimizer.syncGameOptions(mc);' in borsh
assert borsh.index('PerformanceOptimizer.syncGameOptions(mc);') < borsh.index('if (mc.player == null || mc.world == null || mc.isPaused()) return;')

cos = read('src/main/java/ua/borsh/ModelCosmetics.java')
assert 'private static List<JsonObject> rootBones' in cos
assert 'private static Map<String, List<JsonObject>> boneChildren' in cos
assert 'prepareGeometryCache(modelJson);' in cos
assert 'childrenByParent.getOrDefault(name, List.of())' in cos
assert 'for (JsonObject child : byName.values())' not in cos

world = read('src/main/java/ua/borsh/WorldVisuals.java')
assert 'predictionTick != tick' in world
assert 'rebuildPredictionPaths(mc, tick)' in world
assert 'PerformanceOptimizer.predictionSteps(120)' in world
assert 'private static PredictionPath calculateTrajectory' in world

workflow = read('.github/workflows/build.yml')
assert workflow.count('uses: actions/upload-artifact@') == 1
assert 'path: dist/BorshLauncher.exe' in workflow
assert '1.8.32-v25.12' in workflow
assert 'PerformanceOptimizer.allowDecorativeEffects()' in borsh
assert 'PerformanceOptimizer.allowBorshParticles()' in borsh
print('PASS v25.12: EXTREME profile, render bypass, guarded matrix stack, reduced HUD/particle work, cached model hierarchy, tick-cached projectile predictions, and launcher-only artifact.')
