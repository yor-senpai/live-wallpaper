package com.m7wall.livewallpaper.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import com.m7wall.livewallpaper.data.AudioMode
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Feeds normalized 4-band audio spectrum (bass, low-mid, high-mid, overall) into shaders.
 * Gracefully falls back if RECORD_AUDIO permission is missing or OEM restricts Visualizer(0).
 */
class AudioSpectrumProvider(private val context: Context) {

    @Volatile
    private var rawBass = 0f
    @Volatile
    private var rawLowMid = 0f
    @Volatile
    private var rawHighMid = 0f
    @Volatile
    private var rawOverall = 0f

    private var smoothBass = 0f
    private var smoothLowMid = 0f
    private var smoothHighMid = 0f
    private var smoothOverall = 0f

    private var visualizer: Visualizer? = null
    private var activeMode: AudioMode = AudioMode.OFF

    fun start(mode: AudioMode) {
        if (mode == activeMode && (mode != AudioMode.MIC || visualizer != null)) return
        stop()
        activeMode = mode
        if (mode != AudioMode.MIC) return

        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        try {
            val v = Visualizer(0)
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = range[1].coerceAtMost(512)
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        // Unused; FFT capture gives smoother spectrum bands
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (fft == null || fft.size < 16) return
                        processFft(fft)
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true
            )
            v.enabled = true
            visualizer = v
        } catch (_: Exception) {
            releaseVisualizer()
        }
    }

    fun stop() {
        activeMode = AudioMode.OFF
        releaseVisualizer()
        rawBass = 0f
        rawLowMid = 0f
        rawHighMid = 0f
        rawOverall = 0f
    }

    private fun releaseVisualizer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
    }

    private fun processFft(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins < 8) return
        var bass = 0f
        var lowMid = 0f
        var highMid = 0f
        val bassEnd = max(3, bins / 10)
        val lowEnd = max(bassEnd + 2, bins / 3)

        for (i in 1 until bins) {
            val re = fft[i * 2].toFloat()
            val im = fft[i * 2 + 1].toFloat()
            val mag = hypot(re, im) / 128f
            when {
                i < bassEnd -> bass += mag
                i < lowEnd -> lowMid += mag
                else -> highMid += mag
            }
        }
        bass = (bass / bassEnd * 1.9f).coerceIn(0f, 1f)
        lowMid = (lowMid / max(1, lowEnd - bassEnd) * 2.2f).coerceIn(0f, 1f)
        highMid = (highMid / max(1, bins - lowEnd) * 2.8f).coerceIn(0f, 1f)
        val overall = (bass * 0.5f + lowMid * 0.3f + highMid * 0.2f).coerceIn(0f, 1f)

        rawBass = bass
        rawLowMid = lowMid
        rawHighMid = highMid
        rawOverall = overall
    }

    fun sample(timeSec: Float, out: FloatArray) {
        val targetBass: Float
        val targetLow: Float
        val targetHigh: Float
        val targetAll: Float

        when (activeMode) {
            AudioMode.OFF -> {
                targetBass = 0f; targetLow = 0f; targetHigh = 0f; targetAll = 0f
            }
            AudioMode.DEMO -> {
                val beat = max(0f, sin(timeSec * 3.8f))
                targetBass = (beat * beat) * 0.72f
                targetLow = (0.5f + 0.5f * sin(timeSec * 2.3f)) * 0.45f
                targetHigh = (0.5f + 0.5f * sin(timeSec * 5.7f + 1.1f)) * 0.38f
                targetAll = (targetBass * 0.5f + targetLow * 0.3f + targetHigh * 0.2f)
            }
            AudioMode.MIC -> {
                targetBass = rawBass
                targetLow = rawLowMid
                targetHigh = rawHighMid
                targetAll = rawOverall
            }
        }

        // Fast attack, smooth decay
        smoothBass += (targetBass - smoothBass) * if (targetBass > smoothBass) 0.45f else 0.14f
        smoothLowMid += (targetLow - smoothLowMid) * if (targetLow > smoothLowMid) 0.38f else 0.12f
        smoothHighMid += (targetHigh - smoothHighMid) * if (targetHigh > smoothHighMid) 0.38f else 0.12f
        smoothOverall += (targetAll - smoothOverall) * if (targetAll > smoothOverall) 0.40f else 0.12f

        out[0] = smoothBass
        out[1] = smoothLowMid
        out[2] = smoothHighMid
        out[3] = smoothOverall
    }
}
