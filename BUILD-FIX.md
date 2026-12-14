# CI build fix

The Fabric mod build previously used `fabric-loom` `1.9-SNAPSHOT` with Gradle 8.12.
This has been changed to the stable `fabric-loom` `1.10` release, which was released with Gradle 8.12 support.

The GitHub Actions workflow now:
- names each build/package step explicitly;
- runs Gradle with `--stacktrace --no-daemon` so the next failure includes useful diagnostics;
- fails explicitly if an expected JAR, Modrinth pack, or Windows executable is missing.

The workflow still builds the Fabric mod first, then packages the Windows launcher only after the mod JAR artifact exists.

## Verification limits

The workflow YAML and JSON files were parsed locally; Python and JavaScript syntax checks passed; the ZIP archive was integrity-tested. A complete Gradle build was not run in this environment because the Gradle distribution and Maven dependencies could not be downloaded here. The next GitHub Actions run is required to confirm the remote build succeeds.
