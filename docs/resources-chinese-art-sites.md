# 中国书法与绘画数字资源网站列表

> 调研日期:2026-11-16(13 轮全网搜索整理)。用于素屏壁纸资源包的采集与后续扩充。

## 一、可直接程序化采集(免 API Key、CC0/公有领域)

| # | 资源 | 入口 | 授权 | 中国书画规模 | 备注 |
|---|---|---|---|---|---|
| 1 | **大都会博物馆 Open Access API** | collectionapi.metmuseum.org/public/collection/v1 | CC0 子集(isPublicDomain) | 亚洲部数千件书画,法书精品多 | 检索用 v1.1/search(v1 检索端点 2026-10 起 410);本项目首批 20 幅来源 |
| 2 | **克利夫兰艺术博物馆 Open Access API** | openaccess-api.clevelandart.org/api/artworks | CC0(cc0=1) | 中国书画馆藏极强,法书尤佳 | 免 key;参数 has_image=1&type=Painting/Calligraphy&q=chinese;本项目第二批来源 |
| 3 | **台北故宫 Open Data** | digitalarchive.npm.gov.tw/opendata | 低阶图 CC0;中阶图 CC BY 4.0 | 约 41 万件低阶(100 万像素)/ 7 万+ 精选 | 无 API,页面检索下载;法书《快雪时晴》《寒食帖》等镇馆级 |
| 4 | **Wikimedia Commons** | commons.wikimedia.org/w/api.php | PD-Art(平面艺术品摄影复制品公有领域) | 清明上河图、富春山居图等名迹高清 | MediaWiki API 按分类抓取(Category:Chinese paintings / 中国书法分类) |

## 二、开放但有门槛(API Key / IIIF 拼装)

| # | 资源 | 入口 | 授权 | 备注 |
|---|---|---|---|---|
| 5 | 史密森尼国立亚洲艺术馆(Freer\|Sackler) | asia.si.edu / api.si.edu | CC0 子集 | 中国画收藏世界级;API 需申请 key(免费) |
| 6 | 芝加哥艺术博物馆 API | api.artic.edu | CC0 子集(is_public_domain) | IIIF 图像服务;免 key;Arts of Asia 部 |
| 7 | 哈佛艺术博物馆 API | github.com/harvardartmuseums/api-docs | 公有领域图像 | 需 API key;imagepermissionlevel=0 过滤 |
| 8 | 美国国家美术馆(NGA) | nga.gov/artworks/free-images-and-open-access | 公有领域 | 6 万+ 可下载;数据集下载为主,无正式 REST API |
| 9 | 荷兰国立博物馆(Rijksmuseum) | data.rijksmuseum.nl | CC0(imgonly+rights 过滤) | 需 key;中国藏品少而精,均 ~4500px |

## 三、聚合站与中文资源(人工/半自动)

| # | 资源 | 入口 | 授权 | 备注 |
|---|---|---|---|---|
| 10 | **书格** | shuge.org | 公共领域(伯尔尼公约标准) | 古籍善本/书画高清 PDF,单页 1400px+,无水印;无 API,适合人工挑选 |
| 11 | Picryl / GetArchive | picryl.com | 公有领域聚合 | 聚合各馆已开放图,检索方便 |
| 12 | Rawpixel | rawpixel.com(CC0 板块) | CC0 | 十竹斋笺谱等木刻版画类 |
| 13 | Public Domain Review / OpenCulture | publicdomainreview.org / openculture.com | 导航 | 各馆开放政策新闻与入口集合 |

## 四、受限资源(知悉即可)

- **北京故宫博物院数字文物库**(dpm.org.cn/digicol):10 万+ 件高清在线可看,**官方下载需影像授权申请**,不宜程序化采集
- 台北故宫高阶图(>600 万像素)需申请
- 日本各大馆(文化遺産オンライン等)以日本画为主,且 IIIF 权限混杂

## 五、本项目采用策略

1. **第一批(已内置 APK)**:Met CC0 书画 20 幅(见 assets/wallpapers/)
2. **第二批(中国文化资源包)**:Met 书法 + Cleveland CC0 书画,合计 ≥80 幅,以外置资源包形式安装(见 scripts/fetch_pack_culture.py)
3. **后续扩充**:台北故宫低阶 CC0(法书镇馆之宝)与 Wikimedia 名迹高清为优先候选

## 引用来源

- [Cleveland Museum of Art Open Access](https://www.clevelandart.org/open-access) / [API](https://openaccess-api.clevelandart.org) / [GitHub 数据集](https://github.com/ClevelandMuseumArt/openaccess)
- [The Met Open Access](https://www.metmuseum.org/hubs/open-access)
- [台北故宫 Open Data 专区](https://digitalarchive.npm.gov.tw/opendata) / [利用说明](https://www.npm.gov.tw/Articles.aspx?sno=03012918&l=1)
- [Smithsonian Open Access — NMAA](https://asia-archive.si.edu/collections/smithsonian-open-access)
- [Art Institute of Chicago API](https://api.artic.edu) / [Open Access](https://www.artic.edu/open-access/open-access-images)
- [Harvard Art Museums API 文档](https://github.com/harvardartmuseums/api-docs)
- [NGA Free Images](https://www.nga.gov/artworks/free-images-and-open-access)
- [Rijksmuseum Data Services](https://data.rijksmuseum.nl) / [图像政策](https://www.rijksmuseum.nl/en/research/image-requests)
- [Wikimedia Commons:清明上河图](https://commons.wikimedia.org/wiki/File:%E6%B8%85%E6%98%8E%E4%B8%8A%E6%B2%B3%E5%9B%BE.jpg) / [富春山居图](https://commons.wikimedia.org/wiki/File:%E5%AF%8C%E6%98%A5%E5%B1%B1%E5%B1%85%E5%9C%96(%E7%84%A1%E7%94%A8%E5%B8%AB%E5%8D%B7).jpg) / [中国书法分类](https://commons.wikimedia.org/wiki/Category:Chinese_calligraphy_by_museum)
- [书格](https://www.shuge.org) / [书格资源集](https://www.shuge.org/collections)
- [故宫博物院数字文物库报道](https://tech.ifeng.com/c/7oPDwnKQb4V) / [影像授权](https://www.dpm.org.cn/bottom/apply_image.html)
- [OpenCulture 台北故宫 7 万图报道](https://www.openculture.com/2018/08/free-download-70000-high-resolution-images-chinese-art-taipeis-national-palace-museum.html)
- [Open GLAM: Rijksmuseum 案例](https://openglam.org/2013/02/27/case-study-rijksmuseum-releases-111-000-high-quality-images-to-the-public-domain)
