# BorshVisual v25.4.0 — Pet Depth & Alignment Fix

- Fixed pet/head cosmetic depth handedness in the launcher preview.
- Pet and head models retain authored Bedrock depth; only wings and bodywear are depth-mirrored behind the player.
- Keeps the single-cosmetic equipment flow and Pulse-authored scale/position values.
- Rebuilt the actual `launcher/web/viewer.js` runtime bundle from `viewer.src.js`.

Build verification: JavaScript bundle and JSON/catalog checks passed. Gradle compilation must be verified by GitHub Actions.
