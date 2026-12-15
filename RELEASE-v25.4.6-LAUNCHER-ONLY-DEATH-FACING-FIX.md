# BorshVisual v25.4.6 — launcher-only Death preview orientation fix

Target: Minecraft 1.21.4, Java 21, Fabric Loader 0.16.10, Fabric API 0.119.2+1.21.4.

## Fix

- Removed the Death pet's 180-degree facing correction from the in-game `ModelCosmetics` renderer. The user confirmed the pet already faces correctly in Minecraft.
- Kept the 180-degree correction exclusively in the launcher 3D preview (`launcher/web-src/viewer.src.js` and the shipped `launcher/web/viewer.js`) because the backwards-facing issue occurs only in the launcher.
- No change to the Fluger mount adjustment, skeletal animation playback, or the red/white Pulse-inspired launcher theme.
- Bumped release metadata to v25.4.6. Minecraft target remains 1.21.4.

## Validation

- Checked that the 180-degree Death correction exists only in launcher preview code and not in the in-game renderer.
- Parsed Fabric metadata and the Pulse model catalog as JSON.
- Python launcher syntax and JavaScript syntax checked.
- ZIP integrity checked after packaging.
- Full Gradle build must still be run in an environment able to download Gradle 8.12 and dependencies.
