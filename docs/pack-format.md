# 素屏资源包格式与安装方式(v2 · zip 投递制)

> 应用「一次安装,后续添加图片」的机制。2026-11-17 v2:改为 zip 投递。
> 背景:vivo 等 ROM 拒绝应用访问 adb(shell)创建的目录(listFiles/canRead 均失败),
> 因此 shell 只投递「文件」(zip),全部目录由应用自建自管。

## 投递流程(三条命令)

```bash
# 1. 打包(在包内容根目录,注意不要带目录前缀)
cd packs/chinese-culture && zip -qr ../chinese-culture.zip . && cd ../..

# 2. 推送(先让应用跑一次以创建 inbox 目录)
adb push packs/chinese-culture.zip \
  /sdcard/Android/data/com.neal.suping/files/packs-inbox/

# 3. 重启应用生效
adb shell am force-stop com.neal.suping
adb shell am start -n com.neal.suping/.MainActivity
```

应用启动时:扫描 inbox 中 zip → 解包到内部存储 `files/packs-unpacked/<包名>/` →
解析 pack.json → 合并进轮换目录(zip 内容未变则跳过重解包)。

## 包内容格式(zip 内)

```
pack.json
images/*.jpg
```

pack.json(与 v1 相同):

```json
{
  "pack": "chinese-culture",
  "name": "中国文化",
  "version": 1,
  "entries": [
    {"id":"cle-12345","file":"cle-12345.jpg","title":"王維詩",
     "title_en":"Poem by Wang Wei","author":"Song Lizong",
     "type":"Calligraphy","orientation":"V","source":"Cleveland Museum of Art (CC0)"}
  ]
}
```

规则:
- 兼容两种 zip 布局:根级 pack.json,或唯一子目录内 pack.json
- `orientation` 缺省/非法按 S 处理(采集脚本都会写入)
- 跨包重复 `id` 去重(内置包 → 包名字典序)
- Zip-Slip 路径穿越拦截
- 轮换/按屏选向/洗牌队列对外置包同样生效;包移除后旧队列 id 自动消毒

## 替换 / 删除

```bash
# 替换:覆盖同名 zip(内容变化会在重启时自动重解包)
adb push --sync packs/chinese-culture.zip /sdcard/Android/data/com.neal.suping/files/packs-inbox/

# 删除:删 zip + 已解包目录,重启
adb shell rm /sdcard/Android/data/com.neal.suping/files/packs-inbox/chinese-culture.zip
adb shell run-as com.neal.suping rm -rf files/packs-unpacked/chinese-culture   # 仅 debug 包可用 run-as
adb shell am force-stop com.neal.suping
```

## 授权要求

包内图片须为可自由分发授权(CC0/公有领域)。资源网站清单见
`docs/resources-chinese-art-sites.md`;采集脚本 `scripts/fetch_pack_culture.py`。

## 现有包

| 包 | 内容 | 投递物 |
|---|---|---|
| (内置) | Met 书画 20 幅(含 4000px HD 层) | 随 APK |
| chinese-culture | Cleveland+Met 书法/绘画 92 幅原图(3400px+) | `packs/chinese-culture.zip`(362MB) |
