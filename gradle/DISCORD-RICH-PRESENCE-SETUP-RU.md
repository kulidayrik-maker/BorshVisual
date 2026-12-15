# Discord Rich Presence — BorshVisual v25

## Что показывает
- Пока открыт лаунчер: `BorshVisual Launcher` / `В лаунчере`.
- После запуска Minecraft: `BorshVisuals в игре`; состояние показывает одиночный мир или адрес сервера и число игроков.
- Когда игра закрывается, лаунчер снова показывает своё состояние.

## Обязательная настройка Discord
1. Открой Discord Developer Portal: https://discord.com/developers/applications
2. Создай Application с названием `BorshVisual`.
3. Скопируй **Application ID** (это публичный ID приложения, не токен и не secret).
4. В разделе Rich Presence / Art Assets загрузи квадратную картинку с ключом `borshvisual` (необязательно, но тогда появится иконка).
5. В GitHub открой Settings → Secrets and variables → Actions → Variables и добавь Repository variable `BORSH_DISCORD_APP_ID` со значением Application ID.
6. Запусти новый GitHub Actions build. Новый EXE получит этот ID из `launcher/build_config.json`; лаунчер запишет тот же ID в `config/borsh-discord-app.txt` игрового профиля.

Если запускаешь лаунчер из исходников, впиши ID в `launcher/build_config.json` в поле `discord_app_id`. Для уже собранного EXE можно добавить `discord_app_id` в `%APPDATA%\BorshLauncher\config.json` и перезапустить лаунчер.

Discord должен быть запущен на том же компьютере. Rich Presence не требует Discord Bot Token. Если Application ID пустой, интеграция просто отключается без ошибки.
