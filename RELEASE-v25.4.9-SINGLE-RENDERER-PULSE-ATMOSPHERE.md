# BorshVisual v25.4.9 — Single Renderer & Pulse Atmosphere

**Target:** Minecraft 1.21.4 · Fabric Loader 0.16.10 · Fabric API 0.119.2+1.21.4 · Java 21

## Single wearable renderer

- The imported cosmetic reserves the wearable slot as soon as the valid launcher selection file is present. Legacy wings/pets/effects are therefore suppressed before the imported texture finishes loading.
- The first client tick loads the selected model immediately; subsequent disk polling remains rate-limited to every five ticks.
- The world render callback has a same-frame duplicate guard so a second invocation cannot draw a second copy of the active model in the same camera frame.
- The launcher detects old Borsh renderer classes and the Pulse Cosmetics renderer (`ru/pulse/cosmetic/render/CosmeticFeatureRenderer`, `GeckolibCosmeticRenderer`) even if a JAR uses a renamed Fabric mod ID. On launch those JARs are moved to `.minecraft/borsh/.borsh-backups/old-mods/` with unique backup names; no JAR is deleted.
- The launcher preview now uses a render-generation token. Outdated asynchronous texture loads cannot attach additional rigs after the user changes/reselects a model. Repeated requests for an already-mounted item are idempotent. Orphaned preview rigs are swept from head/body mounts before a replacement.

## Launcher art direction

- Replaced the washed-out white panel layer with a dark burgundy/charcoal base, red light bloom, subtle stage grid, vignette and glass-like panels.
- Active navigation, buttons, selected cosmetics, account gate, catalog and assistant use the same Pulse-inspired red-on-dark visual language.
- High-contrast text and focus styles retained.

## Checks run

- `python -m py_compile launcher/borsh_launcher.py` — passed.
- `node --check launcher/web/app.js` — passed.
- `node --check launcher/web/viewer.js` — passed.
- `node --input-type=module --check < launcher/web-src/viewer.src.js` — passed.
- `python tools/audit_cosmetics.py` — passed: 84 models, 789 bones, 4,170 cubes, 84 PNG textures, 47 animated models, 227 clips.
- `node tools/test_cosmetic_animations.js` — passed: 124,185 runtime animation samples and preview/source parity.
- `python tools/test_renderer_conflicts.py` — passed: Pulse Cosmetics renderer signature, a renamed Borsh renderer, and an unrelated JAR are classified correctly.
- Gradle compile was attempted, but wrapper download was blocked by `UnknownHostException: services.gradle.org`; a built JAR and in-game visual verification are not claimed.
