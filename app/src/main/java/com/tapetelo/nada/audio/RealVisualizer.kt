package com.tapetelo.nada.audio

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time visualizer fed by the actual audio signal.
 *
 * [sink] is plugged into ExoPlayer's audio chain through a
 * [TeeAudioProcessor] (see PlaybackService): every PCM buffer that is
 * about to be played is copied here without changing the sound. The
 * copy happens on the playback thread and only appends mono samples
 * to a small ring buffer; all analysis runs on a background thread:
 *
 *   mono downmix -> Hann window -> 2048-point FFT -> 28 logarithmic
 *   bands (60 Hz .. 12 kHz) -> dB normalization -> attack/decay
 *   smoothing -> [bands] at ~30 Hz.
 *
 * No RECORD_AUDIO permission and no android.media.audiofx.Visualizer
 * are involved: the samples come from our own player.
 */
@UnstableApi
object VisualizerTap {

    const val BAND_COUNT = 28

    private const val FFT_SIZE = 2048
    private const val RING_SIZE = 16384
    private const val MIN_FREQ_HZ = 60f
    private const val MAX_FREQ_HZ = 12_000f
    private const val DB_FLOOR = -55f

    private val _bands = MutableStateFlow(FloatArray(BAND_COUNT))
    /** Smoothed band levels, 0..1, low frequencies first. */
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    private val _bassLevel = MutableStateFlow(0f)
    /** Heavily smoothed low-band level (0..1) for the vinyl glow pulse. */
    val bassLevel: StateFlow<Float> = _bassLevel.asStateFlow()

    private val _active = MutableStateFlow(false)
    /** True once real samples have been received from the player. */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    // --- state shared with the playback thread (guarded by [lock]) ---
    private val lock = Any()
    private val ring = FloatArray(RING_SIZE)
    private var ringWrite = 0
    private var totalWritten = 0L

    @Volatile private var sampleRateHz = 44_100
    @Volatile private var channelCount = 2
    @Volatile private var encoding = C.ENCODING_PCM_16BIT

    private var analysisThread: Thread? = null

    val sink: TeeAudioProcessor.AudioBufferSink =
        object : TeeAudioProcessor.AudioBufferSink {
            override fun onConfigure(sampleRateHz: Int, channelCount: Int, encoding: Int) {
                this@VisualizerTap.sampleRateHz = sampleRateHz
                this@VisualizerTap.channelCount = channelCount
                this@VisualizerTap.encoding = encoding
                synchronized(lock) {
                    ringWrite = 0
                    totalWritten = 0L
                }
                ensureAnalysisThread()
            }

            override fun handleBuffer(buffer: ByteBuffer) {
                appendMonoSamples(buffer)
            }

            override fun flush() {
                synchronized(lock) {
                    ringWrite = 0
                    totalWritten = 0L
                }
            }
        }

    /** Downmix one PCM buffer to mono floats and append to the ring. */
    private fun appendMonoSamples(buffer: ByteBuffer) {
        val channels = channelCount.coerceAtLeast(1)
        val src = buffer.duplicate().order(ByteOrder.nativeOrder())
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return // unsupported encoding (e.g. 24-bit): stay idle
        }
        val frameBytes = bytesPerSample * channels
        val frames = src.remaining() / frameBytes
        if (frames <= 0) return

