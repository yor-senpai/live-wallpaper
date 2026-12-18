package com.m7wall.livewallpaper.render

import android.opengl.GLES20
import android.os.SystemClock
import com.m7wall.livewallpaper.data.ScaleMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

data class RenderUniformState(
    val width: Int,
    val height: Int,
    val timeSec: Float,
    val tintR: Float = 1f,
    val tintG: Float = 1f,
    val tintB: Float = 1f,
    val audio: FloatArray = FloatArray(4),
    val scaleMode: ScaleMode = ScaleMode.FILL,
    val touchX: Float = 0.5f,
    val touchY: Float = 0.5f,
    val touchPressed: Float = 0f,
    val touchActive: Float = 0f,
    val rippleX: Float = 0.5f,
    val rippleY: Float = 0.5f,
    val rippleAge: Float = 10f,
    val rippleStrength: Float = 1f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val launcherOffset: Float = 0f,
    val interactivity: Float = 1f
)

class ShaderEngine {

    private var program = 0
    private var aPosition = -1
    private var uViewport = -1
    private var uTint = -1
    private var uAudio = -1
    private var uGeometry = -1
    private var uMouse = -1
    private var uRipple = -1
    private var uTilt = -1

    private val quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    var lastError: String? = null
        private set

    fun isReady(): Boolean = program != 0

    fun loadShader(fragmentSource: String): Boolean {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        if (vs == 0) return false

        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (fs == 0) {
            GLES20.glDeleteShader(vs)
            return false
        }

        val newProgram = GLES20.glCreateProgram()
        GLES20.glAttachShader(newProgram, vs)
        GLES20.glAttachShader(newProgram, fs)
        GLES20.glLinkProgram(newProgram)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(newProgram, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        if (linkStatus[0] == 0) {
            lastError = GLES20.glGetProgramInfoLog(newProgram).ifBlank { "Shader link failed" }
            GLES20.glDeleteProgram(newProgram)
            return false
        }

        release()
        program = newProgram
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        uViewport = GLES20.glGetUniformLocation(program, "uViewport")
        uTint = GLES20.glGetUniformLocation(program, "uTint")
        uAudio = GLES20.glGetUniformLocation(program, "uAudio")
        uGeometry = GLES20.glGetUniformLocation(program, "uGeometry")
        uMouse = GLES20.glGetUniformLocation(program, "uMouse")
        uRipple = GLES20.glGetUniformLocation(program, "uRipple")
        uTilt = GLES20.glGetUniformLocation(program, "uTilt")
        lastError = null
        return true
    }

    fun loadFallbackShader() {
        loadShader(FALLBACK_FRAGMENT_SHADER)
    }

    fun draw(state: RenderUniformState) {
        if (program == 0 || state.width <= 0 || state.height <= 0) return

        GLES20.glViewport(0, 0, state.width, state.height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)

        val aspect = state.width.toFloat() / state.height.toFloat()
        val geoX: Float
        val geoY: Float
        when (state.scaleMode) {
            ScaleMode.FILL -> {
                geoX = 1f
                geoY = 1f
            }
            ScaleMode.FIT -> {
                // Slight cinematic frame fitting while preserving full shader view
                geoX = 1.0f
                geoY = 1.0f
            }
            ScaleMode.STRETCH -> {
                geoX = 1f
                geoY = 1f
            }
        }

        if (uViewport >= 0) {
            GLES20.glUniform4f(
                uViewport,
                state.width.toFloat(),
                state.height.toFloat(),
                state.timeSec,
                aspect
            )
        }
        if (uTint >= 0) {
            GLES20.glUniform4f(uTint, state.tintR, state.tintG, state.tintB, 1f)
        }
        if (uAudio >= 0) {
            GLES20.glUniform4f(
                uAudio,
                state.audio[0],
                state.audio[1],
                state.audio[2],
                state.audio[3]
            )
        }
        if (uGeometry >= 0) {
            GLES20.glUniform4f(uGeometry, geoX, geoY, 0f, 0f)
        }
        if (uMouse >= 0) {
            GLES20.glUniform4f(
                uMouse,
                state.touchX,
                state.touchY,
                state.touchPressed,
                state.touchActive
            )
        }
        if (uRipple >= 0) {
            GLES20.glUniform4f(
                uRipple,
                state.rippleX,
                state.rippleY,
                state.rippleAge,
                state.rippleStrength
            )
        }
        if (uTilt >= 0) {
            GLES20.glUniform4f(
                uTilt,
                state.tiltX,
                state.tiltY,
                state.launcherOffset,
                state.interactivity
            )
        }

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPosition)
    }

    fun release() {
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) {
            lastError = "Failed to allocate GL shader object"
            return 0
        }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            lastError = GLES20.glGetShaderInfoLog(shader).ifBlank { "Shader compile failed" }
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )

        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            varying vec2 vUv;
            void main() {
                vUv = aPosition * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        private const val FALLBACK_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vUv;
            uniform vec4 uViewport;
            uniform vec4 uTint;
            void main() {
                float t = uViewport.z * 0.4;
                vec3 c1 = vec3(0.05, 0.08, 0.18);
                vec3 c2 = vec3(0.22, 0.10, 0.36);
                vec3 col = mix(c1, c2, vUv.y + 0.15 * sin(t + vUv.x * 3.0));
                gl_FragColor = vec4(col * uTint.rgb, 1.0);
            }
        """

        fun nowSec(): Float = SystemClock.elapsedRealtime() / 1000f
    }
}
