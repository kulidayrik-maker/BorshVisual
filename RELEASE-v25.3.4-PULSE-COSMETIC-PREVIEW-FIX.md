# BorshVisual v25.3.4 — Pulse cosmetic preview fix

- Preview now uses the authored model `scale` when `previewScale` is the neutral value `1`; explicit non-neutral preview overrides are preserved.
- Bundled `launcher/web/viewer.js` now handles vertical animated texture atlases exactly like the source viewer: frame repeat, initial offset and per-frame offset updates.
- The Raven preview texture has been lifted from near-black to readable charcoal while preserving its pixel-art alpha mask; preview size is increased without forcing the in-game scale.
- All 84 catalog entries and their geometry remain present.

Static checks are included in the release process. Full Gradle and Windows WebView visual testing still need to be confirmed through GitHub Actions and the user's launcher.
