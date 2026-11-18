# 滑动方向翻转与浏览响应解耦 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 左滑=前一张/右滑=下一张;画面更新与持久化走快路径,系统壁纸同步退为防抖后台任务,滑动永不被慢 IO 卡住。

**Architecture:** `DesktopScreen` 两处手势→`browse(step)` 的符号映射翻转;`RotationController.browse` 重构——快路径只做内存推进+`saveCurrentId`(ms 级,独立 `browsing` 闸门),锁屏写入改为 500ms 防抖可取消任务,`setWallpapers` 统一经 `Mutex` 串行;灭屏 `rotate()`/`advance()` 语义不变。

**Tech Stack:** Kotlin、Jetpack Compose(指针手势)、DataStore Preferences、kotlinx.coroutines(Mutex/Job/delay)、androidTest(compose-ui-test)。

**Spec:** `docs/superpowers/specs/2026-11-18-swipe-direction-and-browse-responsiveness-design.md`

**环境要点:**
- 真机 vivo X Fold5(V2436A)经 adb 直连;gradle 用 `./gradlew --no-daemon`(无全局 gradle)。
- 折叠态应用在外屏(物理 id `…0004`),展开态在内屏(`…0003`);截屏前用 `adb shell dumpsys display | grep -E 'mPhysicalDisplayId|mState'` 找 `mState=ON` 的那块,否则截到熄屏残影。
- androidTest 跑 debug 构建(调试浮层仅 debug 存在,测试依赖其文本)。

---

### Task 1: 测试可观测性——debug 浮层加画面 id + 暴露目录序

**Files:**
- Modify: `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt:361`(调试浮层文本)
- Modify: `app/src/main/java/com/neal/suping/engine/RotationController.kt`(加只读属性)

- [ ] **Step 1: RotationController 暴露目录序 id**

在 `RotationController.kt` 的 `catalogSize` 属性旁添加:

```kotlin
    /** 目录序 id 只读视图(调试/测试断言方向用)。 */
    val catalogIds: List<String> = catalog.map { it.id }
```

- [ ] **Step 2: 调试浮层加当前画面 id**

`DesktopScreen.kt` 调试浮层(约 361 行,`if (com.neal.suping.BuildConfig.DEBUG)` 块内)的 `text` 前缀加 `id=`:

```kotlin
            text = "id=${wallpaper?.id ?: "-"} total=${app.rotationController.catalogSize} z=${"%.3f".format(zr)} zcover=${"%.3f".format(zCover)} off=${renderOffset.x.toInt()},${renderOffset.y.toInt()} img=${imgDims.width}x${imgDims.height} canvas=${canvasSize.width}x${canvasSize.height}",
```

(前缀加在开头,不破坏 `PanBoundaryTest.readZ` 的 `z=([0-9.]+)` 与 `onAllNodesWithText("z=", substring=true)` 匹配。)

- [ ] **Step 3: 编译验证**

Run: `./gradlew :app:assembleDebug --no-daemon`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/neal/suping/engine/RotationController.kt app/src/main/java/com/neal/suping/ui/DesktopScreen.kt
git commit -m "chore: 调试浮层加当前画面id,RotationController暴露目录序(测试可观测性)"
```

---

### Task 2: 失败测试 BrowseDirectionTest

**Files:**
- Create: `app/src/androidTest/java/com/neal/suping/BrowseDirectionTest.kt`

- [ ] **Step 1: 写测试(此刻应全红)**

```kotlin
package com.neal.suping

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * 滑动方向与响应性回归(spec 2026-11-18 §5.1):
 * 左滑=目录序前一张,右滑=下一张;第二滑不被上一滑的慢壁纸同步卡住。
 */
class BrowseDirectionTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun readId(): String {
        val node = rule.onAllNodesWithText("id=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        return Regex("id=([^ ]+)").find(txt)!!.groupValues[1]
    }

    private fun catalogIds(): List<String> =
        (rule.activity.application as SupingApp).rotationController.catalogIds

