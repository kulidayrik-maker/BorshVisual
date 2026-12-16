# BorshVisual v25.8 — Release / Audit Report

Target: Minecraft Java 1.21.4 · Fabric · Java 21

## Source changes

### Wings
All 20 catalog entries of type `wings` remain attached to the player's back. No wing is reassigned to the pet slot and no authored scale is reduced. Fourteen user-reported rigs receive position-only root-mount corrections derived from their root-bone Y pivot, bringing the attachment point to approximately 1.40 blocks above entity feet. The catalogue geometry, animation payload and scale are retained. Spider has a small lateral offset. The launcher preview uses the same position corrections; the old Fluger-only `-0.65` preview displacement was removed.

### Pets
The in-game renderer applies a shared 180-degree forward-facing correction to every pet except Death, whose orientation had already been verified. Raven's authored yaw of 90 degrees is normalized before the shared correction. No pet scale or geometry changes are made.

### GitHub delivery
The workflow has one Windows job and one published artifact: `BorshLauncher.exe`. The Fabric JAR is an internal build product copied into the launcher's packaged `mod/` resources; it is not separately uploaded. Modrinth pack, standalone JAR, complete ZIP and Account API artifacts are no longer uploaded.

## Checks run locally

- Cosmetic catalogue structural audit.
- Animation parser / runtime parity test.
- Wearable A→B→C replacement and stale preview rig regression.
- Renderer conflict detector.
- Weather/FPS integration regression.
- New wing-mount and pet-facing checks.
- Python and JavaScript syntax checks.
- ZIP integrity test for the delivered source archive.

## Limitations

The local environment cannot download Gradle 8.12 because `services.gradle.org` fails DNS resolution (`UnknownHostException`). Therefore this environment did not produce or verify a compiled Fabric JAR or Windows EXE. The revised GitHub Actions workflow is configured to perform that build on `windows-latest` and publish only the launcher. No actual Minecraft/Sodium runtime screenshot or FPS benchmark is claimed here.
