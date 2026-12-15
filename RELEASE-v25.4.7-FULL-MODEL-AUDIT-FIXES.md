# BorshVisual v25.4.7 — Full Model Audit & Animation Fixes

Target Minecraft version remains **1.21.4**.

## Full catalogue audit

- 84 models: 20 wings, 25 hats/head accessories, 15 back items, 24 pets.
- 789 bones and 4,170 cubes.
- 84/84 embedded PNG textures valid.
- 16,885 UV face mappings checked.
- 47 animated models, 227 source clips, 2,063 channels, 63,124 keyframes. The preview importer also built all 84 rigs (789 bones, 4,170 cube meshes).
- No missing bone parents, duplicate bone names, parent cycles, invalid transforms, malformed animation channels, broken texture payloads, or UV mappings outside texture bounds.

## Fixes

- Normalize namespaced Pulse animation clip names and resolve Angel legacy bone names.
- Correct Catmull-Rom neighbour sampling and preserve pre/post, step, and easing metadata.
- Extend seven clip durations to include their final authored keyframes.
- Improve water/sneak/elytra state selection.
- Use GUI-authored animation in launcher model preview when available.
- Keep Death's 180-degree direction correction isolated to launcher preview; the Minecraft renderer keeps the already-correct in-game orientation.
- Preserve the Pulse-inspired red/white launcher theme and Minecraft 1.21.4 build setup.

## Validation

`python tools/audit_cosmetics.py` and `node tools/test_cosmetic_animations.js` pass. The latter tests both source and bundled preview parsers over 124,185 exact-keyframe/midpoint samples across all 47 animated models. JavaScript syntax checks and Python bytecode compilation pass.

Gradle 8.12 could not be downloaded in the build environment, so a compiled mod JAR and Windows EXE have not been verified here. Live visual confirmation in Minecraft 1.21.4 remains required for final position/orientation tuning.
