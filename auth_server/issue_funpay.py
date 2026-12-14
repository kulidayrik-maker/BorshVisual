#!/usr/bin/env python3
"""Issue one-time Borsh activation codes and prepare FunPay auto-delivery rows."""
from __future__ import annotations
import getpass, json, secrets, urllib.request, urllib.error
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"

def main() -> int:
    print("BorshVisual — подготовка авто-выдачи FunPay")
    server = input("URL сервера Borsh API (https://...): ").strip().rstrip("/")
    if not server.startswith("https://"):
        print("Ошибка: нужен HTTPS URL развернутого Borsh API.")
        return 2
    try:
        count = int(input("Сколько уникальных кодов создать (1–500): ").strip())
    except ValueError:
        print("Ошибка: укажи число.")
        return 2
    if not 1 <= count <= 500:
        print("Ошибка: диапазон — 1–500.")
        return 2

    account_site_url = input("Ссылка на сайт BorshVisual / личный кабинет (обязательно): ").strip().rstrip("/")
    guide_url = input("Ссылка на инструкцию (обязательно): ").strip()
    if not account_site_url.startswith("https://") or not guide_url.startswith("https://"):
        print("Ошибка: укажи настоящие HTTPS-ссылки на сайт аккаунтов и инструкцию.")
        return 2
    admin_key = getpass.getpass("BORSH_ADMIN_KEY из панели хостинга (ввод скрыт): ").strip()
    if not admin_key:
        print("Ошибка: пустой Admin Key.")
        return 2

    codes = [make_code() for _ in range(count)]
    # FunPay syntax: one physical line per product; literal backslash-n separates lines inside a product.
    rows = [
        f"Код активации BorshVisual: {code}\\n"
        f"Сайт BorshVisual / личный кабинет: {account_site_url}\\n"
        f"Инструкция: {guide_url}\\n"
        "Открой сайт → активируй одноразовый ключ → создай аккаунт с логином и паролем → скачай лаунчер в личном кабинете → войди в лаунчер.\\n"
        "Код одноразовый — не передавай его другим."
        for code in codes
    ]
    output = Path.cwd() / "funpay-delivery-items.txt"
    temporary = output.with_suffix(output.suffix + ".tmp")
    # Stage the exact delivery file before activating codes on the API. If the API rejects
    # the batch, remove the staged file so invalid codes cannot be pasted into FunPay.
    temporary.write_text("\n".join(rows) + "\n", encoding="utf-8")

    payload = json.dumps({"codes": codes}).encode("utf-8")
    request = urllib.request.Request(server + "/v1/admin/licenses", data=payload,
        headers={"Content-Type": "application/json", "X-Admin-Key": admin_key}, method="POST")
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            result = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        temporary.unlink(missing_ok=True)
        print(f"Сервер отклонил выпуск кодов: HTTP {error.code} {error.read().decode('utf-8', 'replace')[:240]}")
        return 1
    except (urllib.error.URLError, TimeoutError, OSError, ValueError) as error:
        temporary.unlink(missing_ok=True)
        print("Не удалось подтвердить выпуск кодов на сервере:", error)
        print("Проверь базу API перед повторным выпуском, чтобы не потерять уже созданные коды.")
        return 1
    if not result.get("ok") or result.get("created") != count:
        temporary.unlink(missing_ok=True)
        print("Сервер не подтвердил выпуск всей партии. Файл не активирован.")
        return 1

    temporary.replace(output)
    print(f"Готово: выпущено {count} одноразовых кодов.")
    print("Строки для FunPay сохранены в:", output)
    print("Открой файл и вставь всё содержимое в поле «Автоматична видача».")
    print("Не добавляй этот файл в GitHub и не публикуй BORSH_ADMIN_KEY.")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
