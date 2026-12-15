# BorshVisual v25.3.2 — Exclusive Cosmetic & Geometry Fix

- Ported Pulse's minimum-thickness expansion for zero-width/height/depth Bedrock cubes to launcher preview, runtime viewer bundle, and Minecraft renderer.
- Matched Pulse mirrored-face winding for legacy array UV and per-face UV geometry.
- Kept the runtime `viewer.js` and authoring `viewer.src.js` in sync; the packaged EXE loads `launcher/web/viewer.js`.
- Restricted automatic wing flapping to bones whose names actually identify wings. Pet arms/legs named `left` or `right` are no longer treated as wings, and authored wing rotations are preserved.
- Tightened preview and in-game model bounds so oversized pets, wings, hats and backpacks stay within a player-relative envelope.
- Legacy companion preview is now parented to the player wrapper, so it follows skin yaw/spin instead of floating at a stale screen coordinate.
- Added parent-aware cleanup for legacy pets and procedural wings to prevent stale meshes surviving a skin/model change.
- Added startup migration that normalizes old mixed wearable selections and synchronizes the active Minecraft config files: one of imported 3D model, legacy effect, or legacy pet.

Validation: Node syntax for viewer source/runtime/app, Python compilation, JSON metadata, catalog integrity and texture decoding. A full Gradle compile and Windows WebView visual regression test remain required; the current build environment cannot resolve `services.gradle.org` and does not provide a usable WebGL context.
