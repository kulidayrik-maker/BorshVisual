#!/usr/bin/env python3
"""Create or safely resume a BorshVisual FunPay license batch."""
from __future__ import annotations
import json, re, secrets, sys, urllib.error, urllib.request
from pathlib import Path

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
CODE_RE = re.compile(r"^BV-[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$")
DEFAULT_API = "https://borshvisual.kulidayrik.workers.dev"

def make_code() -> str:
    raw = "".join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{raw[:4]}-{raw[4:8]}-{raw[8:]}"

def safe(value: object) -> str:
    return str(value).encode("ascii", "backslashreplace").decode("ascii")

def main() -> int:
    root = Path(__file__).resolve().parent.parent
    output = root / "funpay-delivery-items.txt"
    pending = root / "funpay-delivery-items-PENDING.txt"
    print("BorshVisual - FunPay license key generator", flush=True)
    print("Keys are saved locally BEFORE sending them to the Worker.\n", flush=True)
    if output.exists():
        print(f"ERROR: Output already exists: {output}")
        print("Back it up or rename it before issuing another batch.")
        return 2

    if pending.exists():
        try:
            codes = [line.strip().upper() for line in pending.read_text(encoding="ascii").splitlines() if line.strip()]
        except OSError as error:
            print("ERROR: Cannot read pending keys:", safe(error))
            return 2
        if not codes or len(codes) > 500 or any(not CODE_RE.fullmatch(c) for c in codes) or len(set(codes)) != len(codes):
            print(f"ERROR: Pending file is invalid. Do not delete it: {pending}")
            return 2
        print(f"Found saved pending batch: {len(codes)} keys")
        print("The same codes will be retried; no new codes will be generated.")
        answer = input("Retry this saved batch? [Y/N]: ").strip().lower()
        if answer not in ("y", "yes"):
            print("Cancelled. Pending file was not changed.")
            return 0
    else:
        server_hint = DEFAULT_API
        try:
            count = int(input("How many keys to create (1-500): ").strip())
        except ValueError:
            print("ERROR: Enter a whole number.")
            return 2
        if not 1 <= count <= 500:
            print("ERROR: Count must be between 1 and 500.")
            return 2
        codes, seen = [], set()
        while len(codes) < count:
            code = make_code()
            if code not in seen:
                seen.add(code); codes.append(code)
        try:
            with pending.open("x", encoding="ascii", newline="\n") as file:
                file.write("\n".join(codes) + "\n")
                file.flush()
        except OSError as error:
            print("ERROR: Could not save pending keys:", safe(error))
            return 2
        print(f"Saved {len(codes)} keys locally: {pending}", flush=True)

    server = input(f"Worker API URL [{DEFAULT_API}]: ").strip().rstrip("/") or DEFAULT_API
    if not server.startswith("https://"):
        print("ERROR: HTTPS Worker URL is required.")
        print(f"Keys remain saved in: {pending}")
        return 2
    admin_key = input("BORSH_ADMIN_KEY (paste enabled; input is visible): ").strip()
    if not admin_key:
        print("ERROR: Admin Key is empty.")
        print(f"Keys remain saved in: {pending}")
        return 2

    request = urllib.request.Request(
        server + "/v1/admin/licenses",
        data=json.dumps({"codes": codes}).encode("utf-8"),
        headers={"Content-Type":"application/json", "X-Admin-Key":admin_key, "User-Agent":"BorshVisual-FunPay-Key-Generator/3.0"},
        method="POST",
    )
    print("Sending saved batch to Worker...", flush=True)
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            raw = response.read().decode("utf-8", "replace")
            result = json.loads(raw)
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", "replace")[:1500]
        print(f"ERROR: Worker returned HTTP {error.code}.")
        print("Worker response:", safe(body))
        print(f"Pending keys are preserved: {pending}")
        return 1
    except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as error:
        print("ERROR: Could not confirm Worker response:", safe(error))
        print(f"Pending keys are preserved: {pending}")
        return 1

    accepted = result.get("accepted", result.get("created")) if isinstance(result, dict) else None
    if not isinstance(result, dict) or result.get("ok") is not True or accepted != len(codes):
        print("ERROR: Worker did not confirm the entire batch.")
        print("Worker response:", safe(json.dumps(result, ensure_ascii=True)[:1500]))
        print(f"Pending keys are preserved: {pending}")
        return 1
    try:
        pending.replace(output)
    except OSError as error:
        print("Worker confirmed the batch, but the file could not be renamed:", safe(error))
        print(f"Use this file; do not generate another batch: {pending}")
        return 1
    print(f"SUCCESS: {len(codes)} keys are registered.")
    print(f"OUTPUT: {output}")
    print("The file contains ONLY keys, one per line. Keep it private.")
    return 0

if __name__ == "__main__":
    code = 1
    try:
        code = main()
    except KeyboardInterrupt:
        print("\nCancelled.")
        code = 130
    except Exception as error:
        print("UNEXPECTED ERROR:", safe(repr(error)))
        code = 1
    try:
        input("\nPress Enter to close this window...")
    except EOFError:
        pass
    sys.exit(code)
