# BorshVisual v25.2.0 — Single Cosmetic Slot & Preview Fit

- One global wearable slot: one imported 3D model OR one legacy pet OR one legacy cosmetic effect. No simultaneous legacy wings / cape / hat / particles on top of it.
- Selecting a new item clears the previous slot in launcher state and Minecraft config files.
- The in-game renderer suppresses legacy local hat/wings/cape/head-halo and old particle pet/effect while an imported model is active.
- Launcher preview bundle now includes model bounding-box fit, and old pixel pet/wing overlays are removed while a 3D model is selected.
- Wings are limited to a compact preview envelope; hats, bodywear and pets have their own bounds.

Build status: JavaScript and Python syntax checks are required; full Gradle/Windows WebView run must be verified by GitHub Actions / local launcher.
