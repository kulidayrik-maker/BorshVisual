# CI build fix

The Fabric mod build previously used `fabric-loom` `1.9-SNAPSHOT` with Gradle 8.12.
This is pinned to the published patch release `fabric-loom` `1.10.5`. The short version `1.10` is not a published plugin version, so Gradle cannot resolve it. Loom 1.10 targets Gradle 8.12.

The GitHub Actions workflow now:
- names each build/package step explicitly;
- runs Gradle with `--stacktrace --no-daemon` so the next failure includes useful diagnostics;
- fails explicitly if an expected JAR, Modrinth pack, or Windows executable is missing.

The workflow still builds the Fabric mod first, then packages the Windows launcher only after the mod JAR artifact exists. The `settings.gradle` plugin repositories already include Fabric Maven and the Gradle Plugin Portal, so they are retained.

## Verification limits

The workflow YAML and JSON files were parsed locally; Python and JavaScript syntax checks passed; the ZIP archive was integrity-tested. A complete Gradle build was not run in this environment because the Gradle distribution and Maven dependencies could not be downloaded here. The next GitHub Actions run is required to confirm the remote build succeeds.

## v22.3 — Java compile fixes

- Replaced `ClientPlayerEntity.isFallFlying()` with the mapped 1.21.4 `LivingEntity.isGliding()` API.
- Passed `ENTITY_GENERIC_EXPLODE.value()` to the three-argument `PositionedSoundInstance.master(SoundEvent, float, float)` overload.
- Renamed the wing-local `color` variable to `wingColor` to remove the duplicate local declaration in `Cosmetics.tick`.
- Bumped the mod version to 1.5.1.
