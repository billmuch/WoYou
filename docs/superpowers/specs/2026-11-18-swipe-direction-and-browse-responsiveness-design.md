# 滑动方向翻转与浏览响应解耦 设计文档

日期:2026-11-18
状态:已与用户确认方向(灭屏轮换保持现状;仅做修2、修3)

## 1. 背景:真机诊断

用户报告两个问题,真机(vivo X Fold5,折叠态外屏 + 展开态内屏)实测定位出三个缺陷:

| # | 缺陷 | 机制 | 体感 |
|---|------|------|------|
| 1 | 灭屏轮换覆盖桌面画面 | `ACTION_SCREEN_OFF` → `rotate()` 连桌面 `_current`/currentId 一起换 | 「重启后不是我的那张」 |
| 2 | 滑动方向与预期相反 | `DesktopScreen` 左滑→`browse(+1)`(下一张)、右滑→`browse(-1)`(上一张) | 「左滑应该倒着走」 |
| 3 | 滑动偶发失灵/抵消 | 画面更新被 `rotating` 闸门串行在「3400px 解码+`setWallpapers`(实测可 >3s)」之后;`pendingBrowse` 净值累加,右滑+左滑同窗到达时净步数 0,纹丝不动 | 「右滑再左滑没反应」 |

已验证的事实:
- force-stop 杀进程后重启,恢复正常(11-before-kill == 12-after-restart)——基础持久化链路可用。
- 锁屏/解锁一次(进程未死),桌面画被灭屏轮换换掉(碧桃图→手卷)。
- 右滑换图后 3s 内截屏,左滑无任何效果;约 2 分钟后画面却「迟到」变为左滑应到的画——证明滑动未丢,是被慢 IO 卡住。
- 空闲后首次滑动 1s 内生效——卡顿仅发生在上一次滑动的锁屏写入仍在跑时。

## 2. 决策记录

- **灭屏轮换保持现状**:熄屏时桌面画面与锁屏壁纸一起换(用户明确选择)。
- **修订(2026-11-18 深夜,用户反馈「左滑6次才回」)**:队列随机跳距离太远,灭屏轮换改为**目录序 +1**(与右滑同向),并加双闸节流——布防去重(vivo 一次熄屏连发多次 SCREEN_OFF)+ 亮屏≥3s 观看门槛(防 AOD 翻动漂移)。效果:灭屏恰好前进一张,左滑一步即回。
- **修订(2026-12-12,用户反馈「屏保自动切换应相当于往右滑」)**:灭屏轮换方向由目录序 +1 改为 **-1**。术语澄清:用户口中「往左/往右滑」按相册通用习惯(左滑=下一张、右滑=前一张),与应用内翻转后的手势语义(§3:左滑=前一张)相反——故「改成往右滑」= 目录序退一张。效果:每个真实亮暗循环恰好**后退**一张,亮屏后**右滑一步**即回灭屏前画面。双闸节流、防抖同步、快路径、`browse` 负数回绕均不变;滑动方向语义(§3)不变。
- 需求「记住退出时画面」由此满足:修3 保证每次画面变化**立即**持久化 currentId,重启恢复链路已可用;灭屏后被轮换掉的画即为「退出时的画面」。
- 仅实施修2(方向翻转)与修3(响应解耦)。诊断缺陷 1 不修(是特性而非 bug)。

## 3. 修2:滑动方向翻转

**语义**:手指左滑 = 目录序前一张(`browse(-1)`);右滑 = 下一张(`browse(+1)`)。

改动点(均在 `DesktopScreen.kt`,纯映射翻转,无结构变化):

1. 常态滑动结算(~L289-292):
   - `totalX <= -thresholdPx`(左滑)→ `browse(-1)`
   - `totalX >= thresholdPx`(右滑)→ `browse(+1)`
2. 放大态顶边横拉翻页(~L283-285),与常态同向:
   - `overX <= -thresholdPx`(左拉)→ `browse(-1)`
   - `overX >= thresholdPx`(右拉)→ `browse(+1)`
3. 同步更新两处注释(「左拉=下一幅」→「左拉=前一幅」等)。

