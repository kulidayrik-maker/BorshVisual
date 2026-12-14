BorshVisual v17 — Ultimate Cosmetics Update
Base: BorshVisual v16-SHAHED, Minecraft 1.21.4 / Fabric.

Added:
- v17 panel reachable from the main menu.
- Five selectable kill-effect styles plus the existing SHAHED option; right-click an effect entry to preview.
- Four aura styles and three wing particle styles, with persistent local settings.
- Cosmetic particle rendering and lightweight animated wing silhouettes in third person.
- HUD editor panel with basic saved offsets for four HUD elements.
- Cosmetic settings stored in config/borshvisual-cosmetics.properties.

Important implementation notes:
- The current wings are particle silhouettes, not a fully modeled 3D wing mesh.
- The inventory preview is a functional selection panel, not yet a full rotating 3D player viewer.
- HUD editor currently provides saved positional offsets for four entries; full drag/resize/color/opacity editing is not implemented yet.
- Aura/wing rendering currently applies locally. Showing each player's selected cosmetics to other BorshVisual users requires a compatible server-side synchronization bridge or protocol; this archive does not add a server plugin and does not claim remote sync.
- Kill effect triggers inherit v16's existing target-tracking detection limitations.
- All effects are client-side cosmetics only; they do not cause damage or modify blocks.


BorshVisual v18 Visual Update (added controls)
- Smooth Mode: reduces Borsh decorative particle load; it does not change Minecraft simulation or guarantee a fixed FPS.
- AntiFire: hides the first-person fire overlay only; fire damage and burning remain unchanged.
- No Hurt Cam: disables camera tilt from damage.
- Weather Off: hides rendered rain/snow locally.
- No Pumpkin Overlay: hides the pumpkin mask overlay.
All options are local visual settings and are saved in config/borshvisual.properties.


BorshVisual v19 — Particle Visual Update
- Added a dedicated Particles tab with 20 extra particle visuals.
- Jump takeoff sparks, landing burst, orbiting particles, soul/sprint trails, footstep rings, critical-hit sparks, damage particles, low-health hearts, portal/end/nether ambience, underwater bubbles, elytra trail, rainbow trail, glow trail, hit burst and enhanced particle hat.
- Jump ring and China Hat are rendered with particle effects; the hat is a multi-layer particle cone with orbiting highlights.
- Existing settings and saved config keys are retained.


BorshVisual v20 — Interface Refresh
- Полностью переработано главное окно визуалов: адаптивная широкая панель, более читаемые переключатели, вкладки, полоса прокрутки, счётчик активных функций и быстрые переходы.
- Переработаны настройки функций: наглядные слайдеры, состояния, выбор цвета и сохранение.
- HUD Editor получил затемнённый холст, рамки выделения и удобное перетаскивание блоков.
- Сохранены существующие названия функций, индексы, настройки и конфигурационный файл.
- Версия проекта: 1.5.0-v20.


BORSH VISUAL v21 — LAUNCHER UI UPDATE
- Added dedicated cosmetics catalog with search, category filters, sorting, selection and apply action.
- Added account profile center for the current offline nickname; Microsoft sign-in is not implemented.
- Added local mod/components browser with search and category filters; third-party Modrinth/CurseForge installation is not connected.
- Expanded navigation and responsive dark-purple UI based on the provided Pulse Launcher screenshots.
- Launcher version: 1.6.0.


BorshVisual v22 — Launcher UX Update
- Added a dedicated game profiles screen with the current Borsh Visual 1.21.4 profile. Additional independent game directories are not yet wired to launch.
- Added local offline account profiles: create, list and switch nicknames. Microsoft OAuth is not included.
- Added local crash-log diagnostics for common shader, Mixin, memory, dependency and Java errors. This is rule-based and does not send logs to an AI service.
- Added Modrinth search for Fabric projects and direct JAR installation into the Borsh mods directory, with SHA-512 verification. Required dependencies are reported but not auto-installed.
- Added CurseForge source tab placeholder; API key integration is not configured. Friends request tabs are visual placeholders until a shared online friends service exists.\n

## v22.2 — CI Plugin Resolution Fix

- Fixed Fabric Loom plugin resolution by pinning the actual published plugin version `1.10.5` instead of the non-existent short version `1.10`.
- Kept Gradle 8.12 and the existing Fabric Maven / Gradle Plugin Portal repositories.


## v22.4 — Pulse Reference UI Refresh

- Перестроена навигация лаунчера под компактную вертикальную панель с верхней строкой профиля.
- Экран сборок получил строку поиска, действия «Папка версий / Импорт / Создать сборку» и секции карточек основной сборки, пользовательских сборок и версий.
- Каталог косметики получил семиколоночную сетку, отдельную широкую область 3D-просмотра справа и отдельные SVG-превью шести реально доступных косметических эффектов. Все имеющиеся эффекты доступны без валюты.
- Друзья и моды оформлены по двухколоночной схеме с правыми боковыми панелями; AI-помощник получил отдельную историю чатов и полноразмерную область переписки.
- Экран аккаунтов получил большую сцену предпросмотра скина, правую колонку профилей и нижнюю панель управления скином.
- Кнопки вкладок заявок показывают честное состояние: сетевой сервер заявок пока не подключён. Microsoft OAuth, отдельные независимые сборки и CurseForge API не заявляются как реализованные.
- Версия лаунчера повышена до 1.7.1.
