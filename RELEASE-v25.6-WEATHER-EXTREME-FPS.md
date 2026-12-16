# BorshVisual v25.6 — Weather & Extreme FPS

Target: Minecraft Java 1.21.4 / Fabric / Java 21.

## Implementation

- Added `WeatherSystem` with persistent client-side controls, blue rain streaks, three intensity levels, cached block-top puddle placement, translucent puddle scanlines and animated highlights.
- Added `WeatherScreen` and an eighth menu tab. Tab actions resolve by tab identity, so reordering tabs does not break the Weather/FPS destinations.
- Integrated weather in the existing AFTER_ENTITIES world pass using its already camera-translated matrix stack.
- Weather does not mutate blocks, server weather, or game rules.
- Cached puddle surface scans for 10 world ticks to avoid per-frame world lookups.
- Strengthened performance budgets for decorative geometry, cosmetic render distance, entity overlays, dropped-item markers and pearl prediction paths.
- Kept the prior wing mount, wearable replacement, model catalog and animation fixes.

## Automated checks

- Weather/FPS integration assertions: 8/8 passed.
- Wearable replacement regression: passed.
- Renderer conflict tests: passed.
- Wing mount regression: 20/20 passed.
- Cosmetic audit: 84 models, 789 bones, 4,170 cubes, 84 PNGs, 47 animated models, 227 clips; no malformed geometry, UV or animation references.
- Animation parity: 124,185 source/runtime samples passed.
- Python and JavaScript syntax checks passed.
- ZIP integrity checked after packaging.

## Explicit limitations

- Gradle build was attempted but could not start because `services.gradle.org` failed DNS resolution (`UnknownHostException`). No JAR is claimed as compiled.
- No live Minecraft/Sodium test or FPS benchmark was possible here.
- The rain and puddles are custom client-side line geometry, not a full shader-based physically reflective water surface. Their appearance depends on the active renderer and graphics settings.
- FPS profiles reduce BorshVisual's own work; they do not directly reconfigure vanilla/Sodium settings and do not guarantee a fixed FPS gain.
