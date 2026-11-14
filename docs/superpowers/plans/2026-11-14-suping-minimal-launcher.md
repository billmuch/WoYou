# 素屏(SuPing)极简桌面实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为 vivo X Fold5(Android 16)实现「素屏」极简启动器:内置书画壁纸灭屏轮换(锁屏+主屏同步)、底部 5 槽图标 dock、长按配置、上滑退回系统桌面,完成后 adb 安装供用户试用。

**Architecture:** 单 Activity Compose 应用。`SupingApp`(Application)持有 `RotationController`(灭屏广播 → 选图 → `WallpaperManager.setBitmap(FLAG_LOCK|FLAG_SYSTEM)`),UI 层全屏自绘壁纸 + dock。选图/槽位等纯逻辑与 Android 解耦,JVM 可测。数据存 DataStore(3 个键)。

**Tech Stack:** Kotlin 2.0.21、Jetpack Compose(BOM 2024.12.01)、DataStore Preferences、AGP 8.7.3 + Gradle 8.10.2、minSdk 30 / targetSdk 35、JUnit4。

**规格修订(实现中确定的三处偏差,Task 4 一并改 spec):**
1. minSdk 29→30(免 `WindowManager` 新旧 API 分支)
2. 折叠适配用 `LocalConfiguration` 尺寸分级替代 WindowSizeClass(等价、少一个依赖)
3. `wallpaper_current: Int` → `wallpaper_current_id: String`(id 对未来壁纸包扩展更稳);灭屏广播注册于 Application 生命周期而非 Activity(用户在别的应用里灭屏也能换图)

**文件结构总览:**

```
├── settings.gradle.kts / build.gradle.kts / gradle.properties / gradle/libs.versions.toml
├── local.properties / .gitignore
├── scripts/fetch_wallpapers.py          ← Met CC0 抓图脚本(Task 2)
├── docs/superpowers/specs/…design.md    ← Task 4 微修
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/AndroidManifest.xml
        ├── main/res/(colors|themes).xml, drawable/ic_launcher_foreground.xml, mipmap-anydpi-v26/ic_launcher.xml
        ├── main/java/com/neal/suping/
        │   ├── SupingApp.kt             ← Application:装配 controller
        │   ├── MainActivity.kt          ← 唯一 Activity(HOME)
        │   ├── engine/Wallpaper.kt      ← 数据模型 + catalog 加载
        │   ├── engine/WallpaperSelector.kt ← 洗牌队列 + 方向过滤(纯 Kotlin)
        │   ├── engine/OrientationPolicy.kt ← 屏幕形态→画幅偏好(纯 Kotlin)
        │   ├── engine/DockSlots.kt      ← 槽位序列化(纯 Kotlin)
        │   ├── engine/SettingsRepository.kt ← DataStore 读写
        │   ├── engine/AssetDecoder.kt   ← assets 解码(降采样)
        │   ├── engine/RotationController.kt ← 灭屏轮换 + 锁屏写入
        │   └── ui/DesktopScreen.kt      ← 桌面:壁纸层/dock/手势/对话框
        │   └── ui/AppPickerSheet.kt     ← 应用选择 BottomSheet
        │   └── ui/Resolve.kt            ← 包查询/默认槽/启动/图标
        ├── main/assets/wallpapers/*.jpg + wallpapers.json
        └── test/java/com/neal/suping/engine/ ← WallpaperSelectorTest / OrientationPolicyTest / DockSlotsTest
```

---

### Task 1: 工程脚手架 + Gradle Wrapper 自举 + 可安装空白应用

**Files:**
- Create: `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradle/libs.versions.toml`、`local.properties`、`.gitignore`
- Create: `app/build.gradle.kts`、`app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/colors.xml`、`app/src/main/res/values/themes.xml`、`app/src/main/res/drawable/ic_launcher_foreground.xml`、`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- Create: `app/src/main/java/com/neal/suping/MainActivity.kt`

- [ ] **Step 1: 写入根构建文件**

`settings.gradle.kts`:
```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "suping"
include(":app")
```

`build.gradle.kts`(根):
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
```

