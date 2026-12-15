# BorshVisual v25.4.1 — Auto Equip & Cosmetic Polish

- Selecting any 3D cosmetic card equips it immediately; the separate Apply button was removed.
- A new selection replaces the previous item in the shared wearable slot (wings, pets, hats, bodywear).
- The Remove button always clears the persisted model cosmetic and preview.
- Wearable writes are serialized so rapid clicks leave the last selected item equipped.
- Preview animation easing is frame-rate independent and pet idle motion is smoother.
- Root rotation order now follows Pulse's original Z → Y → X render transform in preview and in-game rendering.
- Updated launcher and mod version identifiers to 3.1.11-v25.4.1 / 1.8.18-v25.4.1.

Validation: JavaScript syntax, Python syntax, catalogue JSON and ZIP integrity checked. A full Gradle build and Windows WebView runtime test are still required.
