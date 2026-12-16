# BorshVisual v25.6 — Weather & Extreme FPS Pass

**Minecraft Java 1.21.4 · Fabric · Java 21**

## Новое

### Weather Lab
- Новая вкладка `Weather` в меню Right Shift.
- Локальный синий дождь: Light / Medium / Heavy.
- Мокрые поверхности: небольшие полупрозрачные лужи, голубые контуры и анимированные блики на твёрдых поверхностях блоков.
- Настройки сохраняются отдельно в `config/borshvisual-weather.properties`.
- Погода визуальная и клиентская: блоки мира, серверная погода и игровой баланс не изменяются.
- Поиск поверхностей для луж кэшируется на 10 игровых тиков, а не выполняется заново каждый кадр.

### FPS Boost
- Профили Balanced / Performance / Competitive / Ultra Performance.
- Профили уменьшают собственную геометрию, частицы, число обрабатываемых сущностей и дальность косметических эффектов BorshVisual.
- Smart Performance адаптирует качество с интервалом и гистерезисом.
- FPS, среднее время кадра, оценка 1% low и Java heap.
- Weather System тоже уважает FPS-профиль: Ultra отключает отрисовку луж, снижает число капель.

### Регрессии и аудит
- Сохранена общая точка крепления 20 моделей крыльев на верхней части спины.
- Сохранена логика единственного слота косметики и очистки старых моделей при замене.
- Каталог 84 косметик, текстуры, UV, геометрия и анимации повторно проверены.

## Проверки

Успешно:

```bash
python tools/test_weather_and_fps_v256.py
python tools/test_wearable_replacement.py
python tools/test_renderer_conflicts.py
python tools/test_wing_mount_v255.py
python tools/audit_cosmetics.py
node tools/test_cosmetic_animations.js
python -m py_compile launcher/borsh_launcher.py tools/*.py
node --check launcher/web/app.js
node --check launcher/web/viewer.js
node --input-type=module --check < launcher/web-src/viewer.src.js
```

**Не подтверждено:** полная Gradle-сборка, готовый JAR, запуск в реальном Minecraft и совместимость с Sodium. В этой среде Gradle Wrapper не смог скачать Gradle 8.12 из-за DNS-ошибки `UnknownHostException: services.gradle.org`. Поэтому архив — исходный проект, а не проверенный собранный мод.

FPS-профили оптимизируют только собственные системы BorshVisual; они не могут гарантировать конкретный прирост FPS и не подменяют настройки Sodium/ванильного клиента. Для измерения прироста нужен одинаковый игровой мир, одинаковые настройки и повторяемый benchmark до/после.
