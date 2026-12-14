# Подключение BorshVisual к Cloudflare Workers

**Важно:** не выбирай корень репозитория как Worker. В корне находится Minecraft Fabric/Gradle проект и Python API (`auth_server/server.py`). Workers не запускают этот Python HTTP-сервер напрямую. Для Cloudflare добавлена отдельная папка `cloudflare-worker`.

## Что сделать сначала

1. В Cloudflare Dashboard открой **Workers & Pages → Storage & databases → D1 SQL Database → Create database**.
2. Создай базу с именем `borshvisual-accounts`.
3. Скопируй выданный **Database ID**.
4. В GitHub открой репозиторий `kulidayrik-maker/BorshVisual` и добавь папку `cloudflare-worker` из этого архива в корень репозитория.
5. Открой `cloudflare-worker/wrangler.toml` и замени `PASTE_D1_DATABASE_ID_HERE` на настоящий Database ID. Сохрани и отправь Commit.

## Поля на странице Set up your application

- **Worker name:** `borshvisual-accounts` (совпадает с `name` в wrangler.toml).
- **Production branch:** `main`.
- **Root directory:** `cloudflare-worker`.
- **Build command:** оставить пустым.
- **Deploy command:** `npx wrangler d1 migrations apply borshvisual-accounts --remote && npx wrangler deploy`.
- **Enable Preview builds:** выключено для первой настройки.
- **Protect with Cloudflare Access:** выключено. Игровому клиенту нужен публичный HTTPS API; доступ к аккаунтам контролируется Bearer-токенами внутри API.

Cloudflare Workers Builds поддерживает отдельный Root directory для монорепозитория; Build command опционален, а Deploy command по умолчанию использует Wrangler. Имя Worker должно совпадать с `name` в Wrangler config.

## После создания Worker

1. В настройках Worker открой **Settings → Variables and Secrets**.
2. Добавь Secret `BORSH_ADMIN_KEY` — придумай длинное случайное значение и сохрани его в надёжном месте. Никому не отправляй и не добавляй в GitHub.
3. Открой `https://borshvisual-accounts.<твой-субдомен>.workers.dev/health`. Должно вернуться `ok: true`.
4. В BorshLauncher введи этот адрес в поле «Сервер аккаунтов».
5. В `issue_funpay_codes.bat` укажи тот же адрес и `BORSH_ADMIN_KEY`, чтобы выпустить коды для авто-выдачи.

## Примечание по бесплатному тарифу

Cloudflare Workers Free ограничивает CPU-время одним HTTP-запросом до 10 ms. Этот Worker сохраняет формат PBKDF2-SHA256 с 600 000 итераций для совместимости с текущей базой аккаунтов. До реальных продаж проверь вход и регистрацию на развёрнутом Worker. Если Cloudflare вернёт Error 1102 / CPU limit, не продавай доступ через этот сервер, пока не будет выбрано решение с подходящим лимитом вычислений.

Не удаляй старый Render/Python API, пока Cloudflare endpoint не прошёл тест регистрации, входа, друзей и выдачи кодов.
