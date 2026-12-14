#!/usr/bin/env python3
"""Issue real one-time BorshVisual activation codes for FunPay.
The output file contains ONLY codes, one code per physical line.
"""
from __future__ import annotations
import getpass, json, secrets, urllib.request, urllib.error
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
DEFAULT_API = "https://borshvisual.kulidayrik.workers.dev"

def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"

def main() -> int:
    print("BorshVisual — генератор ключей для FunPay")
    print("Файл выдачи будет содержать ТОЛЬКО ключи, по одному на строку.\n")
    server = input(f"URL Worker API [{DEFAULT_API}]: ").strip().rstrip("/") or DEFAULT_API
    if not server.startswith("https://"):
        print("Ошибка: нужен HTTPS URL Worker.")
        return 2
    try:
        count = int(input("Сколько ключей создать (1–500): ").strip())
    except ValueError:
        print("Ошибка: укажи число.")
        return 2
    if not 1 <= count <= 500:
        print("Ошибка: диапазон — 1–500.")
        return 2

    admin_key = getpass.getpass("BORSH_ADMIN_KEY (ввод скрыт, не отправляй его никому): ").strip()
    if not admin_key:
        print("Ошибка: пустой Admin Key.")
        return 2

    codes = [make_code() for _ in range(count)]
    output = Path.cwd() / "funpay-delivery-items.txt"
    temporary = output.with_suffix(output.suffix + ".tmp")
    # Stage keys locally; only keep the file if the Worker confirms every code.
    temporary.write_text("\n".join(codes) + "\n", encoding="utf-8")
    payload = json.dumps({"codes": codes}).encode("utf-8")
    request = urllib.request.Request(
        server + "/v1/admin/licenses", data=payload,
        headers={"Content-Type": "application/json", "X-Admin-Key": admin_key},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            result = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        temporary.unlink(missing_ok=True)
        print(f"Worker отклонил выпуск: HTTP {error.code} {error.read().decode('utf-8', 'replace')[:240]}")
        return 1
    except (urllib.error.URLError, TimeoutError, OSError, ValueError) as error:
        temporary.unlink(missing_ok=True)
        print("Не удалось подтвердить выпуск ключей на Worker:", error)
        print("Не вставляй ключи в FunPay, пока сервер не подтвердит их создание.")
        return 1

    if not result.get("ok") or result.get("created") != count:
        temporary.unlink(missing_ok=True)
        print("Worker не подтвердил выпуск всей партии. Файл не создан.")
        return 1

    temporary.replace(output)
    print(f"Готово: Worker зарегистрировал {count} одноразовых ключей.")
    print("Файл:", output)
    print("Открой его и вставь всё содержимое в FunPay → Автоматическая выдача.")
    print("Каждая строка — отдельный ключ. Не загружай этот файл в GitHub.")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
