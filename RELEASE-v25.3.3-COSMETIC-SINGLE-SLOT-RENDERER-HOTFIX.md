# BorshVisual v25.3.3 — Cosmetic Single-Slot & Renderer Hotfix

## Fixes

- Added the missing cleanup functions to the actual launcher runtime bundle (`launcher/web/viewer.js`). The bundled viewer previously called `hModelClear`, `hRemoveLegacyWings`, and `hRemoveLegacyPet` without defining them, so switching from legacy pets/wings to imported 3D cosmetics could fail before the new model was mounted.
- Added explicit cleanup/disposal for the previous 3D model, its texture/material, legacy wing rig, and legacy pet preview.
- Added the missing `hModelType` state used by the wing animation gate. Only imported models categorised as `wings` animate explicit wing bones; pet arm/leg bones are no longer treated as wings.
- Reworked legacy pet preview anchor calculation into `playerWrapper` local coordinates, and reduced the free-floating bob offset. The companion now follows the avatar rotation rather than using a world-space coordinate as a local-space coordinate.
- Reduced the imported pet's lateral offset in launcher preview and game rendering so it sits closer to the avatar.
- Tightened in-game size envelopes for imported models to keep unusually large wings, backpacks, hats, and pets within player-relative limits.
- Kept the same one-wearable-slot behaviour: selecting an imported 3D model clears the old procedural wings and pixel pet; selecting a legacy pet/effect clears the imported model.
- Kept the full 84-model catalogue and existing red/white theme, account server, FunPay site config, and Google Drive launcher link.

## Validation performed

- Node syntax checks: `viewer.js`, `viewer.src.js`, `app.js`.
- Python syntax check: `launcher/borsh_launcher.py`.
- Cosmetic catalog JSON and texture payload validation.
- Static check that runtime cleanup helpers are defined and that only explicit wing bones are animated.

A complete Gradle build and visual run inside Windows WebView were not available in this environment. GitHub Actions must still confirm the Fabric compile, and the launcher preview should be checked after replacing the build.
