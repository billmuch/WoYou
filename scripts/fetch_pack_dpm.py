#!/usr/bin/env python3
"""「明清写意」资源包采集:故宫博物院数字文物库(digicol.dpm.org.cn)。

画家:八大山人(朱耷)、徐渭(青藤)、石涛(原济)、陈淳(白阳)——明清写意花鸟/山水一路。
检索走无头浏览器(接口对非浏览器指纹返回空),瓦片走腾讯云 COS 公开桶(urllib 直连)。
高清原理:数字文物库为 OpenSeadragon 瓦片金字塔,/relic/<id>/image-bundle/<z>/<x>_<y>.png,
  步长 512、边缘残块,拼完即为全分辨率扫描图。

⚠️ 版权:故宫声明内容仅供个人研究/欣赏,禁止系统性批量采集与商业用途。
本脚本限量(QUOTA)、限速(SLEEP)、仅用于用户个人设备壁纸,包元数据注明来源与用途。

输出:packs/ming-qing-xieyi/images/*.jpg + pack.json
用法:python3 scripts/fetch_pack_dpm.py
"""
import io
import json
import os
import re
import sys
import time
import urllib.request

from PIL import Image

CHROME = "/home/neal/.cache/ms-playwright/chromium-1234/chrome-linux64/chrome"
SEARCH_URL = "https://digicol.dpm.org.cn/"
OUT = "packs/ming-qing-xieyi"
COS = "https://shuziwenwu-1259446244.cos.ap-beijing.myqcloud.com/relic"
STRIDE = 512
SLEEP = 0.15          # 瓦片请求间隔(礼貌限速)
MAX_TILES = 140       # 单件瓦片上限,超出降一层再拼;仍超则弃
LONGEST = 3200        # 成品最长边
MIN_SHORT = 900       # 成品最短边门槛
Q = 88

# (检索词, 目录署名, 配额)——「轴」为立轴单幅,天然竖幅,优先取
ARTISTS = [
    ("朱耷", "八大山人(朱耷)", 12),
    ("徐渭", "徐渭(青藤)", 10),
    ("石涛", "石涛(原济)", 8),
    ("陈淳", "陈淳(白阳)", 6),
]


def http_img(url, tries=3):
    last = None
    for i in range(tries):
        if i:
            time.sleep(2 + i * 3)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
            with urllib.request.urlopen(req, timeout=20) as r:
                return Image.open(io.BytesIO(r.read())).convert("RGB")
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None  # 404 不是错误:金字塔边界探测的常规信号
            last = e
        except Exception as e:
            last = e
    raise last


def search_rows():
    """无头浏览器站内 fetch 逐画家分页拉检索结果(绕不开:接口拒绝非浏览器指纹)。"""
    from playwright.sync_api import sync_playwright
    rows = []
    with sync_playwright() as p:
        b = p.chromium.launch(headless=True, executable_path=CHROME,
                              args=["--no-sandbox", "--disable-gpu"])
        pg = b.new_page()
        pg.goto(SEARCH_URL, timeout=45000, wait_until="load")
        pg.wait_for_timeout(2500)
        for kw, _, quota in ARTISTS:
            got = pg.evaluate(
                """async ([kw, cap]) => {
                  const out = [];
                  for (let page = 1; page <= 8; page++) {
                    const r = await fetch('/cultural/queryList', {
                      method: 'POST',
                      headers: {'Content-Type': 'application/json;charset=UTF-8',
                                'X-Requested-With': 'XMLHttpRequest'},
                      body: JSON.stringify({page, keyWord: kw})});
                    const d = await r.json();
                    if (!d.rows) break;
                    for (const x of d.rows)
                      out.push({uuid: x.uuid, name: x.name.replace(/<[^>]+>/g, ''),
                                cat: x.categoryName, dyn: x.dynastyName,
                                img: x.centerImage, w: x.centerImgWidth, h: x.centerImgHeight});
                    if (page >= d.pagecount || out.length >= cap * 4) break;
                  }
                  return out;
                }""", [kw, quota])
            for r in got:
                r["kw"] = kw
            rows.extend(got)
            print(f"检索「{kw}」: {len(got)} 行")
            pg.wait_for_timeout(1200)
        b.close()
    return rows


