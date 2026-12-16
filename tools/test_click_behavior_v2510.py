#!/usr/bin/env python3
"""Regression checks: LMB toggles modules, RMB opens settings, CI syntax check is PowerShell-safe."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]

def read(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")

menu = read("src/main/java/ua/borsh/MenuScreen.java")
config = read("src/main/java/ua/borsh/Config.java")
weather = read("src/main/java/ua/borsh/WeatherSystem.java")
weather_screen = read("src/main/java/ua/borsh/WeatherScreen.java")
optimizer = read("src/main/java/ua/borsh/PerformanceOptimizer.java")
optimization_screen = read("src/main/java/ua/borsh/OptimizationScreen.java")
borsh = read("src/main/java/ua/borsh/Borsh.java")
workflow = read(".github/workflows/build.yml")

# Extra pseudo-tabs are removed: these are now ordinary rows in Visuals / Utilities.
tabs = re.search(r'TABS\s*=\s*\{([^}]*)\}', menu)
assert tabs and len(re.findall(r'"[^"]+"', tabs.group(1))) == 6
assert '"FPS Boost"' in config and '"Weather"' in config
assert 'ORDER = {0, 1, 2, 3, 4, 5}' in menu
assert 'ORDER[i] == 6' not in menu and 'ORDER[i] == 7' not in menu

# Main list uses right-click only for settings and left-click only for the toggle path.
click_method = menu[menu.index('public boolean mouseClicked'):menu.index('public boolean mouseDragged')]
assert 'if (button == 1)' in click_method
assert 'new OptimizationScreen()' in click_method
assert 'new WeatherScreen()' in click_method
assert 'new SoundControllerScreen()' in click_method
assert 'if (button != 0) return true;' in click_method
assert 'Config.ON[id] = !Config.ON[id];' in click_method
assert 'in(mx, my, rx + colW - 51, ry, 51, 20)' not in click_method
# Dedicated right-click routing occurs before the shared left-click toggle.
assert click_method.index('if (button == 1)') < click_method.index('Config.ON[id] = !Config.ON[id];')

# Weather toggle is the same state in UI, module config and world renderer.
assert 'WeatherSystem.setEnabled(Config.ON[id])' in click_method
assert 'public static synchronized void setEnabled(boolean value)' in weather
assert 'Config.ON[110] = WeatherSystem.enabled();' in borsh
assert 'Config.ON[110] = WeatherSystem.enabled();' in weather_screen

# FPS Boost is opt-in; its quality budget returns to normal when the feature is off.
assert 'public static synchronized boolean enabled()' in optimizer
assert 'if (!enabled()) return 1f;' in optimizer
assert 'if (enabled() && smart' in optimizer
assert 'if (!enabled()) return 64.0;' in optimizer
assert 'PerformanceOptimizer.enabled()' in weather
assert 'FPS BOOST: ON' in optimization_screen
assert 'Profile.PERFORMANCE' in optimizer

# PowerShell cannot parse POSIX stdin redirection. Check an .mjs temp copy by filename.
assert '$viewerCheck = Join-Path $env:RUNNER_TEMP' in workflow
assert "Copy-Item launcher/web-src/viewer.src.js $viewerCheck -Force" in workflow
assert 'node --check $viewerCheck' in workflow
assert 'node --input-type=module --check < launcher/web-src/viewer.src.js' not in workflow
assert 'python tools/test_click_behavior_v2510.py' in workflow
assert workflow.count('uses: actions/upload-artifact@v4') == 1
assert 'path: dist/BorshLauncher.exe' in workflow
assert "$files.Count -ne 1" in workflow

print("PASS v25.10: left-click toggles, right-click opens settings; Weather and FPS Boost are first-class modules; PowerShell-safe ES module syntax check.")