`gradle.properties`:
```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

`gradle/libs.versions.toml`:
```toml
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
coreKtx = "1.15.0"
activityCompose = "1.9.3"
composeBom = "2024.12.01"
lifecycle = "2.8.7"
datastore = "1.1.1"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-material-icons-core = { group = "androidx.compose.material", name = "material-icons-core", version = "1.7.6" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
junit = { group = "junit", name = "junit", version = "4.13.2" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

`local.properties`:
```properties
sdk.dir=/home/neal/Android/Sdk
```

`.gitignore`:
```
.gradle/
build/
app/build/
local.properties
.idea/
*.iml
.cxx/
.DS_Store
```

- [ ] **Step 2: 写入 app 模块**

`app/build.gradle.kts`:
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.neal.suping"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.neal.suping"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
}
```

`app/src/main/AndroidManifest.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.SET_WALLPAPER" />

    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
        <intent>
            <action android:name="android.media.action.STILL_IMAGE_CAMERA" />
        </intent>
    </queries>

    <application
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:label="素屏"
        android:theme="@style/Theme.Suping">

        <activity
            android:name=".MainActivity"
            android:clearTaskOnLaunch="true"
            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|density|uiMode|keyboardHidden"
            android:exported="true"
            android:launchMode="singleTask">
            <intent-filter android:priority="1">
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

`app/src/main/res/values/colors.xml`:
```xml
<resources>
    <color name="ic_launcher_background">#F2EDE3</color>
</resources>
```

`app/src/main/res/values/themes.xml`:
```xml
<resources>
    <style name="Theme.Suping" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@android:color/black</item>
        <item name="android:statusBarColor">@android:color/transparent</item>
        <item name="android:navigationBarColor">@android:color/transparent</item>
    </style>
</resources>
```

`app/src/main/res/drawable/ic_launcher_foreground.xml`(墨点):
```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#26221C"
        android:pathData="M52,50 m-20,0 a20,20 0 1,1 40,0 a20,20 0 1,1 -40,0" />
    <path
        android:fillColor="#26221C"
        android:pathData="M63,72 m-6,0 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0" />
</vector>
```

`app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`:
```xml
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

`app/src/main/java/com/neal/suping/MainActivity.kt`:
```kotlin
package com.neal.suping

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF161310)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "素屏", color = Color(0xFFE8E1D4), fontSize = 28.sp)
            }
        }
    }
}
```

- [ ] **Step 3: Gradle Wrapper 自举并构建**

```bash
mkdir -p ~/tools
curl -fL -o /tmp/gradle-8.10.2-bin.zip https://services.gradle.org/distributions/gradle-8.10.2-bin.zip
unzip -q /tmp/gradle-8.10.2-bin.zip -d ~/tools
~/tools/gradle-8.10.2/bin/gradle wrapper --gradle-version 8.10.2 --no-daemon
./gradlew :app:assembleDebug --no-daemon
```
Expected: 最后输出 `BUILD SUCCESSFUL`;APK 生成于 `app/build/outputs/apk/debug/app-debug.apk`。(首次运行需联网下载 AGP/依赖,5-15 分钟属正常)

- [ ] **Step 4: 安装到真机验证**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.neal.suping/.MainActivity
adb exec-out screencap -p > /tmp/suping_t1.png
```
Expected: `Success`;`Status: ok`;截图为墨色背景居中「素屏」二字(用 Read 查看 /tmp/suping_t1.png 确认)。

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: 工程脚手架与空白 Compose Activity(HOME 类别)"
```

---

### Task 2: 壁纸资产抓取(Met Open Access, CC0)

**Files:**
- Create: `scripts/fetch_wallpapers.py`
- Create: `app/src/main/assets/wallpapers/*.jpg`(~20 张,脚本产出)
- Create: `app/src/main/assets/wallpapers/wallpapers.json`(人工整理)

- [ ] **Step 1: 确认 Pillow 可用**

```bash
python3 -c "import PIL; print(PIL.__version__)" || pip3 install --user Pillow
```
Expected: 打印版本号(如 `10.2.0`)。

- [ ] **Step 2: 写入抓取脚本**

`scripts/fetch_wallpapers.py`:
```python
#!/usr/bin/env python3
"""从大都会博物馆 Open Access(CC0)抓取中国书画壁纸。

输出: app/src/main/assets/wallpapers/met-*.jpg + scripts/wallpapers_draft.json
用法: python3 scripts/fetch_wallpapers.py
"""
import json
import os
import sys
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
    with urllib.request.urlopen(url, timeout=30) as r:
        return json.loads(r.read().decode("utf-8"))


def search_ids(q):
    params = urllib.parse.urlencode(
        {"departmentId": 6, "hasImages": "true", "isHighlight": "true", "q": q}
    )
    try:
        return http_json(f"{API}/search?{params}").get("objectIDs") or []
    except Exception as e:
        print(f"search 失败 {q}: {e}")
        return []


def fetch_object(oid):
    try:
        return oid, http_json(f"{API}/objects/{oid}")
    except Exception:
        return oid, None


def usable(obj):
    return (
        obj.get("isPublicDomain") is True
        and obj.get("primaryImage")
        and obj.get("classification") in ("Paintings", "Calligraphy")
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


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    ids = []
    for q in QUERIES:
        ids += search_ids(q)
    ids = list(dict.fromkeys(ids))[:120]
    print(f"候选对象 {len(ids)} 个")

    cands = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        for oid, obj in ex.map(fetch_object, ids):
            if obj and usable(obj):
                cands.append(obj)
    print(f"公有领域书画 {len(cands)} 幅")

    picked = []
    counts = {"V": 0, "S": 0, "H": 0}

    def want(orientation):
        if counts[orientation] < TARGET[orientation]:
            return True
        return sum(counts.values()) < sum(TARGET.values())

    for obj in cands:
        if sum(counts.values()) >= sum(TARGET.values()):
            break
        oid = obj["objectID"]
        path = os.path.join(OUT_DIR, f"met-{oid}.jpg")
        try:
            download(obj["primaryImage"], path)
            im = Image.open(path).convert("RGB")
            w, h = im.size
            if min(w, h) < 900:
                os.remove(path)
                continue
            scale = LONGEST / max(w, h)
            if scale < 1:
                im = im.resize((int(w * scale), int(h * scale)), Image.LANCZOS)
            im.save(path, "JPEG", quality=JPEG_Q, optimize=True, progressive=True)
            w, h = im.size
        except Exception as e:
            print(f"处理失败 met-{oid}: {e}")
            continue
        orientation = classify(w, h)
        if not want(orientation):
            os.remove(path)
            continue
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

    with open(DRAFT, "w", encoding="utf-8") as f:
        json.dump(picked, f, ensure_ascii=False, indent=2)
    print(f"\n完成: {json.dumps(counts)} -> {DRAFT}")


if __name__ == "__main__":
    sys.exit(main())
```

- [ ] **Step 3: 运行脚本**

```bash
python3 scripts/fetch_wallpapers.py
```
Expected: 末行类似 `完成: {"V": 8, "S": 6, "H": 6} -> scripts/wallpapers_draft.json`;`ls app/src/main/assets/wallpapers | wc -l` = 20。若某方向不足,脚本会以其他方向补足至 20(可接受);若总数明显不足,把 QUERIES 再加几条后重跑。

- [ ] **Step 4: 人工整理 wallpapers.json**

打开 `scripts/wallpapers_draft.json`,逐条审阅:知名作品补中文题名(如 "Streams and Mountains under Fresh Snow" → 「雪后江山」按原意直译,不强行典故);无法确定规范译名的保留英文原题。输出 `app/src/main/assets/wallpapers/wallpapers.json`,每条字段:`id`、`file`、`title`、`author`、`orientation`(V/H/S),**id/file/orientation 必须与 draft 完全一致**。格式示例:

```json
[
  {"id": "met-45734", "file": "met-45734.jpg", "title": "雪后江山", "author": "Yuan Jiang", "orientation": "H"}
]
```

- [ ] **Step 5: 校验资产一致性**

```bash
python3 - <<'EOF'
import json, os
from collections import Counter
d = json.load(open('app/src/main/assets/wallpapers/wallpapers.json'))
files = set(os.listdir('app/src/main/assets/wallpapers')) - {'wallpapers.json'}
assert len(d) == len(files), (len(d), len(files))
assert all(e['file'] in files for e in d)
assert all(set(e) == {'id','file','title','author','orientation'} for e in d)
print(len(d), Counter(e['orientation'] for e in d))
EOF
du -sh app/src/main/assets/wallpapers
```
Expected: 打印 `20 Counter({...})`,目录总大小 ≤ ~30MB。

- [ ] **Step 6: Commit**

```bash
git add scripts/ app/src/main/assets/
git commit -m "feat: 内置 Met CC0 中国书画壁纸包(20 幅)"
```

---

### Task 3: 选图逻辑(TDD)

**Files:**
- Create: `app/src/main/java/com/neal/suping/engine/Wallpaper.kt`
- Create: `app/src/main/java/com/neal/suping/engine/WallpaperSelector.kt`
- Create: `app/src/main/java/com/neal/suping/engine/OrientationPolicy.kt`
- Test: `app/src/test/java/com/neal/suping/engine/WallpaperSelectorTest.kt`
- Test: `app/src/test/java/com/neal/suping/engine/OrientationPolicyTest.kt`

- [ ] **Step 1: 写失败测试**

`WallpaperSelectorTest.kt`:
```kotlin
package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WallpaperSelectorTest {

    private val catalog = listOf(
        Wallpaper("a", "a.jpg", "甲", Wallpaper.Orientation.V),
        Wallpaper("b", "b.jpg", "乙", Wallpaper.Orientation.H),
        Wallpaper("c", "c.jpg", "丙", Wallpaper.Orientation.V),
        Wallpaper("d", "d.jpg", "丁", Wallpaper.Orientation.H),
        Wallpaper("e", "e.jpg", "戊", Wallpaper.Orientation.S)
    )
    private val all = setOf(
        Wallpaper.Orientation.V, Wallpaper.Orientation.H, Wallpaper.Orientation.S
    )

    @Test
    fun `一轮之内不重复`() {
        val sel = WallpaperSelector(catalog, random = Random(42))
        val drawn = (1..5).map { sel.next(all).id }
        assertEquals(catalog.size, drawn.toSet().size)
    }

    @Test
    fun `竖屏形态优先取 V 或 S`() {
        val sel = WallpaperSelector(catalog, random = Random(7))
        val preferred = setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)
        repeat(3) {
            assertTrue(sel.next(preferred).orientation != Wallpaper.Orientation.H)
        }
    }

    @Test
    fun `方向耗尽回退队首`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("b", "d"), random = Random(1))
        assertEquals("b", sel.next(setOf(Wallpaper.Orientation.V)).id)
    }

    @Test
    fun `持久化恢复并继续消耗队列`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("a", "b"), random = Random(1))
        assertEquals(listOf("a", "b"), sel.remaining)
        sel.next(all)
        assertEquals(listOf("b"), sel.remaining)
    }

    @Test
    fun `队列取尽自动重新洗牌`() {
        val sel = WallpaperSelector(catalog, random = Random(3))
        repeat(5) { sel.next(all) }
        assertEquals(0, sel.remaining.size)
        val again = sel.next(all)
        assertTrue(catalog.any { it.id == again.id })
    }
}
```

`OrientationPolicyTest.kt`:
```kotlin
package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationPolicyTest {

    @Test
    fun `折叠外屏 1172x2748 取 V 与 S`() {
        assertEquals(
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S),
            OrientationPolicy.preferredFor(1172, 2748)
        )
    }

    @Test
    fun `展开内屏 2200x2480 取 S 与 H`() {
        assertEquals(
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H),
            OrientationPolicy.preferredFor(2200, 2480)
        )
    }

    @Test
    fun `宽高比 0.75 为界`() {
        assertEquals(
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H),
            OrientationPolicy.preferredFor(750, 1000)
        )
        assertEquals(
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S),
            OrientationPolicy.preferredFor(749, 1000)
        )
    }
}
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```
Expected: 编译失败 `Unresolved reference: WallpaperSelector`(类尚不存在)。

- [ ] **Step 3: 写实现**

`engine/Wallpaper.kt`:
```kotlin
package com.neal.suping.engine

import org.json.JSONArray

data class Wallpaper(
    val id: String,
    val file: String,
    val title: String,
    val orientation: Orientation
) {
    enum class Orientation { V, H, S }
}

object WallpaperCatalog {
    /** 解析 assets/wallpapers/wallpapers.json。 */
    fun load(json: String): List<Wallpaper> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Wallpaper(
                id = o.getString("id"),
                file = o.getString("file"),
                title = o.optString("title"),
                orientation = Wallpaper.Orientation.valueOf(o.getString("orientation"))
            )
        }
    }
}
```

`engine/WallpaperSelector.kt`:
```kotlin
package com.neal.suping.engine

