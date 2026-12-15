# BorshVisual v25.2.2 — Single Cosmetic + Preview Coordinate Fix

- Enforced one wearable selection across the 3D model, legacy pet, and legacy cosmetic effect slots.
- Removed automatic try-on of the first catalogue model when opening Cosmetics. No item is shown until the user selects one, unless one is already equipped.
- Added/extended the remove action so a preview-only item can also be cleared.
- Corrected the launcher preview's coordinate conversion: the 3D skin viewer is already in world coordinates, so Pulse's inner 180-degree Z rotation must not be applied a second time.
- Corrected bone and cube Euler order to Pulse's Z → Y → X order; item root uses Y → X → Z.
- Compensated the skinview3d torso mesh's -6px center offset to align accessories to the same body pivot used by Pulse.
- Tightened scale envelopes for wings, hats, bodywear, and pets.
- Corrected the in-game custom renderer to use the final world coordinate frame and positive pitch.

Validation: JavaScript syntax, Python syntax, JSON catalog, and ZIP structure checked. Full Gradle compile and Windows WebView visual testing are not available in this environment; verify the new preview and GitHub Actions build before release.
