# BorshVisual v24.0 — Pulse Feature Ideas + Account Registration

- Полностью серверная регистрация/вход Borsh Account API с одноразовыми кодами активации.
- Стартовые аккаунты владельцев Yarika и Artyra хранятся как salted PBKDF2 verifiers в серверной базе; пароли не включены в исходники открытым текстом.
- Отдельный короткоживущий 12-часовой игровой токен с ограниченными правами; основной токен лаунчера больше не записывается в конфиг Minecraft.
- Синхронизация присутствия исправлена: API-ответ `players` теперь разворачивается в формат, ожидаемый модом.
- Частичные обновления фраз/граффити объединяются с предыдущим состоянием присутствия, не стирая косметику.
- Добавление/удаление друзей по персональному коду `BV-...` доступно из игрового окна и лаунчера.
- Быстрые фразы (`P`), геометрические граффити (`G`), анимированный процедурный плащ и расширенные оригинальные позы.
- Добавлен генератор батчей одноразовых кодов и подготовка строк для FunPay авто-выдачи.

## Необходимо перед первой продажей

Разверни `auth_server` на HTTPS-хостинге с постоянным хранилищем по `AUTH-SERVER-SETUP.md`. Затем создай партию одноразовых кодов через `issue_funpay_codes.bat`; после подтверждения API файл `funpay-delivery-items.txt` готов для поля FunPay.

## Проверки

- Python compile checks;
- JavaScript syntax check;
- JSON parse check;
- локальный API integration test: owner login, unique license registration, mutual friendship, game-token scope, presence GET wrapper, partial-payload merge, deletion by game nick;
- ZIP integrity.

Gradle build/Windows execution still require GitHub Actions/Windows host; do not advertise a successful game build until the Actions workflow is green.

## Pulse reference — границы реализации

В BorshVisual добавлены собственные варианты быстрого выбора фраз, геометрических graffiti-маркеров, анимированного процедурного плаща, сетевого presence и синхронизации косметики/поз. Это независимые реализации по идеям доступного reference-архива.

Не перенесены закрытые Pulse классы/ресурсы и пока не реализованы полноценный BOBJ/GeckoLib skeleton editor, emote music/audio bubbles, анимированная GIF/WebP graffiti library и server directory. См. `PULSE-FEATURE-MAP.md`.
