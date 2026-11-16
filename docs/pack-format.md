# 素屏资源包格式与安装方式

> 应用「一次安装,后续添加图片」的机制。v1,2026-11-16。

## 目录约定

应用启动时扫描以下两个 `packs` 根目录(每个子目录一个包):

```
/sdcard/Android/data/com.neal.suping/files/packs/   ← 推荐:adb push 直达,免任何权限
/data/data/com.neal.suping/files/packs/             ← 内部存储(备用)
```

包目录结构:

```
packs/<pack-id>/
├── pack.json
└── images/
    ├── xxx-1.jpg
    └── xxx-2.jpg ...
```

## pack.json 格式

```json
{
  "pack": "chinese-culture",        // 包 id(目录名),必填
  "name": "中国文化",                // 显示名(预留)
  "version": 1,
  "description": "……",
  "entries": [
    {
      "id": "cle-12345",            // 全局唯一(建议 前缀-馆藏号)
      "file": "cle-12345.jpg",      // 相对 images/
      "title": "王維詩",             // 题名(中文优先)
      "title_en": "Poem by Wang Wei",
      "author": "Song Lizong",
      "type": "Calligraphy",        // Calligraphy | Painting
      "orientation": "V",           // V 竖幅 / H 横幅 / S 方幅
      "source": "Cleveland Museum of Art (CC0)"
    }
  ]
}
```

规则:
- `orientation` 缺省/非法时按图片实际尺寸推断
- 跨包重复 `id` 自动去重(先到先得:内置包 → 包名字典序)
- `images/` 中未被 pack.json 引用的文件忽略;被引用但不存在的条目丢弃
- 换图轮换、按屏选向、洗牌队列对外置包同样生效(id 进队列,包删除后旧队列 id 自动消毒)

## 添加 / 替换 / 删除

```bash
# 添加(新包)
adb push packs/chinese-culture /sdcard/Android/data/com.neal.suping/files/packs/

# 替换(整包覆盖)
adb push packs/chinese-culture/. /sdcard/Android/data/com.neal.suping/files/packs/chinese-culture/

# 删除
adb shell rm -rf /sdcard/Android/data/com.neal.suping/files/packs/chinese-culture
```

**任何增删改后需重启应用生效**(强制停止再打开;资源包只在进程启动时扫描):

```bash
adb shell am force-stop com.neal.suping
adb shell input keyevent KEYCODE_HOME   # 或 am start 显式拉起
```

## 授权要求

包内图片须为可自由分发的授权(CC0/公有领域)。采集脚本(scripts/fetch_*.py)只取 CC0;
资源网站清单与各馆授权见 `docs/resources-chinese-art-sites.md`。

## 现有包

| 包 | 内容 | 状态 |
|---|---|---|
| (内置) | Met 书画 20 幅 | 随 APK |
| chinese-culture | Cleveland+Met 书法/绘画 85 幅 | 外置,scripts/fetch_pack_culture.py 生成 |
