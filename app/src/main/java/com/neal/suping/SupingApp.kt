package com.neal.suping

import android.app.Application
import android.graphics.Point
import android.view.WindowManager
import com.neal.suping.engine.RotationController
import com.neal.suping.engine.SettingsRepository
import com.neal.suping.engine.WallpaperCatalog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SupingApp : Application() {

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, t ->
                android.util.Log.e("SupingApp", "后台任务失败,已降级", t)
            }
    )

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
