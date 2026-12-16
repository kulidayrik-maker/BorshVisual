#!/usr/bin/env python3
"""Static regression checks for BorshVisual v25.9 features and launcher-only CI output."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]

def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")

def array_count(source: str, name: str, kind: str) -> int:
    match = re.search(rf"public static final {kind}\[\] {name} = \{{(.*?)\}};", source, re.S)
    if not match:
        raise AssertionError(f"Config array {name} not found")
    body = match.group(1).strip()
    return len([part for part in body.split(",") if part.strip()])

config = read("src/main/java/ua/borsh/Config.java")
menu = read("src/main/java/ua/borsh/MenuScreen.java")
borsh = read("src/main/java/ua/borsh/Borsh.java")
auto = read("src/main/java/ua/borsh/AutoCommand.java")
safe = read("src/main/java/ua/borsh/CommandSafe.java")
sound = read("src/main/java/ua/borsh/SoundControllerScreen.java")
hud = read("src/main/java/ua/borsh/Hud.java")
media_hud = read("src/main/java/ua/borsh/MediaHud.java")
weather = read("src/main/java/ua/borsh/WeatherSystem.java")
media_py = read("launcher/media_session.py")
launcher = read("launcher/borsh_launcher.py")
workflow = read(".github/workflows/build.yml")
requirements = read("launcher/requirements.txt")

counts = {
    "NAMES": array_count(config, "NAMES", "String"),
    "SLIDER": array_count(config, "SLIDER", "String"),
    "ON": array_count(config, "ON", "boolean"),
}
assert len(set(counts.values())) == 1, counts
assert counts["NAMES"] == 111, counts
for label in ("Auto Command", "Command Safe", "Sound Controller", "FPS Boost", "Weather"):
    assert f'"{label}"' in config, label
assert all(x in menu for x in ("106,107,108", "new SoundControllerScreen()", "new OptimizationScreen()", "new WeatherScreen()"))
assert '"Watermark / Top Status Pill"' in config
assert "if (i == 0 || i == 1) continue;" in menu
assert "ClientSendMessageEvents.ALLOW_COMMAND.register(CommandSafe::allow)" in borsh
assert "AutoCommand.tick(mc)" in borsh
assert "getCurrentServerEntry()" in auto and "entry.address" in auto
assert "sendChatCommand(command)" in auto and "PENDING.size() >= 5" in auto
assert "Config.ON[107]" in safe and '"ban"' in safe and '"stop"' in safe
assert "getSoundVolumeOption" in sound and "setValue" in sound and "client.options.write()" in sound
assert "PlayerSkinDrawer.draw" in hud and "MediaHud.render" in hud
assert "if (Config.ON[0]" not in hud and "if (Config.ON[1]" not in hud
assert 'private static final Path LYRIC_META' in media_hud
assert "open_read_async" in media_py and "Image.open" in media_py and "format=\"PNG\"" in media_py
assert "Pillow" in requirements
assert "getOutlineShape" in weather and "bounds.maxY" in weather
assert "getDebugTriangleFan" in read("src/main/java/ua/borsh/WorldVisuals.java")
assert all(url in launcher for url in (
    "https://www.youtube.com/results?search_query=",
    "https://open.spotify.com/search/",
    "https://soundcloud.com/search?q=",
    "https://lrclib.net/api/search?",
))
assert "1.8.32-v25.12" in read("build.gradle")
assert "1.8.32-v25.12" in read("src/main/resources/fabric.mod.json")
assert "1.8.32-v25.12" in launcher
assert "path: dist/BorshLauncher.exe" in workflow
assert "name: BorshLauncher" in workflow
assert "launcher/mod/borshvisual.jar" in workflow
assert "build/libs/*.jar" not in workflow
print("PASS v25.11 (v25.9 feature regression): 111 config entries aligned; Auto Command, Command Safe, Sound Controller, top HUD, media session, wet-surface geometry and launcher-only artifact checks passed.")
