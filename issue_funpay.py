#!/usr/bin/env python3
"""Create and register one-time BorshVisual FunPay license keys."""
from __future__ import annotations

import json
import secrets
import sys
import urllib.error
import urllib.request
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
DEFAULT_API = "https://borshvisual.kulidayrik.workers.dev"


def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"


def safe_text(value: object) -> str:
    return str(value).encode("ascii", "backslashreplace").decode("ascii")


def main() -> int:
    print("BorshVisual - FunPay license key generator", flush=True)
    print("The output file will contain ONLY keys, one per line.\n", flush=True)

    server = input(f"Worker API URL [{DEFAULT_API}]: ").strip().rstrip("/") or DEFAULT_API
    if not server.startswith("https://"):
        print("ERROR: HTTPS Worker URL is required.")
        return 2

    try:
        count = int(input("How many keys to create (1-500): ").strip())
    except ValueError:
        print("ERROR: Enter a whole number.")
        return 2
    if not 1 <= count <= 500:
        print("ERROR: Count must be between 1 and 500.")
        return 2

    admin_key = input("BORSH_ADMIN_KEY (paste enabled; input is visible): ").strip()
    if not admin_key:
        print("ERROR: Admin Key is empty.")
        return 2

    codes = list(dict.fromkeys(make_code() for _ in range(count)))
    while len(codes) < count:
        candidate = make_code()
        if candidate not in codes:
            codes.append(candidate)

    payload = json.dumps({"codes": codes}).encode("utf-8")
    request = urllib.request.Request(
        server + "/v1/admin/licenses",
        data=payload,
        headers={
            "Content-Type": "application/json",
            "X-Admin-Key": admin_key,
            "User-Agent": "BorshVisual-FunPay-Key-Generator/1.1",
        },
        method="POST",
    )

    print("\nSending request to Worker...", flush=True)
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            raw = response.read().decode("utf-8", "replace")
            result = json.loads(raw)
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", "replace")[:1200]
        print(f"ERROR: Worker returned HTTP {error.code}.")
        print("Worker response:", safe_text(body))
        return 1
    except urllib.error.URLError as error:
        print("ERROR: Could not connect to Worker:", safe_text(error.reason))
        return 1
    except TimeoutError:
        print("ERROR: Worker request timed out. Check Cloudflare and try again.")
        return 1
    except json.JSONDecodeError as error:
        print("ERROR: Worker did not return valid JSON:", safe_text(error))
        return 1
    except Exception as error:
        print("ERROR: Unexpected request error:", safe_text(repr(error)))
        return 1

    if not isinstance(result, dict) or result.get("ok") is not True or result.get("created") != count:
        print("ERROR: Worker did not confirm creation of the full batch.")
        print("Worker response:", safe_text(json.dumps(result, ensure_ascii=True)[:1200]))
        return 1

    output = Path(__file__).resolve().parent.parent / "funpay-delivery-items.txt"
    temp_output = output.with_suffix(output.suffix + ".tmp")
    try:
        temp_output.write_text("\n".join(codes) + "\n", encoding="ascii", newline="\n")
        temp_output.replace(output)
    except OSError as error:
        print("ERROR: Keys were registered, but the output file could not be saved:", safe_text(error))
        print("Do not generate another batch yet. Contact support with this error; do NOT send your Admin Key.")
        return 1

    print(f"\nSUCCESS: Worker registered {count} keys.")
    print("Output file:", output)
    print("Copy ONLY the contents of this file into FunPay auto-delivery.")
    print("Keep this file private and do not upload it to GitHub.")
    return 0


if __name__ == "__main__":
    exit_code = 1
    try:
        exit_code = main()
    except KeyboardInterrupt:
        print("\nCancelled by user.")
        exit_code = 130
    except Exception as error:
        print("\nUNEXPECTED ERROR:", safe_text(repr(error)))
        exit_code = 1
    finally:
        try:
            input("\nPress Enter to close this window...")
        except EOFError:
            pass
    sys.exit(exit_code)
