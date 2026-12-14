#!/usr/bin/env python3
"""Issue one-time BorshVisual activation codes for FunPay built-in auto-delivery."""
from __future__ import annotations

import getpass
import json
import secrets
import urllib.request
import urllib.error
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"


def main() -> int:
    print("BorshVisual — выпуск кодов для авто-выдачи FunPay")
    server = input("URL Borsh API Worker (https://...workers.dev): ").strip().rstrip("/")
    if not server.startswith("https://"):
        print("Ошибка: нужен HTTPS URL развернутого Borsh API Worker.")
        return 2

    try:
        count = int(input("Сколько уникальных кодов создать (1–500): ").strip())
    except ValueError:
        print("Ошибка: укажи число.")
        return 2
    if not 1 <= count <= 500:
        print("Ошибка: диапазон — 1–500.")
        return 2

    admin_key = getpass.getpass("BORSH_ADMIN_KEY из Cloudflare Worker Secret (ввод скрыт): ").strip()
    if not admin_key:
        print("Ошибка: пустой Admin Key.")
        return 2

    codes = [make_code() for _ in range(count)]
    output = Path.cwd() / "funpay-delivery-items.txt"
    temporary = output.with_suffix(output.suffix + ".tmp")

    # FunPay's goods field must contain the goods only: one activation code per line.
    temporary.write_text("\n".join(codes) + "\n", encoding="utf-8")

    payload = json.dumps({"codes": codes}).encode("utf-8")
    request = urllib.request.Request(
        server + "/v1/admin/licenses",
        data=payload,
        headers={"Content-Type": "application/json", "X-Admin-Key": admin_key},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            result = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        temporary.unlink(missing_ok=True)
        details = error.read().decode("utf-8", "replace")[:240]
        print(f"Сервер отклонил выпуск кодов: HTTP {error.code} {details}")
        return 1
    except (urllib.error.URLError, TimeoutError, OSError, ValueError) as error:
        temporary.unlink(missing_ok=True)
        print("Не удалось подтвердить выпуск кодов на сервере:", error)
        print("Перед повторной попыткой проверь базу API, чтобы не создать дубликаты.")
        return 1

    if not result.get("ok") or result.get("created") != count:
        temporary.unlink(missing_ok=True)
        print("Сервер не подтвердил выпуск всей партии. Файл не активирован.")
        return 1

    temporary.replace(output)
    print(f"Готово: сервер подтвердил выпуск {count} одноразовых кодов.")
    print("Файл для поля «Товары» FunPay:", output)
    print("В файле: только коды, по одному на физическую строку.")
    print("Ссылку на сайт и инструкцию укажи в описании лота, не в поле «Товары».")
    print("Не добавляй funpay-delivery-items.txt в GitHub и никому не отправляй BORSH_ADMIN_KEY.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
