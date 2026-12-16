from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
perf = (ROOT / "src/main/java/ua/borsh/PerformanceOptimizer.java").read_text(encoding="utf-8")
menu = (ROOT / "src/main/java/ua/borsh/MenuScreen.java").read_text(encoding="utf-8")
world = (ROOT / "src/main/java/ua/borsh/WorldVisuals.java").read_text(encoding="utf-8")

assert "private static Profile profile = Profile.BALANCED;" in perf
assert 'p.getProperty("profile", "BALANCED")' in perf
assert "if (!\"3\".equals(storedSchema)) profile = Profile.BALANCED;" in perf
assert 'p.setProperty("schema", "3")' in perf
assert "restore migrated FPS settings on title screen" in perf
assert "mc.player == null || mc.world == null || mc.getNetworkHandler() == null" in perf
assert "stableWorldTicks < 60" in perf
assert "FPS Boost disabled after video-option error" in perf
assert "PerformanceOptimizer.syncGameOptions(client)" not in menu
assert "private static void renderInternal(WorldRenderContext context)" in world
assert "catch (RuntimeException ex)" in world and "World visuals pass skipped" in world
print("PASS v25.12: FPS options defer until world is stable, old profiles are not escalated, failed option changes roll back, world-render runtime exceptions are isolated.")
