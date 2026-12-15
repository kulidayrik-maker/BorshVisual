# BorshVisual v25.2.1 — Cosmetic Slot & Alignment Fix

- Enforces a single wearable choice across imported 3D cosmetics, legacy pets and legacy effects.
- Repairs legacy conflicting saved configurations at launcher startup.
- Makes clearing the imported cosmetic clear all wearable slot config files.
- Prevents legacy aura particles, halos and orbit accessories from stacking over the currently equipped wearable.
- Matches Pulse renderer transform order: player-part pivot/rotation → 180° Z rotation → authored item offset → item yaw/pitch/roll → scale.
- Matches Pulse Bedrock bone/cube rotation order (Z → Y → X), including the authored pivot transforms.
- Corrects preview offset signs so the imported Pulse offsets are applied in the same model-space direction as the source renderer.
- Applies strict per-category bounds to imported models in the launcher preview and in-game renderer.
- Updates the actual bundled `launcher/web/viewer.js` loaded by the EXE as well as `viewer.src.js`.

This release has JavaScript/Python/JSON and ZIP integrity checks. Full Gradle compilation and native Windows WebView visual testing are still required in GitHub Actions/Windows.
