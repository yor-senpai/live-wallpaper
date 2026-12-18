package com.m7wall.livewallpaper.render

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.view.Surface
import com.m7wall.livewallpaper.data.ScaleMode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Renders looping MP4/WebM/MKV video wallpapers onto an OpenGL ES surface
 * using SurfaceTexture + GL_TEXTURE_EXTERNAL_OES with Fill / Fit / Stretch scaling,
 * tint control, and safe pause/resume lifecycle.
 */
class VideoWallpaperPlayer {

    private var program = 0
    private var aPosition = -1
    private var aTexCoord = -1
    private var uTexMatrix = -1
    private var uScale = -1
    private var uTint = -1

    private var textureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null
    private var mediaPlayer: MediaPlayer? = null

    private var videoWidth = 16
    private var videoHeight = 9
    private var prepared = false
    private var frameAvailable = false
    private var currentPath: String? = null
    private var muted = true

    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val frameLock = Any()

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    private val uvBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_UVS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_UVS)
            position(0)
        }

    fun isPrepared(): Boolean = prepared && mediaPlayer != null

    fun prepare(path: String, isMuted: Boolean): Boolean {
        if (!File(path).exists()) return false
        if (currentPath == path && prepared) {
            setMuted(isMuted)
            return true
        }
        release()
        muted = isMuted
        currentPath = path

        if (!initGl()) return false

        return try {
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )

            val st = SurfaceTexture(textureId)
            st.setOnFrameAvailableListener {
                synchronized(frameLock) { frameAvailable = true }
            }
            surfaceTexture = st
            val surf = Surface(st)
            surface = surf

            val mp = MediaPlayer().apply {
                setSurface(surf)
                setDataSource(path)
                isLooping = true
                val vol = if (isMuted) 0f else 1f
                setVolume(vol, vol)
                setOnVideoSizeChangedListener { _, w, h ->
                    if (w > 0 && h > 0) {
                        this@VideoWallpaperPlayer.videoWidth = w
                        this@VideoWallpaperPlayer.videoHeight = h
                    }
                }
                setOnPreparedListener { player ->
                    if (player.videoWidth > 0 && player.videoHeight > 0) {
                        this@VideoWallpaperPlayer.videoWidth = player.videoWidth
                        this@VideoWallpaperPlayer.videoHeight = player.videoHeight
                    }
                    prepared = true
                    runCatching { player.start() }
                }
                setOnErrorListener { _, _, _ ->
                    prepared = false
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            release()
            false
        }
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayer?.setVolume(vol, vol) }
    }

    fun pause() {
        runCatching {
            val mp = mediaPlayer
            if (prepared && mp != null && mp.isPlaying) mp.pause()
        }
    }

    fun resume() {
        runCatching {
            val mp = mediaPlayer
            if (prepared && mp != null && !mp.isPlaying) mp.start()
        }
    }

    fun draw(
        viewWidth: Int,
        viewHeight: Int,
        scaleMode: ScaleMode,
        tintR: Float,
        tintG: Float,
        tintB: Float
    ) {
        if (program == 0 || viewWidth <= 0 || viewHeight <= 0 || textureId == 0) return

        synchronized(frameLock) {
            if (frameAvailable) {
                runCatching {
                    surfaceTexture?.updateTexImage()
                    surfaceTexture?.getTransformMatrix(texMatrix)
                }
                frameAvailable = false
            }
        }

        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        val vidAspect = videoWidth.toFloat() / videoHeight.toFloat()
        var scaleX = 1f
        var scaleY = 1f
        when (scaleMode) {
            ScaleMode.FILL -> {
                if (vidAspect > viewAspect) {
                    scaleX = vidAspect / viewAspect
                } else {
                    scaleY = viewAspect / vidAspect
                }
            }
            ScaleMode.FIT -> {
                if (vidAspect > viewAspect) {
                    scaleY = viewAspect / vidAspect
                } else {
                    scaleX = vidAspect / viewAspect
                }
            }
            ScaleMode.STRETCH -> {
                scaleX = 1f
                scaleY = 1f
            }
        }

        GLES20.glViewport(0, 0, viewWidth, viewHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0)
        GLES20.glUniform2f(uScale, scaleX, scaleY)
        GLES20.glUniform4f(uTint, tintR, tintG, tintB, 1f)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)

        uvBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aTexCoord)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, uvBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPosition)
        GLES20.glDisableVertexAttribArray(aTexCoord)
    }

    fun release() {
        prepared = false
        currentPath = null
        frameAvailable = false
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { surface?.release() }
        surface = null
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null
        if (textureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }

    private fun initGl(): Boolean {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VIDEO_VERTEX_SHADER)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, VIDEO_FRAGMENT_SHADER)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            return false
        }
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        val ok = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return false
        }
        program = prog
        aPosition = GLES20.glGetAttribLocation(prog, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(prog, "aTexCoord")
        uTexMatrix = GLES20.glGetUniformLocation(prog, "uTexMatrix")
        uScale = GLES20.glGetUniformLocation(prog, "uScale")
        uTint = GLES20.glGetUniformLocation(prog, "uTint")
        return true
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        if (s == 0) return 0
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            GLES20.glDeleteShader(s)
            return 0
        }
        return s
    }

    companion object {
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )

        private val QUAD_UVS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private const val VIDEO_VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform vec2 uScale;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition * uScale, 0.0, 1.0);
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
            }
        """

        private const val VIDEO_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES sTexture;
            uniform vec4 uTint;
            void main() {
                vec3 col = texture2D(sTexture, vTexCoord).rgb * uTint.rgb;
                gl_FragColor = vec4(col, 1.0);
            }
        """
    }
}