import kotlin.random.Random

/** 洗牌队列选图:一轮不重图;按屏幕形态优先匹配画幅,耗尽回退队首。 */
class WallpaperSelector(
    private val catalog: List<Wallpaper>,
    private val queue: MutableList<String> = mutableListOf(),
    private val random: Random = Random.Default
) {
    init {
        if (queue.isEmpty()) refill()
    }

    val remaining: List<String> get() = queue.toList()

    fun next(preferred: Set<Wallpaper.Orientation>): Wallpaper {
        if (queue.isEmpty()) refill()
        val idx = queue.indexOfFirst { id ->
            catalog.firstOrNull { it.id == id }?.orientation in preferred
        }
        val takeAt = if (idx >= 0) idx else 0
        val id = queue.removeAt(takeAt)
        return catalog.first { it.id == id }
    }

    private fun refill() {
        queue.clear()
        queue.addAll(catalog.map { it.id }.shuffled(random))
    }
}
```

`engine/OrientationPolicy.kt`:
```kotlin
package com.neal.suping.engine

/** 屏幕宽高比 → 优先画幅集合。0.75 为折叠外屏与展开内屏的分界。 */
object OrientationPolicy {
    fun preferredFor(widthPx: Int, heightPx: Int): Set<Wallpaper.Orientation> {
        val aspect = widthPx.toFloat() / heightPx.toFloat()
        return if (aspect < 0.75f) {
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)
        } else {
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H)
        }
    }
}
```

- [ ] **Step 4: 运行确认通过**

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```
Expected: `BUILD SUCCESSFUL`,8 个测试全部 PASS。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/neal/suping/engine app/src/test
git commit -m "feat: 洗牌队列选图与屏幕画幅策略(JVM 单测)"
```

---

### Task 4: 槽位序列化(TDD)+ SettingsRepository + spec 微修

**Files:**
- Create: `app/src/main/java/com/neal/suping/engine/DockSlots.kt`
- Create: `app/src/main/java/com/neal/suping/engine/SettingsRepository.kt`
- Test: `app/src/test/java/com/neal/suping/engine/DockSlotsTest.kt`
- Modify: `docs/superpowers/specs/2026-11-14-suping-minimal-launcher-design.md`

- [ ] **Step 1: 写失败测试**

`DockSlotsTest.kt`:
```kotlin
package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class DockSlotsTest {

    @Test
    fun `parse null 给 5 空槽`() {
        assertEquals(List(5) { "" }, DockSlots.parse(null))
    }

    @Test
    fun `parse 不足补空`() {
        assertEquals(listOf("a", "b", "", "", ""), DockSlots.parse("a,b"))
    }

    @Test
    fun `parse 超出截断`() {
        assertEquals(listOf("a", "b", "c", "d", "e"), DockSlots.parse("a,b,c,d,e,f"))
    }

    @Test
    fun `serialize 往返`() {
        val slots = listOf("com.x.y", "", "com.z", "", "")
        assertEquals(slots, DockSlots.parse(DockSlots.serialize(slots)))
    }
}
```

- [ ] **Step 2: 运行确认失败**

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```
Expected: 编译失败 `Unresolved reference: DockSlots`。

