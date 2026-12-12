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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    /** 合并目录总数(内置+外置包),调试浮层显示。 */
    val catalogSize: Int get() = catalog.size

    /** 目录序 id 只读视图(调试/测试断言方向用)。 */
    val catalogIds: List<String> = catalog.map { it.id }

    @Volatile
    private var selector: WallpaperSelector? = null
    private val rotating = AtomicBoolean(false) // 灭屏轮换并发闸门(防灭屏风暴重复推进队列)
    private val wallpaperMutex = Mutex() // setWallpapers 互斥:浏览防抖与灭屏轮换的写串行,后写者胜

    private suspend fun writeWallpapers(bmp: Bitmap) {
        wallpaperMutex.withLock { setWallpapers(bmp) }
    }

    /** 熄屏轮换节流,双闸:
     *  1) 布防去重——vivo 一次物理熄屏可连发多次 ACTION_SCREEN_OFF(熄屏/AOD/doze),
     *     亮屏(SCREEN_ON)重新布防,熄屏仅首次推进,暗期内的重复广播全部忽略;
     *  2) 观看时长——亮屏持续 ≥3s 才算「看过」,防 AOD/抬手亮屏高频翻动把桌面推走。
     *  合起来:每个真实亮暗循环恰好后退一张,右滑一步即回灭屏前画面。 */
    private val screenArmed = java.util.concurrent.atomic.AtomicBoolean(true)
    @Volatile
    private var screenOnAtMs = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val viewed = android.os.SystemClock.elapsedRealtime() - screenOnAtMs >= 3000
                    if (screenArmed.compareAndSet(true, false) && viewed) rotate()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenArmed.set(true)
                    screenOnAtMs = android.os.SystemClock.elapsedRealtime()
                }
            }
        }
    }

    /** SupingApp.onCreate 调用:恢复持久化状态、首启播种、注册灭屏广播。 */
    fun start() {
        scope.launch {
            val savedId = repo.loadCurrentId()
            val restored = savedId?.let { id -> catalog.firstOrNull { it.id == id } }
            if (restored != null) {
                _current.value = restored
            } else {
                seedInitial() // 首次启动或持久化画作已不存在:队列随机播种
            }
        }
        context.registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        )
    }

    /** 灭屏轮换:目录序退一张(2026-12-12 修订)——右滑一步即回灭屏前画面。 */
    fun rotate() {
        browse(-1)
    }

    /** 首启播种:洗牌队列随机取一张(画幅优先),经并发闸门选图并写锁屏。 */
    private fun seedInitial() {
        if (!rotating.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                val sel = WallpaperSelector(catalog, repo.loadQueue().toMutableList())
                selector = sel
                advance(sel)
            } finally {
                rotating.set(false)
            }
        }
    }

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

    /** 系统/锁屏壁纸同步:停手 ~500ms 防抖写一次;新滑动取消重排。 */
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

    private suspend fun advance(sel: WallpaperSelector) {
        val size = displaySize()
        val preferred = OrientationPolicy.preferredFor(size.x, size.y)
        val maxDim = maxOf(size.x, size.y)
        var next = sel.next(preferred)
        var bmp = AssetDecoder.decode(context, next, maxDim)
        var attempts = 1
        // 单张解码失败:静默跳过取下一张(有限次数,防全部损坏时死循环)
        while (bmp == null && attempts < catalog.size) {
            next = sel.next(preferred)
            bmp = AssetDecoder.decode(context, next, maxDim)
            attempts++
        }
        _current.value = next
        repo.saveRotation(sel.remaining, next.id)
        if (bmp != null) {
            writeWallpapers(bmp)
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
