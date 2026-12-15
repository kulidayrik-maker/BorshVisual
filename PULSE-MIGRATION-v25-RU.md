# PulseVisuals → BorshVisual v25: перенос и адаптация

Исходники Pulse в приложенном архиве рассчитаны на Minecraft 1.21.11 / Fabric API 0.141.6, BorshVisual — на Minecraft 1.21.4 / Fabric API 0.119.2. Поэтому несовместимые миксины и render pipeline не копировались вслепую. Ниже — что уже интегрировано и что требует отдельного порта.

## Добавлено в BorshVisual v25
- Discord Rich Presence для лаунчера и игры: разные состояния, сервер/одиночный мир и количество игроков. Один Application ID используется обоими процессами.
- Inventory HUD: компактная 27-слотовая панель на обычном рендерере Minecraft.
- Totem Bar HUD: количество тотемов с иконкой.
- TNT Timer HUD: ближайший зажжённый TNT, время до взрыва и число зарядов рядом.
- Hit Counter HUD: серия атак по одной цели с затухающим индикатором.
- Gradle Wrapper 8.12 для повторяемой сборки и CI.

## Уже было в BorshVisual до этого переноса
- ClickGUI с вкладками и поиском, HUD и Target HUD, графики FPS/пинга, Dynamic Island.
- Свои 3D-ауры, крылья, плащ, China Hat, орбиты, частицы и kill effects.
- Колесо эмоций, позы, Party, друзья, фразы и геометрические граффити.

## Не переносилось автоматически (нужен отдельный совместимый порт)
- Motion Blur / Body Glow и Post-Processing Framebuffers — завязаны на render pipeline 1.21.11 и mixin points.
- BOBJ / GeckoLib model rig и emote renderer — нужен перенос формата и рендера под 1.21.4.
- GIF/WebP graffiti — нужен совместимый декодер плюс новый decal renderer; один декодер не сделает отображение.
- Pulse Inventory Manager и расширенный Keybind GUI — требуется адаптировать Screen/Input API и привязки к существующему Borsh config.
- Другие mixins и render handlers Pulse — несовместимы без пофайловой адаптации.

## Проверки и ограничения
Python-синтаксис лаунчера проверяется отдельно. Полная Gradle-сборка в среде подготовки не завершилась, потому что среда не смогла скачать Gradle 8.12 (`UnknownHostException`). Поэтому этот архив нельзя считать подтверждённо собранным JAR; после загрузки на GitHub запусти Actions build и пришли лог, если он завершится с ошибкой.