- [ ] **Step 3: 写实现**

`engine/DockSlots.kt`:
```kotlin
package com.neal.suping.engine

/** dock 槽位的序列化/反序列化。恒定 5 槽,空槽为空串。 */
object DockSlots {
    const val SIZE = 5

    fun serialize(slots: List<String>): String = slots.joinToString(",")

    fun parse(raw: String?): List<String> {
        val list = raw?.split(",")?.map { it.trim() }.orEmpty()
        return List(SIZE) { i -> list.getOrNull(i).orEmpty() }
    }
}
```

`engine/SettingsRepository.kt`:
```kotlin
package com.neal.suping.engine

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "suping")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DOCK = stringPreferencesKey("dock_slots")
        val QUEUE = stringPreferencesKey("wallpaper_queue")
        val CURRENT_ID = stringPreferencesKey("wallpaper_current_id")
    }

    suspend fun loadDock(): List<String>? =
        context.dataStore.data.first()[Keys.DOCK]?.let { DockSlots.parse(it) }

    suspend fun saveDock(slots: List<String>) {
        context.dataStore.edit { it[Keys.DOCK] = DockSlots.serialize(slots) }
    }

    suspend fun loadQueue(): List<String> =
        context.dataStore.data.first()[Keys.QUEUE]
            ?.split(',')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    suspend fun loadCurrentId(): String? =
        context.dataStore.data.first()[Keys.CURRENT_ID]

    suspend fun saveRotation(remaining: List<String>, currentId: String) {
        context.dataStore.edit {
            it[Keys.QUEUE] = remaining.joinToString(",")
            it[Keys.CURRENT_ID] = currentId
        }
    }
}
```

- [ ] **Step 4: 运行确认通过**

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```
Expected: `BUILD SUCCESSFUL`,全部测试(含 Task 3)PASS。

- [ ] **Step 5: 按本计划开头「规格修订」更新 spec**

编辑 `docs/superpowers/specs/2026-11-14-suping-minimal-launcher-design.md`:
- §4:minSdk 29 → 30;「WindowSizeClass」→「LocalConfiguration 尺寸分级」
- §5.3:「广播接收器随 Activity 生命周期动态注册」→「广播接收器注册于 Application 生命周期,进程存活期间即使素屏不在前台也能换图」
- §7 表:`wallpaper_current`(Int)→ `wallpaper_current_id`(String,画作 id);`wallpaper_queue` 说明改为「剩余队列(逗号分隔 id)」

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: dock 槽位序列化与 DataStore 仓库;spec 三处实现级修订"
```

