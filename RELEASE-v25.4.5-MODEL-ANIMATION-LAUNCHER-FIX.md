# BorshVisual v25.4.5 — 1.21.4 model, animation and launcher fix

Target: Minecraft 1.21.4, Java 21, Fabric Loader 0.16.10, Fabric API 0.119.2+1.21.4.

## Fixed
- **Крылья - Fluger (catalogue ID 82):** lowered this model's body attachment by 0.65 blocks in the in-game renderer and by the matching 10.4 preview pixels. This is a per-model correction; other wearables keep their authored placement.
- **Питомец - Смерть (catalogue ID 192):** corrected its facing direction by 180 degrees in-game and in the launcher preview.
- **Pet animations:** both the launcher preview and the in-game renderer now parse Bedrock bone `rotation`, `position` and `scale` channels. The Death companion's idle/moving clips therefore animate the body, head, arms and leg/scale motion instead of staying static; Fluger's imported wing joints also use their authored rotation tracks in preview. Death keeps a small procedural hover/pose fallback when a catalogue clip is missing.
- **Launcher theme:** switched the UI shell to a clean Pulse-inspired red-and-white palette with white panels, light grey surfaces, and red active controls.
- **Version alignment:** launcher and Fabric mod identifiers updated to v25.4.5; Minecraft target remains 1.21.4.

## Validation
- Python syntax compilation, JavaScript syntax checks, JSON validation and an animation smoke test against catalogue IDs 82 and 192 are performed for this package.
- Gradle 8.12 compilation requires GitHub Actions or a machine with the Gradle distribution available; it cannot be claimed as locally compiled in an offline environment.
- The 3D attachments still require a live Minecraft 1.21.4 visual check to confirm exact placement against the user's skin and camera angle.
