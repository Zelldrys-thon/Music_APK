package com.auralis.music.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
import kotlin.math.log10

/**
 * Captures real-time FFT spectrum data from ExoPlayer's audioSessionId
 * using Android's native android.media.audiofx.Visualizer.
 * Never fabricates fake data when permission or audioSessionId is unavailable.
 */
class AudioVisualizerEngine(private val context: Context) {

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = 0

    private val _bands = MutableStateFlow(FloatArray(BAND_COUNT))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun attach(audioSessionId: Int, isPlaying: Boolean) {
        if (!hasPermission() || audioSessionId == 0) {
            stop()
            return
        }

        if (!isPlaying) {
            visualizer?.enabled = false
            _bands.value = FloatArray(BAND_COUNT)
            return
        }

        if (visualizer != null && attachedSessionId == audioSessionId) {
            if (visualizer?.enabled != true) {
                try {
                    visualizer?.enabled = true
                    _isActive.value = true
                } catch (_: Exception) {
                    stop()
                }
            }
            return
        }

        stop()

        try {
            val vis = Visualizer(audioSessionId).apply {
                val range = Visualizer.getCaptureSizeRange()
                captureSize = range[1].coerceAtMost(1024)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null && fft.size >= 4) {
                                _bands.value = computeBands(fft)
                            }
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(10_000),
                    false,
                    true
                )
                enabled = true
            }
            visualizer = vis
            attachedSessionId = audioSessionId
            _isActive.value = true
        } catch (_: Exception) {
            stop()
        }
    }

    private fun computeBands(fft: ByteArray): FloatArray {
        val result = FloatArray(BAND_COUNT)
        val n = fft.size / 2
        if (n <= 2) return result

        // Group FFT bins into BAND_COUNT bands (focusing on audible 1..n/2 range)
        val usableBins = (n / 2).coerceAtLeast(BAND_COUNT)
        for (band in 0 until BAND_COUNT) {
            val startBin = (band * usableBins) / BAND_COUNT + 1
            val endBin = (((band + 1) * usableBins) / BAND_COUNT + 1).coerceAtMost(n - 1)
            var sumMag = 0f
            var count = 0
            for (k in startBin..endBin) {
                val real = fft[2 * k].toFloat()
                val imag = fft[2 * k + 1].toFloat()
                sumMag += hypot(real, imag)
                count++
            }
            val avgMag = if (count > 0) sumMag / count else 0f
            // Convert magnitude to normalized dB-like 0..1 scale
            val db = if (avgMag > 1f) 20f * log10(avgMag) else 0f
            result[band] = (db / 48f).coerceIn(0f, 1f)
        }
        return result
    }

    fun stop() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
        attachedSessionId = 0
        _isActive.value = false
        _bands.value = FloatArray(BAND_COUNT)
    }

    companion object {
        const val BAND_COUNT = 24
    }
}
