# BorshVisual v25.4.2 — In-game body mount height fix

- Fixed the Minecraft renderer's BODY attachment origin for Pulse `pos: 1` cosmetics.
- BODY-mounted wings, backpacks and pets now attach at the vanilla player model pivot (entity Y + 1.5 blocks), matching `PlayerEntityModel.body`.
- Preserved per-model `x`, `y`, `z`, scale, yaw, pitch and roll offsets.
- Launcher preview is unchanged; this patch only corrects the in-game world renderer mount height.

Validation: source-level mount mapping and archive integrity checked. A full Gradle build and in-game render still require GitHub Actions / the user's Minecraft client.