    /** 等 id 稳定(覆盖启动恢复/灭屏轮换收尾),超时返回当前值。 */
    private fun waitStableId(timeoutMs: Long = 8000): String {
        var last = readId()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(400)
            val cur = readId()
            if (cur == last) return cur
            last = cur
        }
        return last
    }

    /** 左滑=前一张,右滑=下一张(右滑后应回到基准画)。 */
    @Test
    fun swipeLeftShowsPreviousSwipeRightShowsNext() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)
        assertEquals("基准画应在目录内", true, baseIdx >= 0)

        rule.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.8f, height * 0.5f), end = Offset(width * 0.2f, height * 0.5f), durationMillis = 300)
        }
        Thread.sleep(1000)
        assertEquals("左滑应为前一张", ids[(baseIdx - 1).mod(ids.size)], waitStableId())

        rule.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.2f, height * 0.5f), end = Offset(width * 0.8f, height * 0.5f), durationMillis = 300)
        }
        Thread.sleep(1000)
        assertEquals("右滑应回到基准画", base, waitStableId())
    }

    /** 响应性回归:连滑两张,第二滑不被第一滑的慢同步(实测>3s)卡住。 */
    @Test
    fun secondSwipeNotBlockedBySlowSync() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)

        repeat(2) {
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.2f, height * 0.5f), end = Offset(width * 0.8f, height * 0.5f), durationMillis = 250)
            }
        }
        Thread.sleep(1500)
        assertEquals("两次右滑应即时落到下一张的下一张", ids[(baseIdx + 2).mod(ids.size)], readId())
    }
}
```

- [ ] **Step 2: 连真机跑,确认两用例均 FAIL**

Run: `./gradlew :app:connectedDebugAndroidTest --no-daemon -Pandroid.testInstrumentationRunnerArguments.class=com.neal.suping.BrowseDirectionTest`
Expected: FAIL——三个用例均以断言失败变红:`swipeLeftShowsPreviousSwipeRightShowsNext` 断言「左滑应为前一张」(现状左滑=下一张);`secondSwipeNotBlockedBySlowSync` 断言 +2(第二滑被慢同步吞);`zoomedEdgeDragLeftGoesBackward` 断言净方向后退(现状为前进)。

若因设备未连接失败,先 `adb devices` 确认,再重跑。

- [ ] **Step 3: Commit(红测试)**

```bash
git add app/src/androidTest/java/com/neal/suping/BrowseDirectionTest.kt
git commit -m "test: 滑动方向与响应性失败测试(左=前一张/右=下一张;连滑不被慢同步卡住)"
```

---

### Task 3: 修2——方向翻转

**Files:**
- Modify: `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt:283-285`(放大态顶边翻页)
- Modify: `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt:289-292`(常态滑动结算)

- [ ] **Step 1: 翻转常态滑动映射**

`DesktopScreen.kt` 松手结算处,把

```kotlin
                                } else if (totalX <= -thresholdPx) {
                                    app.rotationController.browse(+1)
                                } else if (totalX >= thresholdPx) {
                                    app.rotationController.browse(-1)
                                }
```

改为

```kotlin
                                } else if (totalX <= -thresholdPx) {
                                    app.rotationController.browse(-1) // 左滑=前一幅
                                } else if (totalX >= thresholdPx) {
                                    app.rotationController.browse(+1) // 右滑=下一幅
                                }
```

- [ ] **Step 2: 同向翻转放大态顶边翻页**

同文件 `panned` 分支,把

```kotlin
                                // 顶边后继续横向拉:方向与常规换图一致(左拉=下一幅)
                                if (overX <= -thresholdPx) app.rotationController.browse(+1)
                                else if (overX >= thresholdPx) app.rotationController.browse(-1)
```

改为

```kotlin
                                // 顶边后继续横向拉:方向与常规换图一致(左拉=前一幅,右拉=下一幅)
                                if (overX <= -thresholdPx) app.rotationController.browse(-1)
                                else if (overX >= thresholdPx) app.rotationController.browse(+1)
