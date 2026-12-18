package com.m7wall.livewallpaper.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.BatteryManager
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.m7wall.livewallpaper.audio.AudioSpectrumProvider
import com.m7wall.livewallpaper.data.AppSettings
import com.m7wall.livewallpaper.data.AudioMode
import com.m7wall.livewallpaper.data.WallpaperItem
import com.m7wall.livewallpaper.data.WallpaperRepository
import com.m7wall.livewallpaper.data.WallpaperType
import com.m7wall.livewallpaper.render.RenderUniformState
import com.m7wall.livewallpaper.render.ShaderEngine
import com.m7wall.livewallpaper.render.VideoWallpaperPlayer
import com.m7wall.livewallpaper.sensor.TiltProvider

class M7WallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = M7Engine()

    inner class M7Engine : Engine() {

        private val repo = WallpaperRepository(this@M7WallpaperService)
        private val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        private val batteryManager = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        private val tiltProvider = TiltProvider(this@M7WallpaperService)
        private val audioProvider = AudioSpectrumProvider(this@M7WallpaperService)

        private var renderThread: RenderThread? = null
        private var configReceiverRegistered = false

        @Volatile
        private var settings: AppSettings = repo.getSettings()

        @Volatile
        private var activeItem: WallpaperItem = repo.getActiveWallpaper()

        @Volatile
        private var surfaceW = 1

        @Volatile
        private var surfaceH = 1

        @Volatile
        private var touchX = 0.5f

        @Volatile
        private var touchY = 0.5f

        @Volatile
        private var touchDown = false

        @Volatile
        private var touchActive = 0f

        @Volatile
        private var rippleX = 0.5f

        @Volatile
        private var rippleY = 0.5f

        @Volatile
        private var rippleStartSec = -10f

        @Volatile
        private var launcherOffset = 0f

        @Volatile
        private var isVisibleEngine = false

        private val configReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == WallpaperRepository.ACTION_CONFIG_CHANGED) {
                    reloadConfig()
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)

            if (!configReceiverRegistered) {
                val filter = IntentFilter(WallpaperRepository.ACTION_CONFIG_CHANGED)
                ContextCompat.registerReceiver(
                    this@M7WallpaperService,
                    configReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                configReceiverRegistered = true
            }
            reloadConfig()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            stopRenderThread()
            renderThread = RenderThread(holder).also { it.start() }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width.coerceAtLeast(1)
            surfaceH = height.coerceAtLeast(1)
            renderThread?.requestWake()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            tiltProvider.stop()
            audioProvider.stop()
            stopRenderThread()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isVisibleEngine = visible
            if (visible) {
                reloadConfig()
                if (settings.tiltParallax) tiltProvider.start() else tiltProvider.stop()
                if (settings.audioMode != AudioMode.OFF) audioProvider.start(settings.audioMode)
            } else {
                tiltProvider.stop()
                audioProvider.stop()
            }
            renderThread?.setVisible(visible)
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            launcherOffset = (xOffset - 0.5f).coerceIn(-0.5f, 0.5f)
        }

        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            if (!settings.touchInteractive || surfaceW <= 0 || surfaceH <= 0) return

            val nx = (event.x / surfaceW.toFloat()).coerceIn(0f, 1f)
            val ny = (1f - event.y / surfaceH.toFloat()).coerceIn(0f, 1f)
            touchX = nx
            touchY = ny

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchDown = true
                    touchActive = 1f
                    rippleX = nx
                    rippleY = ny
                    rippleStartSec = ShaderEngine.nowSec()
                }
                MotionEvent.ACTION_MOVE -> {
                    touchDown = true
                    touchActive = 1f
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touchDown = false
                }
            }
            renderThread?.requestWake()
        }

        override fun onDestroy() {
            super.onDestroy()
            if (configReceiverRegistered) {
                runCatching { unregisterReceiver(configReceiver) }
                configReceiverRegistered = false
            }
            tiltProvider.stop()
            audioProvider.stop()
            stopRenderThread()
        }

        private fun reloadConfig() {
            val newSettings = repo.getSettings()
            val newItem = repo.getActiveWallpaper()
            settings = newSettings
            activeItem = newItem

            if (isVisibleEngine) {
                if (newSettings.tiltParallax) tiltProvider.start() else tiltProvider.stop()
                if (newSettings.audioMode != AudioMode.OFF) {
                    audioProvider.start(newSettings.audioMode)
                } else {
                    audioProvider.stop()
                }
            }
            renderThread?.markDirty()
        }

        private fun stopRenderThread() {
            renderThread?.let { thread ->
                thread.requestStop()
                try {
                    thread.join(1200)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            renderThread = null
        }

        private fun shouldPauseForBattery(cfg: AppSettings): Boolean {
            if (cfg.pauseOnPowerSave && powerManager?.isPowerSaveMode == true) {
                return true
            }
            if (cfg.pauseOnLowBattery && batteryManager != null) {
                val isCharging = batteryManager.isCharging
                val pct = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (!isCharging && pct in 1..19) {
                    return true
                }
            }
            return false
        }

        private inner class RenderThread(
            private val holder: SurfaceHolder
        ) : Thread("M7WallpaperRender") {

            private val lock = Object()
            @Volatile
            private var running = true
            @Volatile
            private var visible = isVisibleEngine
            @Volatile
            private var dirty = true

            private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
            private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
            private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

            private val shaderEngine = ShaderEngine()
            private val videoPlayer = VideoWallpaperPlayer()

            private var animTime = 0f
            private var lastFrameSec = ShaderEngine.nowSec()
            private var lastBatteryCheckSec = -10f
            private var batteryPaused = false
            private var lastLoadedKey = ""
            private val audioBuf = FloatArray(4)

            fun setVisible(v: Boolean) {
                synchronized(lock) {
                    visible = v
                    if (v) {
                        lastFrameSec = ShaderEngine.nowSec()
                        videoPlayer.resume()
                        lock.notifyAll()
                    } else {
                        videoPlayer.pause()
                    }
                }
            }

            fun markDirty() {
                synchronized(lock) {
                    dirty = true
                    lock.notifyAll()
                }
            }

            fun requestWake() {
                synchronized(lock) {
                    lock.notifyAll()
                }
            }

            fun requestStop() {
                synchronized(lock) {
                    running = false
                    lock.notifyAll()
                }
            }

            override fun run() {
                if (!initEgl()) return
                try {
                    while (running) {
                        synchronized(lock) {
                            while (running && !visible) {
                                try {
                                    lock.wait()
                                } catch (_: InterruptedException) {
                                    return
                                }
                            }
                        }
                        if (!running) break

                        val frameStartNs = System.nanoTime()
                        val now = ShaderEngine.nowSec()
                        val cfg = settings
                        val item = activeItem

                        // Throttle battery / power save checks to once every 3 seconds
                        if (now - lastBatteryCheckSec > 3.0f) {
                            lastBatteryCheckSec = now
                            batteryPaused = shouldPauseForBattery(cfg)
                            if (batteryPaused) {
                                videoPlayer.pause()
                            } else {
                                videoPlayer.resume()
                            }
                        }

                        val key = "${item.id}|${item.source}|${item.type}"
                        if (dirty || key != lastLoadedKey) {
                            dirty = false
                            lastLoadedKey = key
                            loadActiveContent(item, cfg)
                        } else if (item.type == WallpaperType.VIDEO) {
                            videoPlayer.setMuted(cfg.videoMuted)
                        }

                        if (!batteryPaused) {
                            val dt = (now - lastFrameSec).coerceIn(0f, 0.05f)
                            lastFrameSec = now
                            animTime += dt * cfg.speed

                            if (!touchDown && touchActive > 0f) {
                                touchActive = (touchActive - dt * 0.65f).coerceAtLeast(0f)
                            }

                            audioProvider.sample(animTime, audioBuf)

                            if (item.type == WallpaperType.VIDEO && videoPlayer.isPrepared()) {
                                videoPlayer.draw(
                                    surfaceW, surfaceH,
                                    cfg.scaleMode,
                                    cfg.tintR, cfg.tintG, cfg.tintB
                                )
                            } else {
                                if (!shaderEngine.isReady()) {
                                    shaderEngine.loadFallbackShader()
                                }
                                shaderEngine.draw(
                                    RenderUniformState(
                                        width = surfaceW,
                                        height = surfaceH,
                                        timeSec = animTime,
                                        tintR = cfg.tintR,
                                        tintG = cfg.tintG,
                                        tintB = cfg.tintB,
                                        audio = audioBuf,
                                        scaleMode = cfg.scaleMode,
                                        touchX = touchX,
                                        touchY = touchY,
                                        touchPressed = if (touchDown) 1f else 0f,
                                        touchActive = touchActive,
                                        rippleX = rippleX,
                                        rippleY = rippleY,
                                        rippleAge = (now - rippleStartSec).coerceAtLeast(0f),
                                        rippleStrength = cfg.rippleStrength,
                                        tiltX = if (cfg.tiltParallax) tiltProvider.x else 0f,
                                        tiltY = if (cfg.tiltParallax) tiltProvider.y else 0f,
                                        launcherOffset = if (cfg.launcherParallax) launcherOffset else 0f,
                                        interactivity = if (cfg.touchInteractive) 1f else 0f
                                    )
                                )
                            }
                            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                        }

                        val sleepMs = when {
                            batteryPaused -> 600L
                            cfg.fpsCap > 0 -> {
                                val targetNs = 1_000_000_000L / cfg.fpsCap.toLong()
                                val elapsedNs = System.nanoTime() - frameStartNs
                                ((targetNs - elapsedNs) / 1_000_000L).coerceAtLeast(1L)
                            }
                            else -> 4L
                        }
                        synchronized(lock) {
                            if (running && visible && !dirty) {
                                try {
                                    lock.wait(sleepMs)
                                } catch (_: InterruptedException) {
                                    return
                                }
                            }
                        }
                    }
                } finally {
                    videoPlayer.release()
                    shaderEngine.release()
                    releaseEgl()
                }
            }

            private fun loadActiveContent(item: WallpaperItem, cfg: AppSettings) {
                when (item.type) {
                    WallpaperType.SHADER -> {
                        videoPlayer.release()
                        val src = repo.loadShaderSource(item)
                        if (src == null || !shaderEngine.loadShader(src)) {
                            // Never leave user on a broken wallpaper: fall back to built-in shader
                            val safe = runCatching {
                                assets.open("shaders/anime_multiverse.frag").bufferedReader().use { it.readText() }
                            }.getOrNull()
                            if (safe == null || !shaderEngine.loadShader(safe)) {
                                shaderEngine.loadFallbackShader()
                            }
                        }
                    }
                    WallpaperType.VIDEO -> {
                        shaderEngine.release()
                        if (!videoPlayer.prepare(item.source, cfg.videoMuted)) {
                            val safe = runCatching {
                                assets.open("shaders/anime_multiverse.frag").bufferedReader().use { it.readText() }
                            }.getOrNull()
                            if (safe == null || !shaderEngine.loadShader(safe)) {
                                shaderEngine.loadFallbackShader()
                            }
                        }
                    }
                }
            }

            private fun initEgl(): Boolean {
                eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                if (eglDisplay === EGL14.EGL_NO_DISPLAY) return false

                val version = IntArray(2)
                if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

                val configAttribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val numConfigs = IntArray(1)
                if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                    numConfigs[0] <= 0 || configs[0] == null
                ) return false

                val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                eglContext = EGL14.eglCreateContext(
                    eglDisplay,
                    configs[0],
                    EGL14.EGL_NO_CONTEXT,
                    contextAttribs,
                    0
                )
                if (eglContext === EGL14.EGL_NO_CONTEXT) return false

                val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
                eglSurface = EGL14.eglCreateWindowSurface(
                    eglDisplay,
                    configs[0],
                    holder.surface,
                    surfaceAttribs,
                    0
                )
                if (eglSurface === EGL14.EGL_NO_SURFACE) return false

                return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            }

            private fun releaseEgl() {
                if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(
                        eglDisplay,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                    if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, eglSurface)
                        eglSurface = EGL14.EGL_NO_SURFACE
                    }
                    if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                        eglContext = EGL14.EGL_NO_CONTEXT
                    }
                    EGL14.eglTerminate(eglDisplay)
                    eglDisplay = EGL14.EGL_NO_DISPLAY
                }
            }
        }
    }
}