def stitch(relic_id):
    """探测金字塔→选层→拼全图。返回 PIL Image 或 None。"""
    base = f"{COS}/{relic_id}/image-bundle"

    def tile(z, x, y):
        time.sleep(SLEEP)
        return http_img(f"{base}/{z}/{x}_{y}.png")

    zmax = None
    for z in range(20, 0, -1):
        if tile(z, 0, 0) is not None:
            zmax = z
            break
    if zmax is None:
        return None

    for z in (zmax, zmax - 1):
        ncols = 1
        while tile(z, ncols, 0) is not None:
            ncols += 1
        nrows = 1
        while tile(z, 0, nrows) is not None:
            nrows += 1
        if (ncols - 1 + nrows - 1) * 2 + ncols * nrows > MAX_TILES and z > 1:
            continue  # 太多瓦片:降一层(分辨率减半)
        # 取回全部瓦片(边界探测已缓存不了,重取首行首列代价可忽略)
        tiles = {}
        for x in range(ncols):
            for y in range(nrows):
                t = tile(z, x, y)
                if t is not None:
                    tiles[(x, y)] = t
        if not tiles:
            return None
        w_last = max(t.size[0] for (x, _), t in tiles.items() if x == ncols - 1)
        h_last = max(t.size[1] for (_, y), t in tiles.items() if y == nrows - 1)
        W, H = (ncols - 1) * STRIDE + w_last, (nrows - 1) * STRIDE + h_last
        canvas = Image.new("RGB", (W, H), (255, 255, 255))
        for (x, y), t in tiles.items():
            canvas.paste(t, (x * STRIDE, y * STRIDE))
        return canvas
    return None


def classify(w, h):
    if h > w * 1.15:
        return "V"
    if w > h * 1.15:
        return "H"
    return "S"


def main():
    img_dir = os.path.join(OUT, "images")
    os.makedirs(img_dir, exist_ok=True)
    manifest = os.path.join(OUT, "pack.json")
    existing = {}
    if os.path.isfile(manifest):
        try:
            pack = json.load(open(manifest, encoding="utf-8"))
            existing = {e["id"]: e for e in pack.get("entries", [])
                        if os.path.isfile(os.path.join(img_dir, e["file"]))}
        except Exception:
            existing = {}
    entries = list(existing.values())
    have = set(existing.keys())
    print(f"续传:已有 {len(entries)} 幅")

    rows = search_rows()
    json.dump(rows, open("/tmp/dpm_rows.json", "w", encoding="utf-8"), ensure_ascii=False)

    # 逐画家筛选:绘画类,「轴」(立轴单幅、竖幅)优先
    quota_left = {kw: q for kw, _, q in ARTISTS}
    author_map = {kw: a for kw, a, _ in ARTISTS}
    picked = []
    seen_relic = set()
    for prefer_axis in (True, False):
        for r in rows:
            kw = r["kw"]
            if quota_left.get(kw, 0) <= 0 or r.get("cat") != "绘画":
                continue
            if prefer_axis != ("轴" in r["name"]):
                continue
            m = re.search(r"/relic/(\d+)/", r.get("img") or "")
            if not m:
                continue
            relic = m.group(1)
            if relic in seen_relic or f"dpm-{relic}" in have:
                continue
            seen_relic.add(relic)
            picked.append((relic, r))
            quota_left[kw] -= 1
        if all(v <= 0 for v in quota_left.values()):
            break

    print(f"入选 {len(picked)} 件,开始取图")
    for i, (relic, r) in enumerate(picked):
        fid = f"dpm-{relic}"
        if fid in have:
            continue
        try:
            im = stitch(relic)
        except Exception as e:
            print(f"ERR {fid}: {e}")
            continue
        if im is None:
            print(f"SKIP {fid}: 无瓦片")
            continue
        w, h = im.size
        if min(w, h) < MIN_SHORT:
            print(f"SKIP {fid}: {w}x{h} 太小")
            continue
        # 宽高比与检索行显示尺寸交叉校验(防拼错)
        if r.get("w") and r.get("h"):
            expect = r["w"] / r["h"]
            got = w / h
            if abs(got - expect) / expect > 0.08:
                print(f"SKIP {fid}: 宽高比不符 got={got:.3f} expect={expect:.3f}")
                continue
        if max(w, h) > LONGEST:
            s = LONGEST / max(w, h)
            im = im.resize((round(w * s), round(h * s)), Image.LANCZOS)
        path = os.path.join(img_dir, fid + ".jpg")
        im.save(path + ".part", format="JPEG", quality=Q)
        os.replace(path + ".part", path)
        entries.append({
            "id": fid, "file": fid + ".jpg",
            "title": r["name"], "title_en": "",
            "author": author_map[r["kw"]], "type": "Painting",
            "orientation": classify(*im.size),
            "source": "故宫博物院数字文物库(仅个人欣赏)",
        })
        print(f"OK [{i+1}/{len(picked)}] {fid} {im.size[0]}x{im.size[1]} "
              f"[{entries[-1]['orientation']}] {r['name']}")

    pack = {
        "pack": "ming-qing-xieyi", "name": "明清写意",
        "version": 1,
        "description": "八大山人·徐渭·石涛·陈淳 写意书画,故宫数字文物库高清拼接(个人欣赏用)",
        "entries": entries,
    }
    with open(manifest, "w", encoding="utf-8") as f:
        json.dump(pack, f, ensure_ascii=False, indent=1)
    from collections import Counter
    print(f"\n完成: {len(entries)} 幅 {dict(Counter(e['orientation'] for e in entries))} -> {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
