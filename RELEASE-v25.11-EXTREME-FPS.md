# BorshVisual v25.11 — Extreme FPS release report

## Added / changed

1. Added an actual `EXTREME` profile for the existing FPS Boost module. Enabling the module now applies a reversible Minecraft client video-options snapshot: Fast graphics, clouds off, minimal particles, AO off, entity shadows off, VSync off, biome blend 0, render distance at most 6, entity distance at most 0.5, max FPS slider 260.
2. Option snapshot is persisted and restored when the module is disabled, including after a client restart/crash recovery path.
3. EXTREME bypasses Borsh's supplementary world-render pass. If a selected imported 3D cosmetic exists, it is rendered alone; weather, puddles, ESP, trails, waves, party markers, graffiti, hit bubbles and other additional world overlays are skipped.
4. EXTREME keeps the top status/media capsule but skips secondary Borsh HUD and Target HUD overlays.
5. EXTREME stops Borsh-owned particle creation, aura particles and kill-effect ticking. Vanilla particles are also set to Minimal through the reversible options snapshot.
6. Cosmetic selection file polling is reduced from every 5 ticks to every 20 ticks under EXTREME to reduce repeated reads of base64 model payloads.
7. Existing v25.11 optimizations retained: cached cosmetic bone hierarchy, once-per-tick projectile prediction rebuild, duplicate render-pass guard and profiles.
8. FPS/frame-time/1% low telemetry is now cached at 2 Hz; the HUD no longer allocates and sorts a 3,600-entry frame-time array on every screen render.

## Verification

- `tools/test_extreme_fps_v2511.py` — PASS
- `tools/test_wearable_replacement.py` — PASS
- `tools/test_renderer_conflicts.py` — PASS
- `tools/test_weather_and_fps_v256.py` — PASS
- `tools/test_wing_mount_v258.py` — PASS
- `tools/test_v259_features.py` — PASS
- `tools/test_click_behavior_v2510.py` — PASS
- `tools/test_extreme_fps_v2511.py` — PASS (now also included in Windows GitHub CI)
- `tools/audit_cosmetics.py` — PASS, 84/84 models and texture payloads
- `tools/test_cosmetic_animations.js` — PASS, 124,185 parity samples
- Python `compileall` — PASS
- Node JS syntax tests — PASS
- ZIP integrity — PASS (final archive verified with `unzip -t`)

## Not verified here

`./gradlew build --no-daemon` could not start because `services.gradle.org` DNS resolution failed (`UnknownHostException`). Thus there is no verified Java compile, JAR, live Minecraft/Sodium test, or measured before/after FPS benchmark from this environment. No claim of 1000 FPS is made.

## GitHub artifact

The Windows GitHub workflow builds the mod internally, embeds the JAR into the launcher, and uploads only `dist/BorshLauncher.exe`.
