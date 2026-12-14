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

The launcher pages use a compact left navigation rail and page layouts based on the provided Pulse Launcher screenshots. Six cosmetics use bundled SVG thumbnails. Launcher version: 1.7.2.


## v22.5 — Active nickname synchronization

- Nick changes are saved atomically to `%APPDATA%\BorshLauncher\config.json`; the UI refreshes every visible nickname field and the profile list.
- The launch command explicitly receives the currently selected `--username` and matching `--uuid` from the saved offline profile.
- Offline UUIDs are formatted as canonical dashed UUID strings.
- The UI explains that Minecraft fixes the session username at startup: close the game completely and launch it again to apply a changed nickname.


## v23.1 — Shared servers and Microsoft account authentication

- Before each game launch, `.minecraft/servers.dat` and `.minecraft/borsh/servers.dat` are synchronized. The newer file wins; if timestamps are equal but contents differ, the default Minecraft directory wins before launch and the Borsh directory wins after game exit. A one-time `servers.dat.pre-borsh-sync.bak` backup is kept before replacing an existing target. This lets the Borsh instance retain its separate mods/config while sharing the Legacy Launcher's default server list.
- The Accounts page now accepts the **Application (client) ID** of the user's own Microsoft Entra application and offers Microsoft sign-in/sign-out. OAuth uses PKCE and a local loopback redirect `http://localhost:8765`; passwords are entered only on Microsoft's official browser page.
- The Microsoft refresh token is stored encrypted with Windows DPAPI for the current Windows user. It is refreshed before launch; the short-lived Minecraft access token, account UUID, and username are passed to `minecraft-launcher-lib` for an `msa` launch.
- The `minecraft-launcher-lib` dependency is restricted to major version 8, whose Microsoft OAuth API is used by this code.

### Microsoft OAuth setup required once

1. Create your own app registration in Microsoft Entra and enable personal Microsoft accounts.
2. Add the Mobile and desktop application redirect URI `http://localhost:8765`.
3. Copy the Application (client) ID into Accounts → Microsoft in Borsh Launcher. Do not enter a client secret or Microsoft password into Borsh.
4. New Entra applications may need Microsoft's separate Minecraft API permission approval. If sign-in returns `AzureAppNotPermitted` / HTTP 403, this approval is required; the launcher cannot bypass it.

Offline profiles remain available, but cannot authenticate to servers that require a licensed Microsoft Java account (`online-mode`).


### Сохранения одиночных миров
При запуске лаунчер синхронизирует каталоги `.minecraft/saves` и `.minecraft/borsh/saves`, после закрытия игры переносит более свежие миры обратно. Резервные копии заменяемых миров лежат в `saves/.borsh-backups`.


## Borsh Visual — работа друзей и видимость косметики

Внутриигровой список хранится локально в `config/borshfriends.txt`. При подключённой Firebase Realtime Database клиент публикует этот список в heartbeat-поле `f`. Если игрок A добавил игрока B, клиент B увидит в опубликованном списке A свой ник и сможет отображать аксессуары/анимации A. B не обязан добавлять A обратно. Оба игрока должны иметь Borsh Visual, быть на одном Minecraft-сервере и использовать один и тот же Firebase Database URL и Web API key.

В Firebase Console нужно включить **Authentication → Sign-in method → Anonymous** и создать Realtime Database. Для текущего REST-протокола минимальные правила чтения/записи (не использовать эту базу для личных или секретных данных):

```json
{
  "rules": {
    "emotes": {
      "$room": {
        ".read": "auth != null",
        "$player": {
          ".write": "auth != null"
        }
      }
    }
  }
}
```

`read` должен быть разрешён на уровне `$room`, поскольку клиент читает весь список игроков комнаты одним GET-запросом; запись разрешена отдельно для собственной записи игрока. Firebase API key является публичным идентификатором приложения, а не паролем.


## Borsh owner accounts v1.8

See `BORSH-ACCOUNTS-v1.8.md` for the Yarika/Artyra login gate, per-account Minecraft nick profiles, and shareable friend codes. The friend list is local; both players add each other's code for mutual cosmetics. A hosted backend is still required for online friend requests and paid subscription enforcement.


## v23.4 — Matched launcher + mod versions

- Launcher reads the real mod id/version from the embedded `fabric.mod.json`, not from the JAR filename.
- Installation compares SHA-256, not just file size, and replaces the instance JAR atomically.
- Renamed older JARs with mod id `borshvisual` are moved to `.minecraft/borsh/.borsh-backups/old-mods` so Fabric cannot load two copies. Other mods are untouched.
- The home screen reports the embedded and installed mod versions and whether the instance needs an update.
- GitHub Actions now publishes `BorshVisual-Windows-Complete`, a single artifact containing the Windows EXE and the matching JAR from the same workflow run. Always download that artifact for a matched installation; do not combine files from different runs.
