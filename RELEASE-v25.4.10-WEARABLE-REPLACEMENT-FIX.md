# BorshVisual v25.4.10 — Wearable Replacement Fix

## Root cause addressed

A wearable should be a single active slot, not a growing collection of attached models. The launcher preview and the in-game mod now both enforce replacement semantics. The launcher also removes competing Pulse Cosmetics or old Borsh renderers from the active game instance before the next game start.

## Changes

### Launcher preview
- Sweeps all tagged Borsh wearable roots below the player wrapper before a new model is mounted.
- Invalidates pending texture callbacks on every selection change.
- Removes the previous rig from its actual parent, rather than assuming it is still attached to the most recently remembered mount.
- Tags imported model roots with their cosmetic ID for cleanup and diagnostics.

### In-game mod
- Clears the previous selected model, texture and animation tracks before parsing a changed selection document.
- Maintains one authoritative selected `JsonObject`; no collection of wearable models is accumulated.
- Keeps legacy procedural wings/pets/effects disabled while the imported model owns the wearable slot.

### Launcher / mod integration
- Writes a new selection atomically with a unique temporary file for every request.
- Re-scans the active instance's `mods` tree when a wearable is selected and before launch.
- Backs up competing Pulse Cosmetics and renamed/older Borsh renderer JARs under `.minecraft/borsh/.borsh-backups/old-mods/`.
- Reports that a full Minecraft restart is required when the conflicting renderer was already loaded in the current JVM.

## Regression coverage

- A → B → C selection leaves only C in the one active selection file.
- Clear → re-equip works.
- Real `pulse-free.jar` renderer signatures are detected and quarantined; `borshvisual.jar` is preserved.
- 84-model catalogue structural audit and 47-model / 227-clip animation parity suite pass.
- Python and JavaScript syntax checks pass.

## Build limitation

Gradle 8.12 could not be downloaded in this environment because `services.gradle.org` returned `UnknownHostException`. No claim is made that a JAR/EXE was built or visually tested in a live Minecraft session.
