# BorshVisual v24.1.2 — WorldVisuals Java compile fix

GitHub Actions reported that the local coordinate and basis variables captured by the graffiti projection lambda were not effectively final.

`WorldVisuals.drawGraffiti` now copies the calculated origin and face basis into `final` local values before creating the `BiFunction`. The drawing math and geometry are unchanged.

Also corrected the project, mod metadata, and launcher version labels to v24.1.2 / mod 1.8.4.

Validation performed: source inspection, ZIP integrity, JSON parse, and a standalone Java 21 lambda-capture compile check. A full Loom/Gradle build and Minecraft runtime launch still need to be confirmed by GitHub Actions.
