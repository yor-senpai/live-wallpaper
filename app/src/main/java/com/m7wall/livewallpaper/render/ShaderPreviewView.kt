package com.m7wall.livewallpaper.render

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import com.m7wall.livewallpaper.audio.AudioSpectrumProvider
import com.m7wall.livewallpaper.data.AppSettings
import com.m7wall.livewallpaper.data.AudioMode
import com.m7wall.livewallpaper.data.WallpaperItem
import com.m7wall.livewallpaper.data.WallpaperRepository
import com.m7wall.livewallpaper.data.WallpaperType
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Interactive GLSurfaceView used inside PreviewActivity & Customize tab
 * to preview both shaders and video wallpapers with live touch ripples,
 * tint, speed, scale mode, and optional audio reactivity.
 */
class ShaderPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private val repo = WallpaperRepository(context)
    private val shaderEngine = ShaderEngine()
    private val videoPlayer = VideoWallpaperPlayer()
    private val audioProvider = AudioSpectrumProvider(context)

    @Volatile
    private var currentItem: WallpaperItem? = null

    @Volatile
    private var settings: AppSettings = repo.getSettings()

    @Volatile
    private var pendingReload = true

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

    private var viewW = 1
    private var viewH = 1
    private var animTime = 0f
    private var lastFrameSec = ShaderEngine.nowSec()
    private val audioBuf = FloatArray(4)

    var onShaderError: ((String) -> Unit)? = null

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(PreviewRenderer())
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setWallpaper(item: WallpaperItem) {
        currentItem = item
        pendingReload = true
    }

    fun updateSettings(newSettings: AppSettings) {
        settings = newSettings
        videoPlayer.setMuted(newSettings.videoMuted)
        if (newSettings.audioMode != AudioMode.OFF) {
            audioProvider.start(newSettings.audioMode)
        } else {
            audioProvider.stop()
        }
    }

    fun startAudioIfNeeded() {
        val mode = settings.audioMode
        if (mode != AudioMode.OFF) audioProvider.start(mode)
    }

    fun stopResources() {
        audioProvider.stop()
        queueEvent {
            videoPlayer.release()
            shaderEngine.release()
        }
    }

    override fun onPause() {
        super.onPause()
        audioProvider.stop()
        videoPlayer.pause()
    }

    override fun onResume() {
        super.onResume()
        startAudioIfNeeded()
        videoPlayer.resume()
        lastFrameSec = ShaderEngine.nowSec()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!settings.touchInteractive || width <= 0 || height <= 0) {
            return super.onTouchEvent(event)
        }
        val nx = (event.x / width.toFloat()).coerceIn(0f, 1f)
        val ny = (1f - event.y / height.toFloat()).coerceIn(0f, 1f)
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
        return true
    }

    private inner class PreviewRenderer : Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            pendingReload = true
            lastFrameSec = ShaderEngine.nowSec()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewW = width.coerceAtLeast(1)
            viewH = height.coerceAtLeast(1)
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = ShaderEngine.nowSec()
            val dt = (now - lastFrameSec).coerceIn(0f, 0.05f)
            lastFrameSec = now

            val item = currentItem ?: repo.getActiveWallpaper().also { currentItem = it }
            val cfg = settings

            if (pendingReload) {
                pendingReload = false
                when (item.type) {
                    WallpaperType.SHADER -> {
                        videoPlayer.release()
                        val src = repo.loadShaderSource(item)
                        if (src == null || !shaderEngine.loadShader(src)) {
                            val err = shaderEngine.lastError ?: "Failed to load shader"
                            post { onShaderError?.invoke(err) }
                            shaderEngine.loadFallbackShader()
                        }
                    }
                    WallpaperType.VIDEO -> {
                        shaderEngine.release()
                        if (!videoPlayer.prepare(item.source, cfg.videoMuted)) {
                            post { onShaderError?.invoke("Failed to play video file.") }
                            shaderEngine.loadFallbackShader()
                        }
                    }
                }
            }

            if (!touchDown && touchActive > 0f) {
                touchActive = (touchActive - dt * 0.65f).coerceAtLeast(0f)
            }

            animTime += dt * cfg.speed
            audioProvider.sample(animTime, audioBuf)

            if (item.type == WallpaperType.VIDEO && videoPlayer.isPrepared()) {
                videoPlayer.draw(viewW, viewH, cfg.scaleMode, cfg.tintR, cfg.tintG, cfg.tintB)
            } else {
                if (!shaderEngine.isReady()) shaderEngine.loadFallbackShader()
                shaderEngine.draw(
                    RenderUniformState(
                        width = viewW,
                        height = viewH,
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
                        tiltX = 0f,
                        tiltY = 0f,
                        launcherOffset = 0f,
                        interactivity = if (cfg.touchInteractive) 1f else 0f
                    )
                )
            }
        }
    }
}