```

- [ ] **Step 3: 跑方向用例,首断言应转绿**

Run: `./gradlew :app:connectedDebugAndroidTest --no-daemon -Pandroid.testInstrumentationRunnerArguments.class=com.neal.suping.BrowseDirectionTest#swipeLeftShowsPreviousSwipeRightShowsNext`
Expected: 「左滑应为前一张」断言通过(方向已翻对)。**第二断言「右滑应回到基准画」此刻允许仍红**——旧的响应缺陷(第二滑被慢壁纸写入卡住 >3s)是 Task 4 的范围,若 2s 判稳窗内慢同步未结束就会假红;全绿以 Task 4 Step 4 为准。`secondSwipeNotBlockedBySlowSync` 与 `zoomedEdgeDragLeftGoesBackward` 的红绿同理不作为本任务验收条件(方向已由首断言+放大态断言锁定)。

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/neal/suping/ui/DesktopScreen.kt
git commit -m "feat: 滑动方向翻转——左滑前一张/右滑下一张(常态+放大态顶边翻页同向)"
```

---

### Task 4: 修3——浏览快路径与壁纸同步解耦

**Files:**
- Modify: `app/src/main/java/com/neal/suping/engine/RotationController.kt:58-107`(browse/drainBrowse 区域)及 import

- [ ] **Step 1: 加 import**

文件头 import 区补充:

```kotlin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
```

- [ ] **Step 2: 重写 browse 区域**

将现有 `browse`/`drainBrowse`(含注释与 `pendingBrowse` 声明,约 71-107 行)整体替换为:

```kotlin
    /** 手动浏览:按目录序前进/后退 [step] 步(循环)。快路径只做内存推进+currentId 持久化
     *  (ms 级);系统壁纸同步走防抖后台任务——画面更新永不被解码/壁纸写入(实测可 >3s)卡住。 */
    private val pendingBrowse = java.util.concurrent.atomic.AtomicInteger(0)
    private val browsing = java.util.concurrent.atomic.AtomicBoolean(false)
    private var lockSyncJob: Job? = null

    fun browse(step: Int) {
        pendingBrowse.addAndGet(step)
        drainBrowse()
    }

    private fun drainBrowse() {
        if (!browsing.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                while (true) {
                    val step = pendingBrowse.getAndSet(0)
                    if (step == 0) break
                    val cur = _current.value ?: break
                    val idx = catalog.indexOfFirst { it.id == cur.id }
                    if (idx < 0) break
                    val next = catalog[(idx + step).mod(catalog.size)]
                    _current.value = next
                    repo.saveCurrentId(next.id)
                    scheduleLockSync(next)
                }
            } finally {
                browsing.set(false)
                if (pendingBrowse.get() != 0) drainBrowse()
            }
        }
    }

    /** 系统/锁屏壁纸同步:停手 ~500ms 防抖写一次;新滑动取消重排。
     *  与灭屏轮换的写入经 [wallpaperMutex] 串行,后写者胜。 */
    private fun scheduleLockSync(wp: Wallpaper) {
        lockSyncJob?.cancel()
        lockSyncJob = scope.launch(Dispatchers.IO) {
            delay(500)
            val size = displaySize()
            val bmp = AssetDecoder.decode(context, wp, maxOf(size.x, size.y)) ?: return@launch
            writeWallpapers(bmp)
            bmp.recycle()
        }
    }
```

并在 `rotating` 声明旁(`private val rotating = AtomicBoolean(false)` 之后)加:

```kotlin
    private val wallpaperMutex = Mutex()

    private suspend fun writeWallpapers(bmp: Bitmap) {
        wallpaperMutex.withLock { setWallpapers(bmp) }
    }
```

`rotating` 的注释改为「灭屏轮换并发闸门(防灭屏风暴重复推进队列)」——它不再被 browse 共用。

- [ ] **Step 3: advance() 的壁纸写入过互斥闸**

`advance()` 尾部,把

```kotlin
        if (bmp != null) {
            setWallpapers(bmp)
            bmp.recycle()
        }
```

改为

```kotlin
        if (bmp != null) {
            writeWallpapers(bmp)
            bmp.recycle()
        }
```

(`rotate()`/`start()`/`advance()` 其余逻辑不动——灭屏轮换语义保持,spec §2 决策。)

- [ ] **Step 4: 跑两个方向/响应用例,应全绿**

Run: `./gradlew :app:connectedDebugAndroidTest --no-daemon -Pandroid.testInstrumentationRunnerArguments.class=com.neal.suping.BrowseDirectionTest`
Expected: 两个用例均 PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/neal/suping/engine/RotationController.kt
git commit -m "feat: 浏览快路径与壁纸同步解耦——画面更新毫秒级落地,锁屏写入500ms防抖可取消,系统壁纸写入Mutex串行"
```

---

### Task 5: 全量回归 + spec 修订

**Files:**
- Modify: `docs/superpowers/specs/2026-11-18-swipe-direction-and-browse-responsiveness-design.md` §5.1

- [ ] **Step 1: 全量仪器测试(含既有缩放/边界用例)**

Run: `./gradlew :app:connectedDebugAndroidTest --no-daemon`
Expected: 全部 PASS。`PanBoundaryTest` 无需改动——其顶边翻页用例只断言 z 复位,不校验方向(已核对源码 133-137 行)。

- [ ] **Step 2: JVM 单测全量**

Run: `./gradlew :app:testDebugUnitTest --no-daemon`
Expected: 全部 PASS(WallpaperSelector/DockSlots/OrientationPolicy 等不受影响)

- [ ] **Step 3: 修订 spec §5.1 的过头表述**

把

```markdown
3. 既有 `PanBoundaryTest.singleFingerPanAndEdgeBrowse` 顶边翻页用例随方向翻转同步修正断言方向。
```

