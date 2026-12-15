# BorshVisual v25.4.8 — Precision Audit & Fixes

- Исправлен Catmull-Rom sampler лаунчера: `alpha²` → `alpha³`.
- Выровнена обработка `pre/post` для одиночных анимационных ключей между исходником и собранным JS.
- Исправлена семантика Bedrock `hold_on_last_frame`.
- Перепозиционированы шапки ID 175/176/177 на общий head-mount baseline.
- Усилен аудит PNG: контроль CRC каждого чанка и декомпрессия IDAT.
- Добавлены численные regression tests и парное сравнение 124 185 значений между source и bundled viewer.
- Minecraft 1.21.4 / Java 21; красно-белый лаунчер сохранён.

**Сборка:** Gradle 8.12 не удалось загрузить из-за `UnknownHostException: services.gradle.org`; JAR/EXE в этой среде не собраны и не подтверждены.