        synchronized(lock) {
            var pos = src.position()
            repeat(frames) {
                var sum = 0f
                repeat(channels) {
                    sum += when (encoding) {
                        C.ENCODING_PCM_8BIT ->
                            ((src.get(pos).toInt() and 0xFF) - 128) / 128f
                        C.ENCODING_PCM_16BIT ->
                            src.getShort(pos).toFloat() / 32768f
                        C.ENCODING_PCM_32BIT ->
                            src.getInt(pos).toFloat() / 2147483648f
                        else -> // PCM float
                            src.getFloat(pos).coerceIn(-1f, 1f)
                    }
                    pos += bytesPerSample
                }
                ring[ringWrite] = sum / channels
                ringWrite = (ringWrite + 1) % RING_SIZE
                totalWritten++
            }
        }
        if (!_active.value) _active.value = true
    }

    private fun ensureAnalysisThread() {
        if (analysisThread?.isAlive == true) return
        analysisThread = Thread({ analysisLoop() }, "NadaVisualizer").apply {
            isDaemon = true
            start()
        }
    }

    private fun analysisLoop() {
        val window = FloatArray(FFT_SIZE) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
        }
        val samples = FloatArray(FFT_SIZE)
        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)
        val magnitudes = FloatArray(FFT_SIZE / 2)
        val smoothed = FloatArray(BAND_COUNT)
        var bassSmoothed = 0f
        var lastSeenTotal = -1L
        var idleCycles = 0
        var bandEdgesRate = 0
        var bandEdges = IntArray(BAND_COUNT + 1)

        while (true) {
            try {
                Thread.sleep(33L)
            } catch (_: InterruptedException) {
                return
            }

            val rate = sampleRateHz
            if (rate != bandEdgesRate) {
                bandEdges = computeBandEdges(rate)
                bandEdgesRate = rate
            }

            val total = synchronized(lock) { totalWritten }
            if (total == lastSeenTotal) {
                // No new audio (paused / buffering): decay to idle.
                idleCycles++
                if (idleCycles >= 4) {
                    var changed = false
                    for (i in smoothed.indices) {
                        if (smoothed[i] > 0.001f) {
                            smoothed[i] *= 0.82f
                            changed = true
                        }
                    }
                    if (bassSmoothed > 0.001f) {
                        bassSmoothed *= 0.85f
                        changed = true
                    }
                    if (changed) publish(smoothed, bassSmoothed)
                }
                continue
            }
            lastSeenTotal = total
            idleCycles = 0

            // Snapshot the most recent FFT_SIZE samples.
            synchronized(lock) {
                val available = minOf(totalWritten, FFT_SIZE.toLong()).toInt()
                val pad = FFT_SIZE - available
                for (i in 0 until pad) samples[i] = 0f
                var idx = (ringWrite - available + RING_SIZE) % RING_SIZE
                for (i in pad until FFT_SIZE) {
                    samples[i] = ring[idx]
                    idx = (idx + 1) % RING_SIZE
                }
            }

            for (i in 0 until FFT_SIZE) {
                real[i] = samples[i] * window[i]
                imag[i] = 0f
            }
            fft(real, imag)

            // Hann-windowed sine of amplitude A peaks near A * N / 4.
            val scale = 4f / FFT_SIZE
            for (bin in magnitudes.indices) {
                magnitudes[bin] =
                    sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) * scale
            }

            for (band in 0 until BAND_COUNT) {
                val from = bandEdges[band]
                val to = max(from + 1, bandEdges[band + 1])
                var peak = 0f
                for (bin in from until minOf(to, magnitudes.size)) {
                    if (magnitudes[bin] > peak) peak = magnitudes[bin]
                }
                val db = 20f * log10(peak + 1e-6f)
                var level = ((db - DB_FLOOR) / -DB_FLOOR).coerceIn(0f, 1f)
                level = level.pow(0.85f)
                val current = smoothed[band]
                smoothed[band] = if (level > current) {
                    current + (level - current) * 0.55f // fast attack
                } else {
                    current + (level - current) * 0.16f // slow decay
                }
            }

            var bassSum = 0f
            for (i in 0 until 4) bassSum += smoothed[i]
            val bassTarget = bassSum / 4f
            bassSmoothed = if (bassTarget > bassSmoothed) {
                bassSmoothed + (bassTarget - bassSmoothed) * 0.35f
            } else {
                bassSmoothed + (bassTarget - bassSmoothed) * 0.10f
            }

            publish(smoothed, bassSmoothed)
        }
    }

    private fun publish(smoothed: FloatArray, bass: Float) {
        _bands.value = smoothed.copyOf()
        _bassLevel.value = bass.coerceIn(0f, 1f)
    }

    /** Log-spaced FFT bin edges for [BAND_COUNT] bands. */
    private fun computeBandEdges(sampleRateHz: Int): IntArray {
        val nyquist = sampleRateHz / 2f
        val maxFreq = minOf(MAX_FREQ_HZ, nyquist * 0.95f)
        val edges = IntArray(BAND_COUNT + 1)
        val ratio = (maxFreq / MIN_FREQ_HZ).toDouble()
        for (i in 0..BAND_COUNT) {
            val freq = MIN_FREQ_HZ * ratio.pow(i.toDouble() / BAND_COUNT)
            val bin = (freq * FFT_SIZE / sampleRateHz).toInt()
            edges[i] = bin.coerceIn(1, FFT_SIZE / 2 - 1)
        }
        for (i in 1..BAND_COUNT) {
            if (edges[i] <= edges[i - 1]) edges[i] = edges[i - 1] + 1
        }
        return edges
    }

    /** In-place iterative radix-2 FFT. */
    private fun fft(real: FloatArray, imag: FloatArray) {
        val n = real.size
        // Bit-reversal permutation.
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val wReal = cos(angle).toFloat()
            val wImag = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var curReal = 1f
                var curImag = 0f
                val half = length / 2
                for (k in 0 until half) {
                    val uReal = real[i + k]
                    val uImag = imag[i + k]
                    val vReal = real[i + k + half] * curReal - imag[i + k + half] * curImag
                    val vImag = real[i + k + half] * curImag + imag[i + k + half] * curReal
                    real[i + k] = uReal + vReal
                    imag[i + k] = uImag + vImag
                    real[i + k + half] = uReal - vReal
                    imag[i + k + half] = uImag - vImag
                    val nextReal = curReal * wReal - curImag * wImag
                    curImag = curReal * wImag + curImag * wReal
                    curReal = nextReal
                }
                i += length
            }
            length = length shl 1
        }
    }
}