---

### Task 5: RotationController + 真机锁屏写入探针(go/no-go 关口)

**Files:**
- Create: `app/src/main/java/com/neal/suping/engine/AssetDecoder.kt`
- Create: `app/src/main/java/com/neal/suping/engine/RotationController.kt`
- Create: `app/src/main/java/com/neal/suping/SupingApp.kt`
- Modify: `app/src/main/AndroidManifest.xml`(application 加 `android:name`)
- Modify: `app/src/main/java/com/neal/suping/MainActivity.kt`(临时探针 UI,Task 6 移除)

- [ ] **Step 1: 写 AssetDecoder**

`engine/AssetDecoder.kt`:
```kotlin
package com.neal.suping.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

object AssetDecoder {
    /** 解码 assets/wallpapers/<file>,长边不超过 [targetMaxDim](inSampleSize 降采样)。 */
    fun decode(context: Context, wallpaper: Wallpaper, targetMaxDim: Int): Bitmap? {
        val path = "wallpapers/${wallpaper.file}"
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetMaxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }
}
```

- [ ] **Step 2: 写 RotationController**

`engine/RotationController.kt`:
```kotlin
package com.neal.suping.engine

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Point
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class RotationController(
    private val context: Context,
    private val repo: SettingsRepository,
    private val catalog: List<Wallpaper>,
    private val scope: CoroutineScope,
    private val displaySize: () -> Point
) {
    private val _current = MutableStateFlow<Wallpaper?>(null)
    val current: StateFlow<Wallpaper?> = _current

    private var selector: WallpaperSelector? = null
    private val rotating = AtomicBoolean(false)

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) rotate()
        }
    }

    /** SupingApp.onCreate 调用:恢复持久化状态、首启播种、注册灭屏广播。 */
    fun start() {
        scope.launch {
            val savedQueue = repo.loadQueue()
            val savedId = repo.loadCurrentId()
            val sel = WallpaperSelector(catalog, savedQueue.toMutableList())
            selector = sel
            if (savedId == null) {
                advance(sel) // 首次启动:立即选图并写锁屏,不等第一次灭屏
            } else {
                _current.value = catalog.firstOrNull { it.id == savedId }
            }
        }
        context.registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    /** 换下一张:选图 → 持久化 → 解码 → 写锁屏+系统壁纸。任何失败降级不崩溃。 */
    fun rotate() {
        val sel = selector ?: return
        if (!rotating.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                advance(sel)
            } finally {
                rotating.set(false)
            }
        }
    }

    private suspend fun advance(sel: WallpaperSelector) {
        val size = displaySize()
        val next = sel.next(OrientationPolicy.preferredFor(size.x, size.y))
        _current.value = next
        repo.saveRotation(sel.remaining, next.id)
        val bmp = AssetDecoder.decode(context, next, maxOf(size.x, size.y))
        if (bmp != null) {
            setWallpapers(bmp)
            bmp.recycle()
        }
    }

    private fun setWallpapers(bmp: Bitmap) {
        try {
            val wm = WallpaperManager.getInstance(context)
            wm.setBitmap(
                bmp, null, true,
                WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
            )
        } catch (e: IOException) {
            // OriginOS 拒写或其他 IO 失败:降级为主屏自绘轮换,锁屏保持原状
        }
    }
}
```

- [ ] **Step 3: 写 SupingApp 并接线**

`SupingApp.kt`:
```kotlin
package com.neal.suping

import android.app.Application
import android.graphics.Point
import android.view.WindowManager
import com.neal.suping.engine.RotationController
import com.neal.suping.engine.SettingsRepository
import com.neal.suping.engine.WallpaperCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SupingApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepo: SettingsRepository by lazy { SettingsRepository(this) }

    val rotationController: RotationController by lazy {
        val catalog = assets.open("wallpapers/wallpapers.json").bufferedReader().use {
            WallpaperCatalog.load(it.readText())
        }
        RotationController(
            context = this,
            repo = settingsRepo,
            catalog = catalog,
            scope = appScope,
            displaySize = ::currentDisplayMax
        )
    }

    override fun onCreate() {
        super.onCreate()
        rotationController.start()
    }

    private fun currentDisplayMax(): Point = try {
        val wm = getSystemService(WindowManager::class.java)
        val b = wm.maximumWindowMetrics.bounds
        Point(b.width(), b.height())
    } catch (t: Throwable) {
        Point(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
    }
}
```

`AndroidManifest.xml` 的 `<application>` 标签增加属性:
```xml
android:name=".SupingApp"
```

- [ ] **Step 4: 临时探针 UI**

`MainActivity.kt` 的 `setContent` 替换为(标注 TEMP,Task 6 移除):
```kotlin
setContent {
    val app = applicationContext as SupingApp
    val wallpaper by app.rotationController.current.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF161310)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(wallpaper?.title ?: "未加载", color = Color(0xFFE8E1D4), fontSize = 20.sp)
        Spacer(Modifier.height(16.dp))
        // TEMP 探针:Task 6 移除
        Button(onClick = { app.rotationController.rotate() }) { Text("换一张(测试)") }
    }
}
```

- [ ] **Step 5: 构建、安装、真机探针验证(决定性关口)**

