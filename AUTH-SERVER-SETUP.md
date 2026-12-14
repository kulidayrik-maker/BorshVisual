# BorshVisual Account API — Cloudflare Workers + D1

## Что делает API

Worker отвечает за создание аккаунтов по одноразовому ключу, вход, сессии, друзей и игровую синхронизацию. Лаунчер больше не регистрирует аккаунты: он использует только `POST /v1/login` и `GET /v1/me`. Регистрация выполняется на сайте через `POST /v1/register`, передавая логин, пароль и ключ покупки.

## Текущая конфигурация

- Worker root directory: `cloudflare-worker`
- Worker name: `borshvisual-accounts`
- D1 binding: `DB`
- D1 database: `borshvisual-accounts`
- Secret: `BORSH_ADMIN_KEY` (только Cloudflare Worker Secret)

Проверка: `https://<worker-host>/health`, ожидается `{"ok":true,"service":"BorshVisual Accounts","api":1}`.

## Сборка лаунчера

GitHub repository → Settings → Secrets and variables → Actions → Variables:

- `BORSH_API_URL` — HTTPS origin Worker без `/health`.
- `BORSH_ACCOUNT_WEB_URL` — HTTPS адрес сайта аккаунтов (после публикации сайта).

GitHub Actions встраивает эти значения в `launcher/build_config.json`, который упаковывается в Windows EXE. Их также можно настроить один раз в свёрнутом блоке «Настройка подключения» в окне входа.

`BORSH_ADMIN_KEY` не должен попадать в GitHub Actions, лаунчер, сайт или выдачу покупателю. Он используется только скриптом `issue_funpay_codes.bat` для выпуска кодов к Worker.

## Аккаунты

При первом обращении Worker создаёт стартовые аккаунты владельцев `Yarika` и `Artyra` с salted PBKDF2 verifier. Остальные аккаунты появляются только после успешной регистрации с одноразовым кодом из таблицы `licenses`.

## Важное про скачивание

Само скрытие кнопки на сайте не защищает EXE, если файл лежит по публичной ссылке GitHub. Для строгого ограничения скачивания собери приватный Cloudflare R2 bucket и добавь Worker endpoint, который проверяет сессию и лицензию, затем отдаёт объект. До настройки R2 не заявляй покупателю, что прямую ссылку невозможно переслать.
