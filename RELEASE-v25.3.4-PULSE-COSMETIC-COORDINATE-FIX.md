# BorshVisual v25.3.4 — Pulse cosmetic scale and mount correction

## What changed
- Removed generic preview scale fitting. 3D cosmetics now keep each Pulse model's authored `scale`.
- Removed the extra 0.68 X multiplier on pets; model `x/y/z` offsets are preserved exactly.
- Corrected the launcher preview's BODY mount origin for skinview3d: its body group is centred 6 px below the Pulse upper-body attachment reference.
- Applied the same authored transform rules in the Minecraft renderer.
- Gently lifted the Raven texture's dark mid-tones so feather detail is visible on the dark red/black preview background while keeping its charcoal appearance.

## Important testing note
Static JavaScript/JSON/Python checks and archive integrity checks are performed for this release. A full Gradle build and an actual Windows WebView/Minecraft render still need to be confirmed through GitHub Actions and the user's client.
