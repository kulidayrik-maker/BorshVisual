# FunPay — поле «Автоматична видача» (BorshVisual v24.3)

FunPay трактует **каждую физическую строку как один отдельный товар/выдачу**. Внутренние переносы внутри одного товара записываются символами `\n` — это два символа, обратный слеш и буква `n`, а не реальный перенос строки.

## Важный порядок покупки

1. Покупатель оплачивает товар на FunPay.
2. FunPay автоматически выдаёт уникальный одноразовый ключ и адрес сайта BorshVisual.
3. Покупатель открывает сайт, вводит ключ активации, затем создаёт аккаунт с логином и паролем.
4. После успешной активации ключ привязывается к аккаунту.
5. В личном кабинете появляется кнопка скачивания лаунчера.
6. В лаунчере покупатель вводит только логин и пароль. Регистрации и поля ключа в лаунчере нет.

## Подготовка авто-выдачи

1. Разверни Cloudflare Worker Account API и проверь `/health` (`ok: true`).
2. Опубликуй сайт аккаунтов BorshVisual на HTTPS. Пока сайт не опубликован, настоящие продажи с автоматической регистрацией запускать рано.
3. На Windows запусти `issue_funpay_codes.bat`.
4. Введи HTTPS URL API, количество кодов (1–500), HTTPS URL сайта аккаунтов, ссылку на инструкцию и скрыто введи `BORSH_ADMIN_KEY` из Cloudflare Worker Secret.
5. Скрипт выпустит такую же партию одноразовых ключей через API и создаст `funpay-delivery-items.txt`.
6. Вставь всё содержимое файла в FunPay → «Автоматична видача».

## Пример одной строки (демо; код и ссылки не настоящие)

```text
Код активации BorshVisual: BV-ABCD-EFGH-JKLM\nСайт BorshVisual / личный кабинет: https://borshvisual.example.com\nИнструкция: https://example.com/guide\nОткрой сайт → активируй одноразовый ключ → создай аккаунт с логином и паролем → скачай лаунчер в личном кабинете → войди в лаунчер.\nКод одноразовый — не передавай его другим.
```

Не вставляй демонстрационный код из примера. Каждый настоящий ключ можно активировать только один раз. Не выдавай покупателям общий логин/пароль владельцев `Yarika` или `Artyra`.

## Безопасность и ограничение скачивания

- `BORSH_ADMIN_KEY` — секрет владельца; не помещай его в поле FunPay.
- `funpay-delivery-items.txt` содержит неиспользованные коды; не добавляй его в GitHub и не публикуй.
- Не указывай в авто-выдаче прямую публичную ссылку на GitHub Actions artifact, если хочешь ограничить доступ к файлу.
- Для реальной защиты файла скачивания лаунчер должен храниться в приватном Cloudflare R2 bucket, а Worker должен отдавать файл только после проверки активной лицензии аккаунта. Пока R2 download gate не развёрнут, сайт может скрывать кнопку, но прямая публичная ссылка на EXE остаётся пересылаемой.


## Website v24.4
- Payment method: FunPay only. The website itself does not collect card/SBP payments.
- Set the actual seller/product link in `site/config.js` → `FUNPAY_URL`.
- Set the actual Worker URL in `site/config.js` → `API_BASE_URL`.
- Public installation guide after Pages deployment: `https://YOUR-SITE.pages.dev/guide.html`.
- Use that guide URL as the guide URL when running `issue_funpay_codes.bat`.
- Buyers receive one-time activation keys through FunPay auto-delivery, then create an account on the website.
