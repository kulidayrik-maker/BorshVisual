# BorshVisual v25.4.10 — Wearable Replacement Fix

**Minecraft:** 1.21.4  
**Fabric Loader:** 0.16.10  
**Fabric API:** 0.119.2+1.21.4  
**Java:** 21

## Что исправлено

- Выбор новой 3D-косметики теперь атомарно заменяет единственный файл `config/borshvisual-model-cosmetic.json`; быстрые последовательные запросы A → B → C не создают список активных моделей и не перезаписывают общий временный файл.
- Java-рендерер сначала сбрасывает предыдущую модель, её текстуру и состояние анимации, затем загружает новый документ. Повреждённая новая модель не оставляет старую под собой.
- Превью лаунчера удаляет все корневые риги BorshVisual, помеченные как wearable, включая риги из устаревших/прерванных загрузок. Каждая новая загрузка инвалидирует прежние callback-и текстур.
- Перед экипировкой и перед запуском игры лаунчер повторно проверяет активную папку `mods` (включая вложенные каталоги) и переносит конкурирующие Pulse Cosmetics/старые Borsh renderers в `.minecraft/borsh/.borsh-backups/old-mods/`.
- Если конфликтующий JAR уже был загружен запущенным JVM, интерфейс сообщает о необходимости полного перезапуска Minecraft. Перенос JAR с диска сам по себе не может выгрузить классы из уже работающего процесса.
- Добавлены регрессионные проверки смены A → B → C, снятия/повторного надевания и карантина реального `pulse-free.jar`.

## Проверки

```bash
python -m py_compile launcher/borsh_launcher.py tools/test_wearable_replacement.py tools/test_renderer_conflicts.py tools/audit_cosmetics.py
python tools/test_wearable_replacement.py
python tools/test_renderer_conflicts.py
python tools/audit_cosmetics.py
node --check launcher/web/viewer.js
node --check launcher/web/app.js
node --input-type=module --check < launcher/web-src/viewer.src.js
node tools/test_cosmetic_animations.js
```

В этой рабочей среде выполнен тест с сохранённым оригинальным `pulse-free.jar`: рендерер обнаруживается и переносится в резервную папку, сам Borsh JAR остаётся на месте.

## Сборка

Требуется Java 21 и Gradle 8.12:

```bat
gradlew.bat build
```

Полная Gradle-сборка в среде подготовки не завершилась: `services.gradle.org` недоступен (`UnknownHostException`). Поэтому этот архив содержит исходный проект, а не подтверждённый готовый JAR или EXE. Workflow `.github/workflows/build.yml` собирает JAR и лаунчер в одном согласованном релизе.

## Важно при проверке

1. Полностью закрой Minecraft.
2. Запусти игру через Borsh Launcher v25.4.10, чтобы проверка активной папки модов успела убрать конфликтующий рендерер.
3. После запуска проверь переключение нескольких разных крыльев подряд. Если лаунчер сообщает о перезапуске, закрой игру полностью и запусти заново.
