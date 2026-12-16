# BorshVisual v25.9 — проверка и статус

## Версии

- Minecraft: Java Edition 1.21.4
- Fabric API: 0.119.2+1.21.4
- Java: 21
- Fabric mod: 1.8.29-v25.9
- Launcher: 3.1.21-v25.9

## Изменения этого пакета

1. Центральная верхняя капсула с player skin, nickname, ping и FPS; старые левые верхние текстовые Watermark/FPS-подписи удалены.
2. Media HUD под капсулой: обложка, название/исполнитель и LRC-строка по таймкодам.
3. Windows SMTC мониторинг активной медиасессии; официальные поисковые ссылки YouTube / Spotify / SoundCloud; поиск синхронных строк LRCLIB.
4. Weather: синий дождь и тонкие полупрозрачные лужи с бликами/рябью; высота поверхности берётся из outline-shape блока.
5. Систематизированы категории Visuals / HUD / Utilities, добавлены точки входа Weather и Optimization в соответствующих категориях.
6. Auto Command (индекс 106), Command Safe (107), Sound Controller (108), Optimization shortcut (109), Weather shortcut (110).
7. HUD-компоненты: Arrow Nametag (94), Body Glow (95, существующая лёгкая реализация), Hit Bubble (96), Fall Damage estimate (97), Saturation HUD (98), Use Progress (99), Mace Helper (102), Hit Range (105).
8. CI по-прежнему публикует только один скачиваемый файл — `BorshLauncher.exe`; JAR собирается внутренне и встраивается в EXE.

## Проверки, выполненные локально

- `python -m py_compile` для launcher и regression scripts — PASS.
- Node syntax checks для launcher web app/viewer — PASS.
- `tools/test_wearable_replacement.py` — PASS (A→B→C, clear/re-equip, stale preview rig cleanup).
- `tools/test_renderer_conflicts.py` — PASS.
- `tools/audit_cosmetics.py` — PASS: 84 модели (20 wings, 25 hats, 15 bodywear, 24 pets), 789 bones, 4,170 cubes, 84 PNG с CRC/IDAT, 16,885 UV mappings, 47 animated models, 227 clips, 2,063 channels, 63,124 keyframes.
- `tools/test_cosmetic_animations.js` — PASS: 124,185 parity samples, all 84 models build in preview.
- `tools/test_weather_and_fps_v256.py` — PASS: 8 weather/FPS integration checks, including loaded block surface height and translucent puddle fill.
- `tools/test_wing_mount_v258.py` — PASS: 20/20 wings, 14 specific mount corrections, all 24 pets forward-facing; Death orientation retained.
- `tools/test_v259_features.py` — PASS: config arrays aligned (111), new utilities, top HUD/media integration, wet-surface geometry and launcher-only CI artifact.
- ZIP integrity — PASS: `unzip -t` reported no errors; project root and required workflow/source files are present.

## Что не удалось подтвердить

`./gradlew build --no-daemon --stacktrace` не дошёл до Java-компиляции: Gradle wrapper не смог разрешить `services.gradle.org` (`UnknownHostException`). Поэтому в этом окружении нет подтверждённого JAR и не проводился реальный запуск клиента Minecraft/Sodium. GitHub Windows runner должен выполнить полноценную компиляцию при запуске workflow.

Визуальная проверка мокрых блоков и Media HUD непосредственно в Minecraft также не выполнялась в этой среде.

## Ограничения интеграции музыки

- YouTube / Spotify / SoundCloud поиск открывается на официальных сайтах во внешнем браузере; лаунчер не извлекает защищённые страницы или аудио.
- Текущий title/artist/cover читаются из Windows System Media Transport Controls. Это зависит от того, публикует ли конкретный браузер/плеер медиасессию.
- Синхронные lyrics доступны только если LRCLIB содержит подходящую запись с timestamp-строками; автосохранение требует совпадения title/artist. Нет гарантии покрытия всего каталога.
- Нет записи микрофона/звука, аудио-распознавания или скачивания треков.

## Оставшиеся отдельные задачи

Custom Enchant, полноценный Font Blur, Item Physic, Motion Blur, Self Nametag, Fake Player, Free Look и Nimb не заявляются готовыми. Custom Hand пока покрывается существующей Hand Animations. Body Glow и Tab Customizer — облегчённые версии, не полноценные shader/UI редакторы. Totem Effect остаётся базовой функцией, а не большим набором отдельных анимаций.
