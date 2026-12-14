# BorshVisual Account API — Cloudflare Workers + D1

Этот каталог — отдельный Cloudflare Worker-проект. **Не разворачивайте корень репозитория**: в корне находится Fabric/Gradle-проект и Python API для Render. Для Cloudflare Workers используйте Root directory `cloudflare-worker`.

## 1. Создать D1

В Cloudflare Dashboard откройте Workers & Pages → Storage & databases → D1 SQL Database → Create database.
Имя: `borshvisual-accounts`. Скопируйте Database ID и замените `PASTE_D1_DATABASE_ID_HERE` в `wrangler.toml`.

## 2. Секрет администратора

В настройках Worker → Settings → Variables and Secrets создайте secret `BORSH_ADMIN_KEY` со случайным длинным значением. Не добавляйте его в GitHub, FunPay или launcher.

## 3. GitHub Workers Builds

- Repository: `kulidayrik-maker/BorshVisual`
- Production branch: `main`
- Root directory: `cloudflare-worker`
- Build command: оставить пустым
- Deploy command: `npx wrangler d1 migrations apply borshvisual-accounts --remote && npx wrangler deploy`
- Protect with Cloudflare Access: OFF (игровые клиенты должны иметь доступ к публичному API; API проверяет Bearer tokens сам)
- Preview builds: OFF на первом запуске
- Worker name: `borshvisual-accounts` (должен совпадать с `name` в wrangler.toml)

## 4. Проверить

После успешного deploy открой `https://borshvisual-accounts.<your-subdomain>.workers.dev/health`.
Ожидаемый ответ: `{"ok":true,"service":"BorshVisual Accounts","api":1}`.

## Поддерживаемые API-маршруты

`GET /health`, `POST /v1/register`, `POST /v1/login`, `GET /v1/me`, `POST /v1/game-token`, `POST /v1/logout`, `POST /v1/password`, `GET/POST /v1/friends`, `DELETE /v1/friends/{username}`, `POST /v1/me/profile`, `GET/POST/DELETE /v1/presence/{server_hash}`, `POST /v1/admin/licenses`.

## Важные замечания

- Worker использует D1, не SQLite и не Python.
- D1 migration применяет таблицы `users`, `licenses`, `sessions`, `friendships`, `presence`.
- Стартовые аккаунты Yarika и Artyra автоматически создаются с прежними PBKDF2-SHA256 verifiers.
- Пароли не записываются открытым текстом.
- `BORSH_ADMIN_KEY` нужен только для выпуска FunPay-кодов и должен храниться как Cloudflare Secret.
- После deploy укажи публичный Worker URL в поле «Сервер аккаунтов» лаунчера.
- Перед настоящими продажами проверь регистрацию тестовым кодом и вход с чистого компьютера.


## Сайт и загрузка лаунчера (v24.4)

Папка `site/` публикуется отдельным проектом Cloudflare Pages (Build output directory `site`, Build command пустой). Перед публикацией настрой `site/config.js`: адрес Worker и собственную ссылку продавца FunPay.

Для защищённой выдачи файла создай приватный R2 bucket `borshvisual-downloads`, загрузи в него `BorshVisual-Windows-Complete.zip` из успешного Windows release и добавь к Worker R2 binding `LAUNCHERS`. Не включай публичный доступ к бакету. API `GET /v1/download` проверяет лицензию пользователя в D1 перед выдачей файла.