```bash
./gradlew :app:assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.neal.suping/.MainActivity
```
验证流程(锁屏写入 = 整个锁屏需求的 go/no-go):
1. 打开素屏,点「换一张(测试)」→ `adb exec-out screencap -p > /tmp/probe_home.png`,记下当前题名。
2. `adb shell input keyevent KEYCODE_POWER`(灭屏)→ 等 2 秒 → 再按一次(亮屏到锁屏)→ `adb exec-out screencap -p > /tmp/probe_lock.png`(若被安全锁拦截无法截图,请用户肉眼确认)。
3. **Expected**:锁屏壁纸 = 刚选的书画;解锁后素屏主屏显示同一张。
4. 再灭屏/亮屏一次:Expected 又换一张(灭屏广播路径生效)。
5. 若锁屏未变:检查 OriginOS「阅图/锁屏杂志」是否开启(设置 → 锁屏与壁纸),关闭后重试;仍失败则记录到 spec §11,锁屏降级为「仅主屏轮换」,继续后续任务(主屏不受影响)。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat: 灭屏轮换控制器与锁屏壁纸写入(含真机探针验证)"
```

---

### Task 6: 桌面 UI —— 壁纸层、手势退出、移除探针

**Files:**
- Create: `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt`
- Modify: `app/src/main/java/com/neal/suping/MainActivity.kt`(探针 UI → DesktopScreen)

- [ ] **Step 1: 写 DesktopScreen(本任务先不含 dock,dock 在 Task 7)**

`ui/DesktopScreen.kt`:
```kotlin
package com.neal.suping.ui

import android.app.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.neal.suping.SupingApp
import com.neal.suping.engine.AssetDecoder
import com.neal.suping.engine.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DesktopScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as SupingApp
    val wallpaper by app.rotationController.current.collectAsState()

    var showExitDialog by remember { mutableStateOf(false) }
    var totalDrag by remember { mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 80.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF161310))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragEnd = {
                        if (-totalDrag >= thresholdPx) showExitDialog = true
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f }
                ) { _, dy -> totalDrag += dy }
            }
    ) {
        WallpaperLayer(wallpaper = wallpaper, modifier = Modifier.fillMaxSize())
        // Task 7: dock 叠加于此
    }

    if (showExitDialog) {
        ExitConfirmDialog(
            onConfirm = {
                showExitDialog = false
                openHomeSettings(context)
            },
            onDismiss = { showExitDialog = false }
        )
    }
}

@Composable
fun WallpaperLayer(wallpaper: Wallpaper?, modifier: Modifier) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    Crossfade(targetState = wallpaper, animationSpec = tween(900), label = "wallpaper") { wp ->
        val target = with(LocalDensity.current) {
            maxOf(config.screenWidthDp, config.screenHeightDp).dp.toPx().toInt()
        }
        val bitmap by produceState<ImageBitmap?>(null, wp?.id, target) {
            value = wp?.let {
                withContext(Dispatchers.IO) {
                    AssetDecoder.decode(context, it, target)?.asImageBitmap()
                }
            }
        }
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = wp?.title,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        } else {
            Box(modifier = modifier.background(Color(0xFF161310)))
        }
    }
}

@Composable
fun ExitConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("回到系统桌面?") },
        text = { Text("将打开系统默认桌面选择页,选择 OriginOS 桌面即可退出素屏。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("前往") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

fun openHomeSettings(context: Context) {
    val primary = Intent(Settings.ACTION_HOME_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(primary)
    } catch (e: ActivityNotFoundException) {
        val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
        }
    }
}
```

- [ ] **Step 2: MainActivity 换用 DesktopScreen**

`MainActivity.kt` 整体替换为:
```kotlin
package com.neal.suping

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.neal.suping.ui.DesktopScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DesktopScreen() }
    }
}
```

- [ ] **Step 3: 构建安装,验证壁纸与手势**

```bash
./gradlew :app:assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.neal.suping/.MainActivity
adb exec-out screencap -p > /tmp/suping_t6.png
```
Expected: 截图为全屏书画(Read 查看);灭屏亮屏后再回素屏可见换图交叉淡入;在屏上 `adb shell input swipe 540 1800 540 500` 触发上滑 → 出现「回到系统桌面?」对话框(截图确认),点「前往」(input tap)能打开系统默认桌面选择页。

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat: 桌面壁纸层、上滑退出手势与确认对话框"
```

---

### Task 7: dock、应用选择器、默认槽

**Files:**
- Create: `app/src/main/java/com/neal/suping/ui/Resolve.kt`
- Create: `app/src/main/java/com/neal/suping/ui/AppPickerSheet.kt`
- Modify: `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt`(接入 dock 与 picker)

- [ ] **Step 1: 写 Resolve.kt**

`ui/Resolve.kt`:
```kotlin
package com.neal.suping.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore
import android.telecom.TelecomManager
import android.widget.Toast

data class AppEntry(val pkg: String, val label: String)

fun iconFor(context: Context, pkg: String): Drawable? = try {
    context.packageManager.getApplicationIcon(pkg)
} catch (e: PackageManager.NameNotFoundException) {
    null
}

fun queryLaunchable(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .asSequence()
        .mapNotNull { it.activityInfo?.packageName }
        .filter { it != context.packageName }
        .distinct()
        .map { pkg ->
            AppEntry(
                pkg = pkg,
                label = runCatching {
                    pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                }.getOrDefault(pkg)
            )
        }
        .filter { it.label.isNotBlank() }
        .sortedBy { it.label }
        .toList()
}

/** 首启默认槽:电话、相机、微信、设置 + 1 空槽。缺失的置空。 */
fun defaultSlots(context: Context): List<String> {
    val pm = context.packageManager
    fun has(pkg: String) = try {
        pm.getLaunchIntentForPackage(pkg) != null
    } catch (e: Exception) {
        false
    }
    val dialer = try {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    } catch (e: Exception) {
        null
    }?.takeIf { has(it) }
        ?: listOf("com.android.dialer", "com.android.contacts").firstOrNull { has(it) }
    val camera = try {
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).resolveActivity(pm)?.packageName
    } catch (e: Exception) {
        null
    } ?: listOf("com.android.camera2", "com.vivo.camera", "com.android.camera")
        .firstOrNull { has(it) }
    val wechat = "com.tencent.mm".takeIf { has(it) }
    val settings = "com.android.settings".takeIf { has(it) }
    return listOf(dialer ?: "", camera ?: "", wechat ?: "", settings ?: "", "")
}

fun launchAppOrToast(context: Context, pkg: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
    if (intent == null) {
        Toast.makeText(context, "应用已卸载,长按图标可替换", Toast.LENGTH_SHORT).show()
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "无法启动该应用", Toast.LENGTH_SHORT).show()
    }
}
```
(注:若 `Uri` import 未用到会告警,保留列表里删除即可——上面已不需要 `Uri`,实现时不要 import 它。)

