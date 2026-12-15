# BorshVisual v25.4.1 — Auto Equip & Smooth Animation

- Selecting any 3D cosmetic card now immediately equips it; previous 3D/legacy wearable is replaced.
- Equipment writes are serialized so the last clicked item wins even during rapid switching.
- Removed the redundant “Надеть в игре” action; selection persists directly to the active Minecraft instance config.
- “Снять предмет” is bound once outside preview rendering and clears the shared wearable slot, including legacy pet/effect state.
- Runtime viewer bundle and viewer source both use frame-time-based wing smoothing.
- Minecraft reloads changed cosmetic config every 5 client ticks (about 250 ms) and uses eased keyframe interpolation.

The mod is local-rendered only; other players still require the account/server cosmetic relay for shared display.