改为

```markdown
3. 既有 `PanBoundaryTest.singleFingerPanAndEdgeBrowse` 顶边翻页用例只断言 z 复位、不校验方向,无需改动,随全量回归保持绿。
```

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/specs/2026-11-18-swipe-direction-and-browse-responsiveness-design.md
git commit -m "docs: spec修订——PanBoundaryTest不校验方向无需改动(与源码对齐)"
```

---

### Task 6: 真机脚本回归(spec §5.2)

前置:真机连接(`adb devices` 可见 V2436A),先装 debug 包:
`adb install -r app/build/outputs/apk/debug/app-debug.apk`

用 `adb shell dumpsys display | grep -E 'mPhysicalDisplayId|mState'` 确定 `mState=ON` 的物理屏 id,下称 `$DISP`。截图存 `/tmp/suping-verify/`。

- [ ] **Step 1: 右滑→左滑回到原画且无迟滞**

```bash
mkdir -p /tmp/suping-verify && cd /tmp/suping-verify
adb shell am force-stop com.neal.suping && sleep 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell am start -n com.neal.suping/.MainActivity && sleep 6
adb exec-out screencap -d $DISP -p > v1-base.png
adb shell input swipe <20%宽> <50%高> <80%宽> <50%高> 300   # 右滑
sleep 2 && adb exec-out screencap -d $DISP -p > v2-right.png
adb shell input swipe <80%宽> <50%高> <20%宽> <50%高> 300   # 左滑
sleep 1.5 && adb exec-out screencap -d $DISP -p > v3-left.png
python3 -c "
from PIL import Image
def d(f,g):
    a=Image.open(f).convert('L').resize((117,275)); b=Image.open(g).convert('L').resize((117,275))
    pa,pb=list(a.getdata()),list(b.getdata())
    return round(sum(abs(u-v) for u,v in zip(pa,pb))/len(pa),2)
print('base vs right(应变大):', d('v1-base.png','v2-right.png'))
print('base vs left(应≈0):', d('v1-base.png','v3-left.png'))
"
```

Expected: 第一行 >30(换了画);第二行 <5(1.5s 内回到原画——旧代码此处 >3s 不动)。
坐标按当前屏分辨率换算成像素(折叠外屏 1172x2748:20%宽≈234、80%宽≈938、50%高≈1374;展开内屏 2200x2480:440/1760/1240)。

- [ ] **Step 2: 快速连滑不丢步**

```bash
adb shell input swipe <80%宽> <50%高> <20%宽> <50%高> 250; sleep 0.4
adb shell input swipe <80%宽> <50%高> <20%宽> <50%高> 250; sleep 0.4
adb shell input swipe <80%宽> <50%高> <20%宽> <50%高> 250
sleep 2 && adb exec-out screencap -d $DISP -p > v4-triple.png
```

Expected: `v4-triple.png` 与 `v1-base.png` 差异大、与 `v2-right.png` 不同(连滑三张各不同,无长时间无响应;肉眼核对是目录序隔三张的三幅不同画)。

- [ ] **Step 3: force-stop 重启恢复**

```bash
adb shell am force-stop com.neal.suping && sleep 2
adb shell am start -n com.neal.suping/.MainActivity && sleep 7
adb exec-out screencap -d $DISP -p > v5-restart.png
```

Expected: `v5-restart.png` ≈ `v4-triple.png`(恢复杀前画面;差异应 <5)。

- [ ] **Step 4: 灭屏轮换保持(现状)**

```bash
adb shell input keyevent KEYCODE_SLEEP && sleep 3
adb shell input keyevent KEYCODE_WAKEUP && sleep 2
adb exec-out screencap -d $DISP -p > v6-after-lock.png
```

Expected: `v6-after-lock.png` 与 `v5-restart.png` 差异大(灭屏换了桌面画——特性保持)。

- [ ] **Step 5: 汇报结果**

四步数值全部符合预期后,在任务清单勾选并在总结中列出各对比值。

---

### Task 7: 构建 release 交付

- [ ] **Step 1: 构建 release**

Run: `./gradlew :app:assembleRelease --no-daemon`
Expected: BUILD SUCCESSFUL,产物 `app/build/outputs/apk/release/app-release.apk`

- [ ] **Step 2: 安装到真机(release 无调试浮层)**

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am force-stop com.neal.suping
adb shell am start -n com.neal.suping/.MainActivity
```

Expected: 应用正常启动显示画面(用户侧最终体验版)。

- [ ] **Step 3: Commit(如有遗留改动)并汇报**

```bash
git status --short   # 应为空;有则按内容提交
```
