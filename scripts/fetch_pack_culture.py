#!/usr/bin/env python3
"""「中国文化」资源包采集:≥80 幅中国书法与绘画(CCLE/CC0)。

来源:Cleveland Museum of Art Open Access(CC0,含法书与中文原名)
     + Met Open Access(CC0,补书法)
输出:packs/chinese-culture/images/*.jpg + pack.json
用法:python3 scripts/fetch_pack_culture.py [--count 85]
"""
import json
import os
import sys
import time
import urllib.parse
import urllib.request

from PIL import Image

CLE = "https://openaccess-api.clevelandart.org/api/artworks"
MET_SEARCH = "https://collectionapi.metmuseum.org/public/collection/v1.1/search"
MET_OBJ = "https://collectionapi.metmuseum.org/public/collection/v1/objects"
OUT = "packs/chinese-culture"
LONGEST = 2400
Q = 85

CLE_PAINTING_THEMES = [
    ("landscape", 14), ("bamboo", 6), ("bird", 8), ("flower", 8),
    ("figure", 8), ("horse", 3), ("mountain", 8), ("river", 8),
]


def http_json(url, tries=4):
    last = None
    for i, delay in enumerate([0, 3, 8, 20]):
        if i:
            time.sleep(delay)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "suping-pack/0.1"})
            with urllib.request.urlopen(req, timeout=30) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception as e:
            last = e
    raise last


def http_bytes(url, tries=4):
    last = None
    for i, delay in enumerate([0, 5, 15, 30]):
        if i:
            time.sleep(delay)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "suping-pack/0.1"})
            with urllib.request.urlopen(req, timeout=120) as r:
                return r.read()
        except Exception as e:
            last = e
    raise last


def classify(w, h):
    if h > w * 1.15:
        return "V"
    if w > h * 1.15:
        return "H"
    return "S"


def process_image(raw, path):
    from io import BytesIO
    im = Image.open(BytesIO(raw)).convert("RGB")
    w, h = im.size
    if min(w, h) < 700:
        return None
    scale = LONGEST / max(w, h)
    if scale < 1:
        im = im.resize((int(w * scale), int(h * scale)), Image.LANCZOS)
    with open(path + ".part", "wb") as f:
        im.save(f, "JPEG", quality=Q, optimize=True, progressive=True)
    os.replace(path + ".part", path)
    return im.size


def load_existing(img_dir):
    """断点续传:读取已有 pack.json,已下载的 id 直接复用。"""
    manifest = os.path.join(OUT, "pack.json")
    if not os.path.isfile(manifest):
        return {}
    try:
        pack = json.load(open(manifest, encoding="utf-8"))
        return {e["id"]: e for e in pack.get("entries", [])
                if os.path.isfile(os.path.join(img_dir, e["file"]))}
    except Exception:
        return {}


def main():
    target = 85
    if "--count" in sys.argv:
        target = int(sys.argv[sys.argv.index("--count") + 1])
    img_dir = os.path.join(OUT, "images")
    os.makedirs(img_dir, exist_ok=True)
    existing = load_existing(img_dir)
    entries = list(existing.values())
    print(f"续传:已有 {len(entries)} 幅")
    have = set(existing.keys())

    # ── Cleveland:全部法书 + 各主题中国画 ──
    cle_seen = set()
    def cle_fetch(params, want):
        got = 0
        url = CLE + "?" + urllib.parse.urlencode(
            dict(cc0=1, has_image=1, limit=100, indent=0, **params))
        try:
            data = http_json(url)
        except Exception as e:
            print(f"CLE 检索失败 {params}: {e}")
            return 0
        for a in data.get("data", []):
            if got >= want or a["id"] in cle_seen:
                continue
            imgs = a.get("images") or {}
            tier = imgs.get("print") or imgs.get("web")
            if not tier or not tier.get("url"):
                continue
            cle_seen.add(a["id"])
            fid = f"cle-{a['id']}"
            if fid in have:
                continue
            path = os.path.join(img_dir, fid + ".jpg")
            try:
                raw = http_bytes(tier["url"])
                size = process_image(raw, path)
                if size is None:
                    os.remove(path + ".part") if os.path.exists(path + ".part") else None
                    cle_seen.discard(a["id"])
                    continue
            except Exception as e:
                print(f"下载失败 {fid}: {e}")
                cle_seen.discard(a["id"])
                continue
            artists = a.get("creators") or []
            author = artists[0].get("name", "") if artists else ""
            entries.append({
                "id": fid, "file": fid + ".jpg",
                "title": a.get("title_in_original_language") or a.get("title") or "",
                "title_en": a.get("title") or "",
                "author": author, "type": a.get("type") or "Painting",
                "orientation": classify(*size), "source": "Cleveland Museum of Art (CC0)",
            })
            got += 1
            print(f"OK {fid} [{entries[-1]['orientation']}] {entries[-1]['title'][:24]}")
        return got

    n_call = cle_fetch({"type": "Calligraphy", "q": "chinese", "culture": "China"}, 15)
    print(f"-- Cleveland 法书 {n_call}")
    n_paint = 0
    for theme, want in CLE_PAINTING_THEMES:
        if len(entries) >= target:
            break
        n_paint += cle_fetch(
            {"type": "Painting", "q": theme, "culture": "China"}, want)
        print(f"-- Cleveland 主题'{theme}' 累计画作 {n_paint} 总数 {len(entries)}")

    # ── Met:补书法(v1.1 检索 + 逐件过滤 Calligraphy/CC0)──
    met_ids = []
    try:
        res = http_json(MET_SEARCH + "?" + urllib.parse.urlencode(
            {"departmentId": 6, "hasImages": "true", "q": "chinese calligraphy"}))
        met_ids = res.get("objectIDs") or []
    except Exception as e:
        print(f"MET 检索失败: {e}")
    met_got = 0
    met_want = max(0, target - len(entries))
    for oid in met_ids[:140]:
        if met_got >= met_want:
            break
        try:
            o = http_json(f"{MET_OBJ}/{oid}")
        except Exception:
            continue
        if not (o.get("isPublicDomain") and o.get("primaryImage")
                and "Calligraphy" in (o.get("classification") or "")
                and (o.get("culture") or "").lower().startswith("china")):
            continue
        fid = f"met2-{oid}"
        if fid in have:
            continue
        path = os.path.join(img_dir, fid + ".jpg")
        try:
            raw = http_bytes(o["primaryImage"])
            size = process_image(raw, path)
            if size is None:
                continue
        except Exception as e:
            print(f"下载失败 {fid}: {e}")
            continue
        entries.append({
            "id": fid, "file": fid + ".jpg",
            "title": o.get("title") or "", "title_en": o.get("title") or "",
            "author": o.get("artistDisplayName") or "", "type": "Calligraphy",
            "orientation": classify(*size), "source": "The Met (CC0)",
        })
        met_got += 1
        print(f"OK {fid} [书法] {entries[-1]['title'][:28]}")

    pack = {
        "pack": "chinese-culture", "name": "中国文化",
        "version": 1, "description": "中国书法与绘画 85+ 幅(Cleveland/Met CC0)",
        "entries": entries,
    }
    with open(os.path.join(OUT, "pack.json"), "w", encoding="utf-8") as f:
        json.dump(pack, f, ensure_ascii=False, indent=1)
    from collections import Counter
    print(f"\n完成: {len(entries)} 幅 "
          f"{dict(Counter(e['type'] for e in entries))} "
          f"{dict(Counter(e['orientation'] for e in entries))} -> {OUT}")
    return 0 if len(entries) >= 80 else 1


if __name__ == "__main__":
    sys.exit(main())