- [ ] **Step 2: 写 AppPickerSheet.kt**

`ui/AppPickerSheet.kt`:
```kotlin
package com.neal.suping.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
    showClear: Boolean,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { queryLaunchable(context) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                "选择应用",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (showClear) {
                TextButton(onClick = onClear) { Text("清空此位置") }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(8.dp))
        val list = apps.orEmpty().filter { it.label.contains(query, ignoreCase = true) }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(list, key = { it.pkg }) { entry ->
                ListItem(
                    headlineContent = { Text(entry.label) },
                    leadingContent = {
                        val icon by produceState<Drawable?>(null, entry.pkg) {
                            value = withContext(Dispatchers.IO) { iconFor(context, entry.pkg) }
                        }
                        if (icon != null) {
                            Image(
                                imageVector = androidx.compose.material.icons.Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp)
                            )
                        } else {
                            Box(Modifier.size(36.dp))
                        }
                    },
                    modifier = Modifier.clickable { onPick(entry.pkg) }
                )
            }
        }
    }
}
```
**修正**:上面 `leadingContent` 里的 `Image(imageVector = Icons.Default.Add, ...)` 是占位错误——正确实现:
```kotlin
leadingContent = {
    val icon by produceState<Drawable?>(null, entry.pkg) {
        value = withContext(Dispatchers.IO) { iconFor(context, entry.pkg) }
    }
    if (icon != null) {
        Image(
            bitmap = icon!!.toBitmap().asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(36.dp)
        )
    } else {
        Box(Modifier.size(36.dp))
    }
}
```
以修正版为准写入文件(即 `leadingContent` 用 bitmap 版)。

- [ ] **Step 3: DesktopScreen 接入 dock 与 picker**

在 `ui/DesktopScreen.kt` 中:
1. 新增 import(以编译器为准补漏):
```kotlin
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import com.neal.suping.engine.DockSlots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
```
2. `DesktopScreen()` 中、`WallpaperLayer(...)` 之后追加 dock 相关状态与 UI:
```kotlin
    val repo = app.settingsRepo
    val scope = rememberCoroutineScope()
    var slots by remember { mutableStateOf(List(DockSlots.SIZE) { "" }) }
    var pickerSlot by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val saved = repo.loadDock()
        slots = saved ?: defaultSlots(context).also { repo.saveDock(it) }
    }

    fun updateSlot(index: Int, pkg: String) {
        slots = slots.toMutableList().also { it[index] = pkg }
        scope.launch { repo.saveDock(slots) }
    }
```
3. `Box` 内 `WallpaperLayer` 之后叠加:
```kotlin
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                val compact = LocalConfiguration.current.screenWidthDp < 480
                DockBar(
                    slots = slots,
                    compact = compact,
                    onLaunch = { pkg -> launchAppOrToast(context, pkg) },
                    onLongPressSlot = { i -> pickerSlot = i },
                    onWallpaperLongPress = {
                        val empty = slots.indexOfFirst { it.isEmpty() }
                        if (empty >= 0) pickerSlot = empty
                        else Toast.makeText(context, "位置已满,长按要替换的图标", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
```
4. 文件末尾新增组件:
```kotlin
@Composable
fun DockBar(
    slots: List<String>,
    compact: Boolean,
    onLaunch: (String) -> Unit,
    onLongPressSlot: (Int) -> Unit,
    onWallpaperLongPress: () -> Unit
) {
    val iconSize = if (compact) 56.dp else 64.dp
    val spacing = if (compact) 22.dp else 30.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(max = if (compact) Dp.Unspecified else 560.dp)
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { onWallpaperLongPress() })
            }
    ) {
        slots.forEachIndexed { i, pkg ->
            DockIcon(
                pkg = pkg,
                size = iconSize,
                onClick = { if (pkg.isNotEmpty()) onLaunch(pkg) },
                onLongClick = { onLongPressSlot(i) }
            )
        }
    }
}

@Composable
fun DockIcon(pkg: String, size: Dp, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val drawable by produceState<Drawable?>(null, pkg) {
        value = if (pkg.isEmpty()) null
        else withContext(Dispatchers.IO) { iconFor(context, pkg) }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .pointerInput(pkg) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() }
                )
            }
    ) {
        when {
            pkg.isEmpty() -> DashedAddCircle(size)
            drawable != null -> Image(
                bitmap = drawable!!.toBitmap().asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(size)
            )
            else -> Box(
                Modifier
                    .size(size)
                    .background(Color.DarkGray.copy(alpha = 0.5f), CircleShape)
            )
        }
    }
}

@Composable
fun DashedAddCircle(size: Dp) {
    val tint = Color.White.copy(alpha = 0.85f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
        Canvas(Modifier.size(size)) {
            // 注意:此处 DrawScope.size(Size)会遮蔽 Dp 参数,用 this.size 推导
            val radius = this.size.minDimension / 2 - strokePx
            drawCircle(
                color = tint,
                radius = radius,
                center = Offset(this.size.width / 2, this.size.height / 2),
                style = Stroke(
                    width = strokePx,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            )
        }
        Icon(Icons.Default.Add, contentDescription = "添加应用", tint = tint)
    }
}
```
需要的补充 import(若前面未列):`androidx.compose.ui.graphics.CircleShape`、`androidx.compose.foundation.shape.CircleShape`、`androidx.compose.foundation.Image`、`androidx.compose.ui.layout.ContentScale`、`androidx.compose.foundation.layout.fillMaxSize`。另需补 `produceState`、`Dispatchers`、`withContext`、`Drawable`(如未导入)。
5. `DesktopScreen()` 末尾(`if (showExitDialog)` 之后)追加 picker:
```kotlin
    pickerSlot?.let { slotIdx ->
        AppPickerSheet(
            showClear = slots.getOrNull(slotIdx)?.isNotEmpty() == true,
            onPick = { pkg -> updateSlot(slotIdx, pkg); pickerSlot = null },
            onClear = { updateSlot(slotIdx, ""); pickerSlot = null },
            onDismiss = { pickerSlot = null }
        )
    }
```

