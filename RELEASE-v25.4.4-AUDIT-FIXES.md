# BorshVisual v25.4.4 — Audit bugfixes

- Wearable occupancy now reflects a successfully loaded 3D model, not merely the existence of a JSON file. Invalid or stale payloads no longer suppress legacy cosmetics and visual overlays after the model has been cleared.
- Launcher startup preserves the user's procedural-wing preference when no pet, legacy effect, or 3D wearable is selected. Wings are still disabled when a wearable occupies the shared slot.
- Bone and cube matrix pushes now always have matching pops, including when malformed model data throws during rendering. A bad cosmetic can no longer leave nested render matrices on the stack.

Validation performed: Python syntax compilation, JavaScript syntax checks, JSON validation, model-catalog structural/texture checks and ZIP integrity check. Full Gradle compilation could not be run in this environment because Gradle 8.12 could not be downloaded (network DNS unavailable); GitHub Actions build confirmation is still required.
