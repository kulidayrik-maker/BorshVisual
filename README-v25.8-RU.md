# BorshVisual v25.8 — Wing Mount & Pet Facing Fix

**Minecraft:** Java Edition 1.21.4  
**Loader:** Fabric 0.16.10  
**Java:** 21  
**Mod version:** `1.8.28-v25.8`  
**Launcher version:** `3.1.21-v25.8`

## Что исправлено

Все модели остаются в исходном типе/слоте из каталога: крылья — это крылья на спине, питомцы — отдельная категория. Слова «как питомец» в описании бага не переводились в изменение типа или размера крыльев.

- Все 20 предметов типа `wings` остаются крыльями и крепятся к спине через единый upper-back anchor.
- Для проблемных крыльев пересчитаны только координаты крепления по корневым pivot моделей: Jaguar, Pulse, Ghoul, Guard, Dark, Fluger, Trident/Broya, Aquich, Easter, Angel, Dragon, Diamond, Spider и Aurum.
- Размер каждой модели сохраняется из каталога. Fluger остаётся с исходным `scale = 1.1`; никаких миниатюрных исключений нет.
- Spider получает небольшое боковое смещение, но остаётся в слоте крыльев на спине.
- Удалён старый preview-only сдвиг Fluger на `-0.65` блока, который рассинхронизировал лаунчер и игровой рендер.
- Все 24 питомца получают общую коррекцию направления в игровом renderer; Raven сначала нормализуется из исходного поворота 90°, а Death сохраняет ранее проверенную ориентацию.
- Позиция и yaw игрока остаются интерполированными, чтобы косметика следовала за поворотом персонажа.

## GitHub Actions: скачивается только лаунчер

Workflow `.github/workflows/build.yml` теперь выполняет всё в одном Windows job:

1. Собирает Fabric-мод внутренним шагом.
2. Встраивает совпадающий JAR мода внутрь ресурсов лаунчера.
3. Собирает web-viewer из исходника.
4. Упаковывает один `BorshLauncher.exe`.
5. Публикует только один Actions artifact — `BorshLauncher`.

Отдельные JAR, Modrinth pack, архив с несколькими файлами и Account API artifact не публикуются. Launcher продолжает сам устанавливать Minecraft/Fabric/Fabric API и встроенный BorshVisual в игровую папку.

## Проверки

```bash
python tools/audit_cosmetics.py
node tools/test_cosmetic_animations.js
python tools/test_wearable_replacement.py
python tools/test_renderer_conflicts.py
python tools/test_weather_and_fps_v256.py
python tools/test_wing_mount_v258.py
python -m compileall -q launcher tools auth_server
node --check launcher/web/app.js
node --check launcher/web/viewer.js
node --input-type=module --check < launcher/web-src/viewer.src.js
```

Проверки источников и каталогов не заменяют запуск Minecraft. Обязательна визуальная проверка после сборки в Minecraft 1.21.4, отдельно с Sodium и без него.
