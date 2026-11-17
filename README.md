# 卧游(WoYou)— 极简书画桌面

vivo X Fold5 / Android 16 的极简启动器(原素屏):纯书画壁纸 + 底部 5 槽常用应用 dock。
灭屏自动轮换(锁屏+主屏同步),双指缩放赏画(整幅/铺满/6x 局部),左右滑换画,
上滑退回系统桌面。内置包随 APK,外置包 zip 投递(一次安装,后续加图免重装)。

## 目录结构

| 路径 | 内容 |
|---|---|
| `app/` | Android 工程(Kotlin + Compose) |
| `packs/chinese-culture/` | 书画资源包源(当前:中国书画,后续可扩西方绘画)(92 幅原图 + pack.json) |
| `scripts/` | 资源采集脚本(Met / Cleveland CC0) |
| `docs/` | 设计文档 / 资源网站调研 / 资源包格式 |

- 资源包安装/扩充:[docs/pack-format.md](docs/pack-format.md)
- 资源网站清单:[docs/resources-chinese-art-sites.md](docs/resources-chinese-art-sites.md)
- 设计与实现计划:`docs/superpowers/`

## 一键部署(克隆后首次构建)

仓库不含大图(全部可从博物馆 CC0 接口复原),克隆后运行:

```bash
bash scripts/deploy.sh            # 下载内置 HD 20 幅 + 资源包 92 幅原图 → 打包 zip → 构建 APK
PACK_COUNT=4 bash scripts/deploy.sh  # 快速验证模式(仅 4 幅)
```

