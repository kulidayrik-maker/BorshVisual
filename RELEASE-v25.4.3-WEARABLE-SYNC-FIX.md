# BorshVisual v25.4.3 — Wearable sync and duplicate-wing fix

- Replaced mtime/size-only model reload detection with exact payload comparison.
- Model JSON is polled every 5 ticks, so the active item changes quickly while Minecraft is open.
- Failed replacement payloads clear the previously rendered model instead of leaving stale wings/pets visible.
- Legacy pet/effect selection files are reloaded during gameplay instead of only during client startup.
- Imported 3D models take priority over legacy pets, cosmetic effects and procedural wings.
- Procedural wings default to disabled and are explicitly disabled by the launcher whenever a wearable is selected or removed.
- Each 3D selection receives a unique nonce, ensuring rapid same-size model changes are detected.
- Launcher and Fabric mod version identifiers are synchronized to v25.4.3.

Validation performed: Python syntax compilation, JavaScript syntax check, JSON validation, model-catalog integrity check and archive integrity check. Full Gradle compilation still needs GitHub Actions confirmation.
