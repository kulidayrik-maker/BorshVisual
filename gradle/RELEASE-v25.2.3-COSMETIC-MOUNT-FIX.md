# BorshVisual v25.2.3 — Cosmetic Mount Fix

- Enforces one active wearable across imported 3D cosmetics, legacy pets and legacy cosmetic effects.
- Removed the extra +6px body pivot compensation in the launcher preview; that offset pushed torso accessories up toward the head.
- Corrected the in-game body mount from 1.5 blocks (head height) to 0.75 blocks (torso pivot). Hats remain mounted at 1.5 blocks.
- Increased the preview safety envelopes to sensible player-relative dimensions while still clamping oversized Pulse source models.
- Kept the actual bundled `launcher/web/viewer.js` and source `viewer.src.js` synchronized.
- Preserved all 84 original model entries and texture data.

Checks: Node syntax checks, Python compilation, JSON parsing, catalog counts and ZIP integrity. Full Gradle compile and native Windows WebView visual testing are not confirmed in this environment.
