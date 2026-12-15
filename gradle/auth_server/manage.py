#!/usr/bin/env python3
"""Issue one-time Borsh licenses and add them to a deployed account API."""
import argparse, json, os, secrets, urllib.request, urllib.error

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
def code():
    s = ''.join(secrets.choice(ALPHABET) for _ in range(12))
    return f"BV-{s[:4]}-{s[4:8]}-{s[8:]}"

def main():
    p = argparse.ArgumentParser()
    p.add_argument("issue", choices=["issue"])
    p.add_argument("--count", type=int, default=1)
    p.add_argument("--server", default=os.environ.get("BORSH_API_URL", ""))
    p.add_argument("--admin-key", default=os.environ.get("BORSH_ADMIN_KEY", ""))
    a = p.parse_args()
    if not 1 <= a.count <= 500: raise SystemExit("count must be 1..500")
    codes = [code() for _ in range(a.count)]
    if not a.server or not a.admin_key:
        raise SystemExit("Set BORSH_API_URL and BORSH_ADMIN_KEY; codes were not saved or sent.")
    data = json.dumps({"codes": codes}).encode()
    req = urllib.request.Request(a.server.rstrip("/") + "/v1/admin/licenses", data=data,
        headers={"Content-Type":"application/json", "X-Admin-Key":a.admin_key}, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=20) as res:
            result = json.loads(res.read().decode())
    except urllib.error.HTTPError as e:
        raise SystemExit("API rejected the batch: HTTP %s %s" % (e.code, e.read().decode()[:300]))
    if not result.get("ok"): raise SystemExit("API did not confirm license creation")
    print("\n".join(codes))

if __name__ == "__main__": main()