- [ ] **Step 4: 构建并单测回归**

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```
Expected: `BUILD SUCCESSFUL`,既有单测全部 PASS。

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: 底部 dock、应用选择器与默认槽位"
```

---

### Task 8: 全链路设备验证 + 交付试用

**Files:** 无新文件(验证与收尾)

- [ ] **Step 1: 安装并设为默认桌面**

```bash
./gradlew :app:assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd package set-home-activity com.neal.suping/.MainActivity \
  || echo "需手动:设置 → 应用 → 默认应用 → 桌面 → 素屏"
adb shell input keyevent KEYCODE_HOME
adb exec-out screencap -p > /tmp/t8_home.png
```
Expected: HOME 键回到素屏;截图见书画 + 底部 dock(默认电话/相机/微信/设置 + 1 空槽 ➕)。

- [ ] **Step 2: 轮换链路**

```bash
for i in 1 2 3; do
  adb shell input keyevent KEYCODE_POWER; sleep 2
  adb shell input keyevent KEYCODE_POWER; sleep 2
done
adb exec-out screencap -p > /tmp/t8_rot.png
md5sum /tmp/t8_home.png /tmp/t8_rot.png
```
Expected: 两次截图 md5 不同(换了图);锁屏亮屏瞬间为书画(肉眼确认)。

- [ ] **Step 3: 折叠/展开适配**

手动折叠 → 展开(或模拟:`adb shell wm size` 不可用于此,实体操作)。每次形态:
```bash
adb exec-out screencap -p > /tmp/t8_fold_X.png
```
Expected: 展开后 dock 图标变大、限宽居中;壁纸方向匹配(展开偏方/横幅)。记录截图供用户查看。

- [ ] **Step 4: 上滑退出与往返**

```bash
adb shell input swipe 540 1800 540 400 300
adb exec-out screencap -p > /tmp/t8_exit.png
```
Expected: 出现确认框(截图确认);「前往」打开系统默认桌面页;选 OriginOS 回系统桌面;再通过设置切回素屏,一切正常。

- [ ] **Step 5: 长按配置与启动**

```bash
adb shell input swipe 540 2200 540 2200 800   # 长按 dock 第 1 个图标
adb exec-out screencap -p > /tmp/t8_picker.png
```
Expected: 弹出应用选择器;搜索并选择一个应用替换;点击 dock 图标能启动对应应用。空槽 ➕ 点击/长按壁纸亦可打开选择器。
(可选,可逆)`adb shell pm hide com.tencent.mm` 验证灰占位 + toast,完成后 `adb shell pm unhide com.tencent.mm` 恢复。

- [ ] **Step 6: 交付用户试用**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
向用户说明:已装好并设为默认桌面;日常用 dock/长按配置;上滑可退回 OriginOS;锁屏若不轮换,检查设置 → 锁屏与壁纸 → 关闭「阅图/锁屏杂志」。请用户上手试用并反馈。

- [ ] **Step 7: 最终 Commit**

```bash
git add -A
git commit -m "chore: 全链路真机验证通过,交付试用"
```
(如有验证中发现的问题修复,分别提交后并入。)

---

## Self-Review 记录

- **Spec 覆盖**:§3/5(轮换+锁屏)→ Task 5;§5.1 资产 → Task 2;§5.2 选图 → Task 3;§6.1/6.3 UI+手势 → Task 6;§6.2 dock+picker → Task 7;§7 数据 → Task 4;§8 错误处理 → 各任务内(decode null / NameNotFoundException / IOException 降级 / 空 picker);§9 测试 → Tasks 3/4 单测 + Task 8 设备清单。无遗漏。
- **占位符**:Task 7 Step 2 中 `leadingContent` 曾写出占位错误,已在同一步骤内给出修正版并注明以修正版为准——这是给执行者的显式指引,非未完成项。
- **类型一致性**:`Wallpaper(id,file,title,orientation)`、`WallpaperSelector(catalog,queue,random).next(preferred)/remaining`、`OrientationPolicy.preferredFor(w,h)`、`DockSlots.SIZE/serialize/parse`、`SettingsRepository.loadDock/saveDock/loadQueue/loadCurrentId/saveRotation`、`RotationController.current/rotate/start`、UI 侧 `AppEntry/pkg/label`、`iconFor/queryLaunchable/defaultSlots/launchAppOrToast` 在各任务间引用一致。

