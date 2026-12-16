# BorshVisual v25.10 — release report

## Fixed

1. Windows CI parser failure caused by the Bash-only stdin redirect `<` in a PowerShell step. The ES module is copied to `%RUNNER_TEMP%\borsh-viewer-check.mjs` and checked using `node --check`.
2. Function-row click handling: left-click now toggles across the whole row; right-click opens settings. The old ellipsis hit zone no longer intercepts left-clicks.
3. `FPS Boost` and `Weather` have been removed from the pseudo-tab row and now appear as ordinary feature modules in Utilities and Visuals.
4. FPS Boost is opt-in. When off, BorshVisual render budgets return to full quality; when on, the selected profile affects BorshVisual's own decorative render budgets. Smart Performance only adapts while the module is active.
5. Weather's main module toggle is synced with the persisted weather config and the visible module toggle. Its detailed settings remain on right-click.
6. Sound Controller now follows the same click convention: left-click changes its module switch; right-click opens the mixer.

## Automated verification

- `tools/test_click_behavior_v2510.py` — PASS
- `tools/test_v259_features.py` — PASS
- `tools/test_wearable_replacement.py` — PASS
- `tools/test_renderer_conflicts.py` — PASS
- `tools/test_weather_and_fps_v256.py` — PASS
- `tools/test_wing_mount_v258.py` — PASS
- `tools/audit_cosmetics.py` — PASS (84/84 models)
- `tools/test_cosmetic_animations.js` — PASS (124,185 parity samples)
- Python compileall — PASS
- `node --check` for launcher app/viewer and ES module source copied as `.mjs` — PASS
- ZIP integrity — will be recorded after packaging

## Build limitation

`./gradlew build --no-daemon --offline` could not start because the Gradle wrapper distribution was not cached and DNS resolution for `services.gradle.org` failed (`UnknownHostException`). Java is present (21), but no compiled JAR or live Minecraft/Sodium test is claimed from this environment.

## Artifact policy

GitHub Actions continues to build the Fabric mod internally, embed it in the packaged launcher and upload exactly one downloadable file: `BorshLauncher.exe`.
