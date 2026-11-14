#!/usr/bin/env python3
"""从大都会博物馆 Open Access(CC0)抓取中国书画壁纸。

输出: app/src/main/assets/wallpapers/met-*.jpg + scripts/wallpapers_draft.json
用法: python3 scripts/fetch_wallpapers.py
"""
import json
import os
import sys
import time
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor

from PIL import Image

API = "https://collectionapi.metmuseum.org/public/collection/v1"
OUT_DIR = "app/src/main/assets/wallpapers"
DRAFT = "scripts/wallpapers_draft.json"
QUERIES = [
    "chinese landscape painting",
    "chinese calligraphy",
    "chinese bird and flower painting",
    "chinese bamboo painting",
    "chinese figure painting",
]
TARGET = {"V": 8, "S": 6, "H": 6}
LONGEST = 2000
JPEG_Q = 82


def http_json(url):
    last = None
    for delay in (0, 5, 15, 30):  # Imperva 偶发限流(403),退避重试
        if delay:
            time.sleep(delay)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "suping-assets/0.1"})
            with urllib.request.urlopen(req, timeout=30) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception as e:
            last = e
    raise last


def search_ids(q, **extra):
    params = {"departmentId": 6, "hasImages": "true", "isHighlight": "true", "q": q}
    params.update(extra)
    params = {k: v for k, v in params.items() if v is not None}
    try:
        # v1/search 已于 2026-10-01 下线(410),官方替代为 v1.1/search
        return http_json(f"{API}.1/search?{urllib.parse.urlencode(params)}").get("objectIDs") or []
    except Exception as e:
        print(f"search 失败 {q}: {e}")
        return []


def fetch_object(oid):
    try:
        return oid, http_json(f"{API}/objects/{oid}")
    except Exception:
        return oid, None


def usable(obj):
    # culture=="China":全文本搜索会混入日韩印作品(11/20),按编目文化字段精确过滤
    return (
        obj.get("isPublicDomain") is True
        and obj.get("primaryImage")
        and obj.get("classification") in ("Paintings", "Calligraphy")
        and obj.get("culture") == "China"
    )


def download(url, path):
    req = urllib.request.Request(url, headers={"User-Agent": "suping-assets/0.1"})
    with urllib.request.urlopen(req, timeout=60) as r, open(path, "wb") as f:
        f.write(r.read())


def classify(w, h):
    if h > w * 1.15:
        return "V"
    if w > h * 1.15:
        return "H"
    return "S"


def orient_rank(obj):
    # 依装裱形制预估扫描方向:立轴多为竖幅、册页多为方形,手卷/扇面为横幅。
    name = (obj.get("objectName") or "").lower()
    if "fan" in name:
        return 3
    if "hanging scroll" in name:
        return 0
    if "album" in name:
        return 1
    return 2


def phase_key(obj_state):
    # 按配额比例给候选分阶段:先取约 12 幅立轴(≈V 8),再册页(≈S 6),
    # 其余立轴与手卷殿后(≈H 6),扇面最末。配合两轮取用,使 V/S/H 依配额填满。
    obj, seq = obj_state
    r = orient_rank(obj)
    if r == 0:
        return (0, 0) if seq < 12 else (2, 0)
    return (r, 0)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    ids = []
    for q in QUERIES:
        ids += search_ids(q)
    # 补充:按 culture 字段精确匹配 China。isHighlight 下中国书画仅 13 件,
    # 无法凑满 20,故此路不带 isHighlight(作品仍全部为公有领域馆藏书画)。
    ids += search_ids("china", artistOrCulture="true", isHighlight=None)
    ids += search_ids("china", artistOrCulture="true", isHighlight=None, offset=100)
    ids = list(dict.fromkeys(ids))[:300]
    print(f"候选对象 {len(ids)} 个")

    cands = []
    with ThreadPoolExecutor(max_workers=4) as ex:
        for oid, obj in ex.map(fetch_object, ids):
            if obj and usable(obj):
                cands.append(obj)
    scroll_seq = {}
    for obj in cands:
        if orient_rank(obj) == 0:
            scroll_seq[obj["objectID"]] = len(scroll_seq)
    cands.sort(key=lambda o: phase_key((o, scroll_seq.get(o["objectID"], 0))))
    print(f"公有领域书画 {len(cands)} 幅")

    picked = []
    counts = {"V": 0, "S": 0, "H": 0}
    done = set()

    def want(strict, orientation):
        # 第一轮严格按配额取舍;第二轮放开方向限制,补足至 20 幅
        if strict:
            return counts[orientation] < TARGET[orientation]
        return sum(counts.values()) < sum(TARGET.values())

    for strict in (True, False):
        for obj in cands:
            if sum(counts.values()) >= sum(TARGET.values()):
                break
            oid = int(obj["objectID"])
            if oid in done:
                continue
            path = os.path.join(OUT_DIR, f"met-{oid}.jpg")
            part = path + ".part"
            try:
                # 先写 .part,PIL 重编码成功后才原子替换,避免异常留下截断文件
                download(obj["primaryImage"], part)
                im = Image.open(part).convert("RGB")
                w, h = im.size
                if min(w, h) < 900:
                    os.remove(part)
                    continue
                scale = LONGEST / max(w, h)
                if scale < 1:
                    im = im.resize((int(w * scale), int(h * scale)), Image.LANCZOS)
                im.save(part, "JPEG", quality=JPEG_Q, optimize=True, progressive=True)
                w, h = im.size
            except Exception as e:
                print(f"处理失败 met-{oid}: {e}")
                for stale in (path, part):
                    if os.path.exists(stale):
                        os.remove(stale)
                continue
            orientation = classify(w, h)
            if not want(strict, orientation):
                os.remove(part)
                continue
            os.replace(part, path)
            done.add(oid)
            counts[orientation] += 1
            picked.append(
                {
                    "id": f"met-{oid}",
                    "file": f"met-{oid}.jpg",
                    "title": obj.get("title") or "",
                    "author": obj.get("artistDisplayName") or "",
                    "date": obj.get("objectDate") or "",
                    "orientation": orientation,
                    "pixels": f"{w}x{h}",
                }
            )
            print(f"OK met-{oid} [{orientation}] {picked[-1]['title'][:40]}")

    # 重跑对账:清除上一轮遗留、本轮未选中的 met-*.jpg
    keep = {e["file"] for e in picked}
    for name in sorted(os.listdir(OUT_DIR)):
        if name.startswith("met-") and name.endswith(".jpg") and name not in keep:
            os.remove(os.path.join(OUT_DIR, name))
            print(f"清除陈旧文件 {name}")

    with open(DRAFT, "w", encoding="utf-8") as f:
        json.dump(picked, f, ensure_ascii=False, indent=2)
    print(f"\n完成: {json.dumps(counts)} -> {DRAFT}")
    return 0 if sum(counts.values()) >= sum(TARGET.values()) else 1


if __name__ == "__main__":
    sys.exit(main())
