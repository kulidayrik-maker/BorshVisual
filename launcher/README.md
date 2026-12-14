# Borsh Launcher

Окно в стиле Pulse: 3D-скин, питомцы, список друзей, кнопка «Играть». Сам находит `.minecraft`, докачивает Minecraft 1.21.4 + Fabric 0.16.10 + Fabric API,
кладёт мод в `.minecraft/borsh/mods` и запускает игру (офлайн-режим, ник из лаунчера).

Вкладка «Друзья» и экран «Друзья» внутри Borsh Visual используют общий файл `.minecraft/borsh/config/borshfriends.txt`.
Добавляй и удаляй ники в лаунчере до запуска игры или прямо в игровом меню — список общий для этой установки на компьютере.

* Готовый `BorshLauncher.exe` — артефакт GitHub Actions (вкладка Actions → build → BorshLauncher).
* Из исходников: `pip install -r requirements.txt && python borsh_launcher.py` (нужен `mod/borshvisual.jar` или `../build/libs/*.jar`).
* Интерфейс без лаунчера (демо): открой `web/index.html` в браузере.
* Пересобрать 3D-вьюер: `cd web-src && npm i && npm run build`.
* Данные лаунчера: `%APPDATA%\BorshLauncher` (ник, питомец, скин, лог).

## v14 — Target HUD, косметика и уведомления

- Target HUD теперь плавно появляется/исчезает, удерживает цель ещё 1,15 секунды, анимирует шкалу здоровья и показывает предмет в руке игрока.
- В лаунчере появилась вкладка «Косметика»: нет эффекта, гало, крылья, аура, сердца и искры. Выбор сохраняется и передаётся моду через `config/borshcosmetic.txt`.
- Косметические частицы отображаются у себя и у друзей с Borsh Visual, если настроен сервер синхронизации.
- Уведомления теперь идут очередью, показываются одновременно до трёх карточек и сохраняются в истории до 30 событий. Добавлены уведомления о входе/выходе друзей и запуске их анимаций.
- Центр уведомлений доступен из нижней панели меню мода → «События».

Примечание: приглашения в друзья и личные сообщения между разными компьютерами требуют настроенного общего сервера/аккаунтов. В этой сборке реализованы локальные события и уведомления о друзьях в сети при подключённом Firebase Realtime Database.


## v16 — Legendary Kill Effect SHAHED

- В лаунчере добавлена отдельная вкладка **Kill Effects** с выбором SHAHED, предпросмотром и статусом выбранного эффекта.
- Выбор хранится в `config/borshkillfx.txt`; предпросмотр передаётся через `config/borshkilldemo.txt`.
- Эффект локальный и косметический: частицы не создают сущностей, не наносят урон и не меняют блоки.
- В Minecraft реализован визуальный пролёт из случайного направления неба, серый дымный след, финальное пикирование, огненная вспышка и рассеивающийся чёрный дым. Несколько эффектов могут идти одновременно.
- Для проверки предпросмотра Minecraft должен быть запущен с Borsh Visual.

Примечание: модель дрона в превью лаунчера сделана CSS-иллюстрацией с псевдо-3D-поворотом; игровой силуэт собран из частиц, а не из отдельной полноценной 3D-модели. Обнаружение убийства сейчас опирается на отслеживание текущей цели клиента и поэтому не гарантирует срабатывание для каждого убийства/снаряда.


## v17.1 — Borsh Visual Launcher & Title Screen

- Добавлена фирменная анимированная заставка Borsh Visual при открытии лаунчера.
- Обновлена главная сцена лаунчера: фирменный знак, статус клиента, более цельная чёрно-фиолетовая тема.
- Главное меню Minecraft заменено на собственный экран Borsh Visual: анимированный фон, меню одиночной/сетевой игры, визуалов и настроек, информационная панель клиента.
- Версия лаунчера повышена до 1.3.0.

Примечание: это фирменная заставка лаунчера и собственное главное меню игры. Ранний технический экран загрузки Mojang до запуска меню пока не заменён.


## v20 — Interface Refresh
- Обновлены главное меню визуалов, экран параметров, HUD Editor и экран уведомлений.
- Обновлены стили лаунчера: адаптивная сетка, hover/focus состояния, аккуратные скроллбары и reduced-motion.
- Версия лаунчера и клиента: 1.5.0.


## v22.4 — Pulse reference layout

The launcher pages now use a compact left navigation rail and page layouts based on the provided Pulse Launcher screenshots: grouped build cards, cosmetics catalogue with a large preview column, friends/mods side panels, an assistant history rail, and an account profile sidebar with a large skin preview. Six actual cosmetics use bundled SVG thumbnails. The launcher remains local/offline for profiles and friends; no Microsoft OAuth or network friends service is implied. Launcher version: 1.7.2.


## v22.5 — Active nickname synchronization

- Nick changes are saved atomically to `%APPDATA%\BorshLauncher\config.json`; the UI refreshes every visible nickname field and the profile list.
- The launch command explicitly receives the currently selected `--username` and matching `--uuid` from the saved offline profile.
- Offline UUIDs are formatted as canonical dashed UUID strings.
- The UI explains that Minecraft fixes the session username at startup: close the game completely and launch it again to apply a changed nickname.