上滑退出手势、双击复位、单击纯净模式均不动。

## 4. 修3:浏览响应与慢 IO 解耦

**原则**:画面状态(`_current`)与 currentId 持久化走快路径,永不等解码/系统壁纸写入;系统壁纸同步退化为防抖后台任务。

### 4.1 RotationController.browse 重构

```
fun browse(step: Int)            // 不变:pendingBrowse.addAndGet(step); drainBrowse()
drainBrowse():
  轻闸门 browsing(CAS)只串行化内存推进 + DataStore 写(ms 级)
  循环:{ 取累积 step → 按 catalog 序推进 _current → saveCurrentId → scheduleLockSync(next) }
  无解码、无 setWallpapers 在循环内
scheduleLockSync(wp):
  取消上一个防抖任务;新任务 delay(500ms) 后:
  解码(显示尺寸)→ setWallpapers → recycle
```

- 净值累加保留(快速连滑只落最终画)。因处理即时,「右滑+左滑」同窗到达时净步数为 0,画面保持原画——与物理翻页体感一致;旧代码的病根是数秒级无响应后丢失,不是净值本身。
- DataStore 写保留在快路径:满足「画面一变即记录」,被杀最多丢毫秒级窗口,可接受。

### 4.2 闸门与并发

- 原 `rotating` 闸门改为**只保护 `setWallpapers` 调用**(系统壁纸写入互斥),`_current` 更新永不过闸。
- 灭屏 `rotate()`/`advance()` 语义不变(队列推进+锁屏画幅优先+解码失败跳过+`_current`+`saveRotation`),其 `setWallpapers` 过同一互斥闸。
- 防抖任务与灭屏轮换并发(理论上仅熄屏瞬间):由该互斥闸串行化,后写者胜,无崩溃路径。
- 防抖任务被杀中断:桌面画已持久化;锁屏壁纸略旧,由下次灭屏轮换或滑动同步自愈。

### 4.3 debug 浮层与测试可观测性

`DesktopScreen` 调试浮层(仅 debug 构建)增加当前画面 id:`id=<wallpaper.id>`,与现有 `total=/z=/zcover=` 并列。`RotationController` 暴露只读 `catalogIds: List<String>`(目录序),供 androidTest 计算期望的前/后一张。

## 5. 测试

### 5.1 androidTest(新增 `BrowseDirectionTest`,沿用 PanBoundaryTest 模式)

1. **方向**:读浮层 `id=` → 左滑 → 断言 id == 目录序前一张;右滑 → 下一张。
2. **响应性/无抵消回归**:读 id → 右滑后立即(<300ms)左滑 → ~1s 内断言回到原画(旧代码此时纹丝不动,浮层 id 不变,可区分)。
3. 既有 `PanBoundaryTest.singleFingerPanAndEdgeBrowse` 顶边翻页用例只断言 z 复位、不校验方向,无需改动。

### 5.2 真机脚本回归(交付前手动/adb)

1. 右滑→左滑,回到原画且无明显迟滞。
2. 快速连续左滑 N 张,终画为目录序 -N,无丢步、无长时间无响应。
3. force-stop → 重启,恢复杀前画面。
4. 熄屏→亮屏,桌面按灭屏轮换换新画(现状保持)。

## 6. 不变量

- 数据格式不变(DataStore 键 `wallpaper_queue`/`wallpaper_current_id`/`dock_slots`)。
- 灭屏轮换、洗牌队列、画幅优先、解码失败跳过、锁屏降级写等既有行为全部保持。
- 用户可见画面更新的最坏等待 = 快路径(内存 + DataStore ms 级),与解码/壁纸写入耗时无关。

## 7. 涉及文件

- `app/src/main/java/com/neal/suping/ui/DesktopScreen.kt`(修2 两处映射 + 注释;浮层加 id)
- `app/src/main/java/com/neal/suping/engine/RotationController.kt`(修3 browse/drain/防抖/闸门)
- `app/src/androidTest/java/com/neal/suping/BrowseDirectionTest.kt`(新增)
- `app/src/androidTest/java/com/neal/suping/PanBoundaryTest.kt`(顶边翻页断言方向修正)
