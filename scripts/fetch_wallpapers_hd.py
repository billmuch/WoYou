#!/usr/bin/env python3
"""按 wallpapers_draft.json 抓取 20 幅 Met 原图(不压缩)到 wallpapers_hd/。

用法: python3 scripts/fetch_wallpapers_hd.py
"""
import json
import os
import sys
import time
import urllib.request

API = "https://collectionapi.metmuseum.org/public/collection/v1"
DRAFT = "scripts/wallpapers_draft.json"
OUT_DIR = "app/src/main/assets/wallpapers_hd"


def http_json(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return json.loads(r.read().decode("utf-8"))


def http_bytes(url, tries=4):
    last = None
    for i, delay in enumerate([0, 5, 15, 30]):
        if i:
            time.sleep(delay)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "suping-assets/0.1"})
            with urllib.request.urlopen(req, timeout=90) as r:
                return r.read()
        except Exception as e:
            last = e
    raise last


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    draft = json.load(open(DRAFT, encoding="utf-8"))
    total = 0
    for e in draft:
        oid = e["id"].replace("met-", "")
        path = os.path.join(OUT_DIR, f"met-{oid}.jpg")
        if os.path.exists(path) and os.path.getsize(path) > 500_000:
            total += os.path.getsize(path)
            print(f"跳过(已存在) met-{oid}")
            continue
        obj = http_json(f"{API}/objects/{oid}")
        url = obj.get("primaryImage")
        if not url or not obj.get("isPublicDomain"):
            print(f"跳过(无图/非公有领域) met-{oid}")
            continue
        data = http_bytes(url)
        with open(path + ".part", "wb") as f:
            f.write(data)
        os.replace(path + ".part", path)
        total += len(data)
        print(f"OK met-{oid} {len(data)/1024/1024:.1f}MB {e['title'][:30]}")
    files = [f for f in os.listdir(OUT_DIR) if f.endswith(".jpg")]
    print(f"\n完成: {len(files)} 幅,共 {total/1024/1024:.0f}MB -> {OUT_DIR}")
    return 0 if len(files) == len(draft) else 1


if __name__ == "__main__":
    sys.exit(main())
