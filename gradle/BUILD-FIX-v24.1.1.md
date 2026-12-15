# BorshVisual v24.1.1 — WorldVisuals compile fix

Fixed the eight reported Java errors in `WorldVisuals.java`: the point helper accepts boxed `Double` arguments, so integer zero literals at the compass/cross marker points were changed to double literals (`0.0`). Rendering coordinates and behavior are unchanged.

Release metadata: mod `1.8.3-v24.1.1`, launcher `2.1.2-v24.1.1`.
