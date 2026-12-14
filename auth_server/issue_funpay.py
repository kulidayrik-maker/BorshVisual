#!/usr/bin/env python3
"""Issue real one-time BorshVisual activation codes for FunPay.
The output file contains ONLY codes, one code per physical line.
"""
from __future__ import annotations
import getpass
import json
import secrets
import urllib.request
import urllib.error
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
DEFAULT_API = "https://borshvisual.kulidayrik.workers.dev"


def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"


def ascii_error(value: object) -> str:
    return str(value).encode("ascii", "backslashreplace").decode("ascii")


def main() -> int:
    print("BorshVisual - FunPay license key generator")
    print("The output file will contain ONLY keys, one per line.\n")
    server = input(f"Worker API URL [{DEFAULT_API}]: ").strip().rstrip("/") or DEFAULT_API
    if not server.startswith("https://"):
        print("ERROR: HTTPS Worker URL is required.")
        return 2
    try:
        count = int(input("How many keys to create (1-500): ").strip())
    except ValueError:
        print("ERROR: Enter a number.")
        return 2
    if not 1 <= count <= 500:
        print("ERROR: Count must be between 1 and 500.")
        return 2

    admin_key = getpass.getpass("BORSH_ADMIN_KEY (input is hidden): ").strip()
    if not admin_key:
        print("ERROR: Admin Key is empty.")
        return 2

    codes = [make_code() for _ in range(count)]
    output = Path.cwd() / "funpay-delivery-items.txt"
    temporary = output.with_suffix(output.suffix + ".tmp")
    temporary.write_text("\n".join(codes) + "\n", encoding="ascii")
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
        print(f"Worker rejected key issuance: HTTP {error.code} {ascii_error(details)}")
        return 1
    except (urllib.error.URLError, TimeoutError, OSError, ValueError) as error:
        temporary.unlink(missing_ok=True)
        print("Could not confirm key issuance on Worker:", ascii_error(error))
        print("Do NOT add any keys to FunPay until the server confirms creation.")
        return 1

    if not result.get("ok") or result.get("created") != count:
        temporary.unlink(missing_ok=True)
        print("Worker did not confirm the whole batch. No output file was created.")
        return 1

    temporary.replace(output)
    print(f"SUCCESS: Worker registered {count} one-time keys.")
    print("Output file:", output)
    print("Copy ONLY its contents into FunPay auto-delivery.")
    print("Each line is one separate key. Do not upload this file to GitHub.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
