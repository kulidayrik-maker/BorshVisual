# Сайт BorshVisual — публикация через Cloudflare Pages

## Что есть на сайте
- Главная страница в фирменной красно-белой теме.
- Единственный вариант покупки: переход на FunPay.
- Регистрация только по одноразовому коду FunPay.
- Вход по логину и паролю.
- Личный кабинет, код друга и проверка лицензии.
- Повторная активация кода в существующем аккаунте.
- Защищённая загрузка лаунчера через Worker и приватный R2 bucket.

## 1. Настроить адреса сайта
Открой `site/config.js` и замени:
- `API_BASE_URL` — на фактический адрес опубликованного Worker `https://...workers.dev`.
- `FUNPAY_URL` — на ссылку твоей страницы продавца или карточки товара на FunPay.
Пока `FUNPAY_URL` пустой, кнопка покупки показывает предупреждение и не ведёт на чужую страницу.

## 2. Опубликовать сайт
В Cloudflare Dashboard → Workers & Pages → Create → Pages → Connect to Git:
- Repository: `kulidayrik-maker/BorshVisual`
- Production branch: `main`
- Framework preset: None
- Build command: оставить пустым
- Build output directory: `site`
После Deploy получишь адрес `https://....pages.dev`.

## 3. Подключить защищённую загрузку (R2)
1. Cloudflare → R2 Object Storage → Create bucket → имя `borshvisual-downloads`.
2. Оставь bucket PRIVATE. Не включай публичный `r2.dev` и не создавай публичный домен.
3. Загрузить в bucket файл с точным именем `BorshVisual-Windows-Complete.zip`.
   Это должен быть реальный release-архив лаунчера из успешного GitHub Actions, а не исходный код.
4. Открой `cloudflare-worker/wrangler.toml` и раскомментируй блок `[[r2_buckets]]` внизу файла (binding `LAUNCHERS`, bucket_name `borshvisual-downloads`).
5. Commit + Push: Workers Builds повторно развернёт Worker с R2 binding.
6. После этого Worker сможет отдавать файл только при действующей лицензии.

## 4. Обновить Worker
В проекте изменён `cloudflare-worker/src/index.js`. После коммита GitHub Workers Builds должен опубликовать Worker из Root directory `cloudflare-worker` с Deploy command из настроек проекта. Существующую D1-базу и `BORSH_ADMIN_KEY` не удаляй.

Новые API-маршруты:
- `GET /v1/me` — возвращает состояние лицензии.
- `POST /v1/activate` — привязывает неиспользованный ключ к существующему аккаунту.
- `GET /v1/download` — выдаёт файл из приватного R2 только аккаунту с лицензией.

`POST /v1/register` по-прежнему создаёт аккаунт сразу с одноразовым кодом. Пароль обрабатывается Worker и хранится в D1 только в виде PBKDF2-хэша.

## 5. FunPay
На Windows запусти `issue_funpay_codes.bat`: скрипт выпускает коды через Worker и создаёт `funpay-delivery-items.txt`. В файле только коды — один код на физическую строку. Загружай его в поле «Товары» / «Автоматична видача» FunPay. Ссылку на сайт и инструкцию указывай в описании лота, не в поле товаров. Не добавляй файл с неиспользованными кодами в GitHub.

## Важно
- Оплата на сайте не принимается. Единственный способ покупки — FunPay.
- Сайт не подтверждает оплату самостоятельно: факт покупки подтверждает FunPay, покупатель получает одноразовый код в автоматической выдаче.
- Скачивание пока будет показывать понятную ошибку, пока не создан R2 bucket, не добавлен binding и не загружен release-файл.
- Для публикации нужны реальные `API_BASE_URL` и `FUNPAY_URL`; не используй примерные ссылки.
