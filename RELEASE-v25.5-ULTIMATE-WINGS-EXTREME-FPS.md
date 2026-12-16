# BorshVisual v25.5 — Ultimate Wings & FPS Foundation

**Target:** Minecraft Java 1.21.4 · Fabric · Java 21

## Implemented in this source update

### Wing attachment
- All 20 catalogue entries of type `wings` now use one upper-back mount (`1.48` blocks from entity feet) instead of applying launcher-stage Y offsets to the in-game body pivot.
- Authored per-model X/Z/scale/rotation are retained; the catalogue Y preview offset is ignored for wings. This removes the `-0.65..-1.30` block offsets that dropped several wings toward the legs.
- The renderer uses interpolated entity position and interpolated entity yaw so the rig follows the player's facing direction while turning, including stationary third-person turns.
- Added a small local back-depth offset; all wings still use their original geometry and animation tracks.

### FPS / Performance
- Added persistent Balanced, Performance, Competitive and Ultra profiles.
- Added optional Smart Performance with a 3-second hysteresis interval and adaptive quality scale.
- Added live frame-time sampling (up to 60 seconds), average FPS, estimated 1% low FPS and Java heap telemetry.
- Profiles affect Borsh's own decorative geometry tessellation and aura particle budgets. They do not silently change vanilla video settings or server behavior.
- Added an in-client `FPS Boost` tab with profile selection, Smart Performance toggle and live telemetry.

## Verification

Passed:
- All existing wearable replacement tests (A → B → C, clear/re-equip, stale preview rig cleanup).
- Pulse/renamed-Borsh renderer conflict detector tests.
- Full cosmetic catalogue audit: 84 models, 789 bones, 4,170 cubes, 84 PNGs, 47 animated models, 227 clips, 124,185 animation parity samples.
- New wing-mount regression: all 20 wing catalogue entries use the upper-back anchor and no longer apply catalogue Y offsets in-game.
- Python syntax checks and launcher JavaScript syntax checks.

Not yet verified:
- Gradle build/JAR: wrapper download failed with `UnknownHostException: services.gradle.org`.
- In-game screenshots and live Sodium compatibility cannot be confirmed in this environment.
- This is the first v25.5 foundation, not a claim that every optional feature in the larger specification (full benchmark harness, occlusion culling, motion blur, all HUD modules) is complete. Those require separate implementation and controlled in-game performance testing.