产物与安装:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb push packs/chinese-culture.zip /sdcard/Android/data/com.neal.suping/files/packs-inbox/
adb shell am force-stop com.neal.suping && adb shell am start -n com.neal.suping/.MainActivity
```

依赖:JDK 17、Android SDK(ANDROID_HOME)、Python3 + Pillow、zip。

## 目录结构补充

## 内置资源包(随 APK,20 幅)

| # | id | 题名 | 作者 | 类别 | 画幅 | 馆藏 |
|---|---|---|---|---|---|---|
| 1 | met-910543 | 梳妆台前的女子 | Leng Mei | 绘画 | 竖 | Met |
| 2 | met-40055 | 明皇幸蜀图 | 佚名 | 绘画 | 横 | Met |
| 3 | met-45636 | 虞山林壑图 | Ni Zan | 绘画 | 竖 | Met |
| 4 | met-35969 | 梨枝鹦鹉图 | Jin Zunnian | 绘画 | 横 | Met |
| 5 | met-35970 | 琵琶行图 | Ding Yunpeng | 绘画 | 横 | Met |
| 6 | met-36012 | 文人赏秋图 | 佚名 | 绘画 | 竖 | Met |
| 7 | met-36013 | 竹林仕女图 | Qiu Ying | 绘画 | 竖 | Met |
| 8 | met-36014 | 山水 | Zhao Zuo | 绘画 | 竖 | Met |
| 9 | met-36015 | 凤头鹦鹉图 | Chen Shu | 绘画 | 竖 | Met |
| 10 | met-36005 | 山市晴岚 | Xia Gui | 绘画 | 方 | Met |
| 11 | met-36020 | 仿马麟石榴图 | 佚名 | 绘画 | 方 | Met |
| 12 | met-36037 | 松下赏月图 | Ma Yuan | 绘画 | 方 | Met |
| 13 | met-36039 | 柳树骏马图 | 佚名 | 绘画 | 方 | Met |
| 14 | met-36047 | 小景山水 | Zhang Zongcang | 绘画 | 方 | Met |
| 15 | met-36055 | 古松山水图 | Ma Lin | 绘画 | 方 | Met |
| 16 | met-36089 | 秋景山水(为周亮工册页) | Xiang Shengmo | 绘画 | 横 | Met |
| 17 | met-36090 | 白鹤山(为周亮工册页) | Ye Xin | 绘画 | 横 | Met |
| 18 | met-36091 | 山居图(为周亮工册页) | Shi Lin | 绘画 | 横 | Met |
| 19 | met-36168 | 仿古山水 | Du Xiang | 绘画 | 竖 | Met |
| 20 | met-40081 | 王羲之观鹅图 | Qian Xuan | 绘画 | 竖 | Met |

## 书画资源包(外置 zip,当前 92 幅,全部原图)

| # | id | 题名 | 作者 | 类别 | 画幅 | 馆藏 |
|---|---|---|---|---|---|---|
| 1 | cle-136951 | 王維詩 | 佚名 | 书法 | 横 | Cleveland |
| 2 | cle-162869 | 吟風一樣松 | 佚名 | 书法 | 竖 | Cleveland |
| 3 | cle-162868 | Calligraphy in Semi-Cursive Style (xing-caoshu) | 佚名 | 书法 | 横 | Cleveland |
| 4 | cle-668916 | 對聯書法 | 佚名 | 书法 | 竖 | Cleveland |
| 5 | cle-543423 | 對聯書法 | 佚名 | 书法 | 竖 | Cleveland |
| 6 | cle-668914 | 對聯書法 | 佚名 | 书法 | 竖 | Cleveland |
| 7 | cle-160290 | 行楷 書 | 佚名 | 书法 | 竖 | Cleveland |
| 8 | cle-162091 | Calligraphy in Running Style based on Wang Bo's Essay on Tengwang Pavilion | 佚名 | 书法 | 横 | Cleveland |
| 9 | cle-149416 | Poem | 佚名 | 书法 | 方 | Cleveland |
| 10 | cle-142642 | 春景圖 | 佚名 | 绘画 | 横 | Cleveland |
| 11 | cle-132908 | 仿郭忠恕山水 | 佚名 | 绘画 | 竖 | Cleveland |
| 12 | cle-160947 | 牧牛圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 13 | cle-154086 | Landscape with Woodcutters Returning Home | 佚名 | 绘画 | 竖 | Cleveland |
| 14 | cle-160948 | 牧牛圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 15 | cle-132016 | 仿倪瓚設色山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 16 | cle-149606 | Paintings after Ancient Masters: Landscape in the Style of Ni Zan | 佚名 | 绘画 | 方 | Cleveland |
| 17 | cle-132926 | Landscape Album in Various Styles: The Stream of Wuling | 佚名 | 绘画 | 横 | Cleveland |
| 18 | cle-129861 | 春郊回雁圖 | 佚名 | 绘画 | 横 | Cleveland |
| 19 | cle-144286 | 仿董巨山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 20 | cle-150932 | Landscape Ink-Play | 佚名 | 绘画 | 方 | Cleveland |
| 21 | cle-149614 | Paintings after Ancient Masters: Portrait of Zhongqing in a Landscape | 佚名 | 绘画 | 方 | Cleveland |
| 22 | cle-135836 | 溪山蘭若圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 23 | cle-149613 | Paintings after Ancient Masters: Daoist and Crane in Autumn Landscape | 佚名 | 绘画 | 方 | Cleveland |
| 24 | cle-130496 | 風竹圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 25 | cle-150710 | Ink Bamboo | 佚名 | 绘画 | 竖 | Cleveland |
| 26 | cle-543409 | 墨竹雪圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 27 | cle-150728 | Bamboo in Four Seasons: Summer | 佚名 | 绘画 | 竖 | Cleveland |
| 28 | cle-152548 | 竹蟲圖 | 佚名 | 绘画 | 方 | Cleveland |
| 29 | cle-140153 | 竹蟲圖 | 佚名 | 绘画 | 方 | Cleveland |
| 30 | cle-152556 | 白梅與禽 | 佚名 | 绘画 | 方 | Cleveland |
| 31 | cle-145907 | 萱蝶圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 32 | cle-147930 | 春柳聚禽圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 33 | cle-152551 | Birds on a Peach Branch | 佚名 | 绘画 | 横 | Cleveland |
| 34 | cle-149880 | 三友百禽圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 35 | cle-149619 | Paintings after Ancient Masters: A Bird and Peach-Blossom Branch | 佚名 | 绘画 | 方 | Cleveland |
| 36 | cle-160133 | 秋景鶉雀圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 37 | cle-143318 | Sleeping Bird on a Prunus Branch | 佚名 | 绘画 | 方 | Cleveland |
| 38 | cle-143462 | 墨花圖 | 佚名 | 绘画 | 横 | Cleveland |
| 39 | cle-159726 | 海棠圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 40 | cle-141200 | 蘆葉達磨圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 41 | cle-145430 | 墨梅圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 42 | cle-148237 | 山水花鳥圖冊 | 佚名 | 绘画 | 方 | Cleveland |
| 43 | cle-94611 | 花石圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 44 | cle-143238 | Desk Album: Flower and Bird Paintings | 佚名 | 绘画 | 竖 | Cleveland |
| 45 | cle-143237 | 五色芍藥圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 46 | cle-142579 | 秦淮憶舊圖冊 | 佚名 | 绘画 | 方 | Cleveland |
| 47 | cle-149415 | 早秋夜泊圖 | 佚名 | 绘画 | 横 | Cleveland |
| 48 | cle-155051 | 文殊菩薩 | 佚名 | 绘画 | 方 | Cleveland |
| 49 | cle-134610 | The Hunt | 佚名 | 绘画 | 横 | Cleveland |
| 50 | cle-163124 | Album of Daoist and Buddhist Themes: Procession of Daoist Deities: Leaf 26 | 佚名 | 绘画 | 方 | Cleveland |
| 51 | cle-134607 | The Kill | 佚名 | 绘画 | 横 | Cleveland |
| 52 | cle-136759 | One Hundred Children at Play | 佚名 | 绘画 | 横 | Cleveland |
| 53 | cle-163139 | Album of Daoist and Buddhist Themes: Procession of Daoist Deities: Leaf 4 | 佚名 | 绘画 | 方 | Cleveland |
| 54 | cle-152822 | Elephant, Horse, and Hare | 佚名 | 绘画 | 竖 | Cleveland |
| 55 | cle-95171 | 騎馬狩獵 | 佚名 | 绘画 | 竖 | Cleveland |
| 56 | cle-149590 | 塞上野趣圖 | 佚名 | 绘画 | 横 | Cleveland |
| 57 | cle-149791 | 青弁圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 58 | cle-160135 | 溪山漁隱圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 59 | cle-142641 | 五洩山 | 佚名 | 绘画 | 竖 | Cleveland |
| 60 | cle-160737 | 洞山 | 佚名 | 绘画 | 方 | Cleveland |
| 61 | cle-148362 | 夢遊天台圖 | 佚名 | 绘画 | 横 | Cleveland |
| 62 | cle-160137 | 仙山圖 | 佚名 | 绘画 | 横 | Cleveland |
| 63 | cle-160734 | 鳳凰山 | 佚名 | 绘画 | 方 | Cleveland |
| 64 | cle-163145 | 道佛圖冊: 搜山圖冊頁 | 佚名 | 绘画 | 方 | Cleveland |
| 65 | cle-149413 | 江村漁樂圖 | 佚名 | 绘画 | 方 | Cleveland |
| 66 | cle-145426 | 江村風雨圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 67 | cle-142578 | 秦淮憶舊圖冊 | 佚名 | 绘画 | 竖 | Cleveland |
| 68 | cle-152832 | River Landscape | 佚名 | 绘画 | 竖 | Cleveland |
| 69 | cle-142571 | 秦淮憶舊圖冊 | 佚名 | 绘画 | 方 | Cleveland |
| 70 | cle-142573 | 秦淮憶舊圖冊 | 佚名 | 绘画 | 竖 | Cleveland |
| 71 | cle-152549 | Willows | 佚名 | 绘画 | 横 | Cleveland |
| 72 | cle-142572 | 秦淮憶舊圖冊 | 佚名 | 绘画 | 方 | Cleveland |
| 73 | met2-40188 | Quatrain on Late Spring | Emperor Lizong | 书法 | 方 | Met |
| 74 | met2-829393 | Chinese Poem on Zen Meditation | Feiyin Tongrong | 书法 | 横 | Met |
| 75 | met2-39919 | Poem Written in a Boat on the Wu River | Mi Fu | 书法 | 横 | Met |
| 76 | met2-45777 | Awaiting the Emperor's Return from the Southern Suburbs | Wen Zhengming | 书法 | 竖 | Met |
| 77 | met2-40180 | Quatrain by Meng Haoran | Emperor Lizong | 书法 | 方 | Met |
| 78 | met2-853686 | Transcription of Three of Cao Tang’s “Smaller Wandering Immortal Poems” | Da Chongguang | 书法 | 竖 | Met |
| 79 | cle-130219 | 仿荊關山水 | 佚名 | 绘画 | 竖 | Cleveland |
| 80 | cle-132930 | 四季山水圖冊 | 佚名 | 绘画 | 横 | Cleveland |
| 81 | cle-95208 | 山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 82 | cle-173659 | 遠望南山 | 佚名 | 绘画 | 方 | Cleveland |
| 83 | cle-95209 | 山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 84 | cle-160946 | 牧牛圖 | 佚名 | 绘画 | 横 | Cleveland |
| 85 | cle-95207 | 山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 86 | cle-132924 | 四季山水圖冊 | 佚名 | 绘画 | 横 | Cleveland |
| 87 | cle-95206 | 山水圖 | 佚名 | 绘画 | 竖 | Cleveland |
| 88 | cle-152828 | Landscape after Mi Fu | 佚名 | 绘画 | 竖 | Cleveland |
| 89 | cle-149610 | Paintings after Ancient Masters: Autumn Landscape | 佚名 | 绘画 | 方 | Cleveland |
| 90 | cle-132928 | Landscape Album in Various Styles: Traveling in Autumn Mountains | 佚名 | 绘画 | 横 | Cleveland |
| 91 | cle-132931 | Landscape Album in Various Styles: Pleasure in a Mountain Brook | 佚名 | 绘画 | 横 | Cleveland |
| 92 | cle-152827 | Landscape in the Manner of Ma Yuan | 佚名 | 绘画 | 竖 | Cleveland |

> 授权:全部 CC0 / 公有领域(Met Open Access、Cleveland Museum of Art Open Access)。
