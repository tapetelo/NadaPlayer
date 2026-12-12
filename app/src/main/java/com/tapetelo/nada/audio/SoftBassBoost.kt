package com.tapetelo.nada.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Custom soft ("empuk") bass boost.
 *
 * The device `android.media.audiofx.BassBoost` effect only exposes a
 * strength value: the frequencies it lifts and its character are up to
 * the phone, and on many devices it sounds hard or boomy rather than
 * warm. So Nada Player does its own bass lift in the ExoPlayer audio
 * chain: a gentle RBJ low-shelf biquad around [SHELF_FREQ_HZ] with a
 * soft Q, driven by the same "Bass boost" slider and saved settings
 * as before (strength 0..1000).
 *
 * [SoftBass] holds the target gain; [SoftBassBoostProcessor] (plugged
 * into the audio sink before the visualizer tee, so the visualizer and
 * vinyl glow reflect the boosted bass) ramps towards it smoothly.
 *
 * Test-branch fix (fix/soft-bass-boost): v1.3.7 wrote filtered samples
 * with absolute ByteBuffer puts, which never advance the buffer
 * position, so flip() produced zero-length output and playback went
 * silent whenever the boost was on. Output is now written
 * sequentially, and any unexpected format/state falls back to a
 * verbatim pass-through copy — this processor must never emit an
 * empty buffer for non-empty input.
 */
object SoftBass {

    /** Shelf corner: low enough to feel soft, high enough to be heard. */
    const val SHELF_FREQ_HZ = 100.0

    /** Gentle slope (no resonant bump) for a warm, cushioned lift. */
    const val SHELF_Q = 0.707

    /** Gain at slider maximum. */
    const val MAX_GAIN_DB = 12f

    @Volatile
    var targetGainDb: Float = 0f
        private set

    /**
     * Point the boost at a new target. [strength] is the saved slider
     * value (0..1000); the mapping curve is gentle at the bottom of
     * the slider (500 ≈ +4.2 dB) and reaches [MAX_GAIN_DB] at the top.
     */
    fun setTarget(enabled: Boolean, strength: Int) {
        targetGainDb = if (!enabled) {
            0f
        } else {
            val fraction = strength.coerceIn(0, 1000) / 1000f
            MAX_GAIN_DB * fraction.pow(1.5f)
        }
    }
}

/**
 * Low-shelf biquad [androidx.media3.common.audio.AudioProcessor].
 *
 * - Handles PCM 8/16/32-bit and float, any channel count/sample rate.
 * - Bit-transparent bypass while the boost is off (gain 0): samples
 *   are copied verbatim, only the last two frames are remembered so
 *   the filter state is warm when the boost fades back in.
 * - Gain changes are ramped (coefficients interpolated per frame), so
 *   dragging the slider never clicks or zippers.
 * - A light headroom compensation plus a soft-knee limiter near
 *   full scale keep high gains from distorting without making the
 *   whole track much quieter.
 * - No allocations in the audio path after configuration.
 */
@UnstableApi
class SoftBassBoostProcessor : BaseAudioProcessor() {

    private var sampleRateHz = 44_100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT
    private var bytesPerSample = 2

    // Shelf constants for the current sample rate.
    private var cosW = 0.0
    private var alpha = 0.0

    // Per-channel biquad state.
    private var x1 = DoubleArray(0)
    private var x2 = DoubleArray(0)
    private var y1 = DoubleArray(0)
    private var y2 = DoubleArray(0)

    // Last two input frames per channel, tracked during bypass so the
    // filter can start from a warm state when the gain leaves zero.
    private var prev1 = DoubleArray(0)
    private var prev2 = DoubleArray(0)
    private var bypassed = true

    private var currentGainDb = 0.0
    private var cachedGainDb = Double.NaN
    private val cachedCoeffs = DoubleArray(5) // b0 b1 b2 a1 a2

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        // Anything unexpected (unknown encoding such as 24-bit, bogus
        // sample rate/channel count) returns NOT_SET, which makes this
        // processor inactive: the sink then passes audio through
        // untouched instead of risking silence.
        if (inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount !in 1..8
        ) {
            return AudioFormat.NOT_SET
        }
        bytesPerSample = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return AudioFormat.NOT_SET // e.g. 24-bit: pass through
        }
        sampleRateHz = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        encoding = inputAudioFormat.encoding

        val w0 = 2.0 * PI * SoftBass.SHELF_FREQ_HZ / sampleRateHz
        cosW = cos(w0)
        alpha = sin(w0) / (2.0 * SoftBass.SHELF_Q)

        x1 = DoubleArray(channelCount)
        x2 = DoubleArray(channelCount)
        y1 = DoubleArray(channelCount)
        y2 = DoubleArray(channelCount)
        prev1 = DoubleArray(channelCount)
        prev2 = DoubleArray(channelCount)

        // New stream/format: start at the target gain, no fade-in.
        currentGainDb = SoftBass.targetGainDb.toDouble()
        cachedGainDb = Double.NaN
        bypassed = currentGainDb == 0.0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        val outputBuffer = replaceOutputBuffer(remaining)
        if (remaining == 0) {
            outputBuffer.flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.order(ByteOrder.nativeOrder())
        val inputStart = inputBuffer.position()

        try {
            process(inputBuffer, outputBuffer, remaining)
        } catch (_: Exception) {
            // Defensive: on any unexpected failure, pass the audio
            // through verbatim. Silence is never an acceptable output
            // for non-empty input (that was the v1.3.7 bug).
            outputBuffer.clear()
            val copy = inputBuffer.duplicate()
            copy.position(inputStart)
            copy.limit(inputStart + remaining)
            outputBuffer.put(copy)
        }

        // Final guard: never hand back an empty buffer for non-empty
        // input, whatever happened above.
        if (outputBuffer.position() == 0) {
            val copy = inputBuffer.duplicate()
            copy.position(inputStart)
            copy.limit(inputStart + remaining)
            outputBuffer.put(copy)
        }
        inputBuffer.position(inputStart + remaining)
        outputBuffer.flip()
    }

    /**
     * Filter one buffer into [outputBuffer], writing sequentially so
     * the output position advances with every sample. On return the
     * output position equals the number of bytes written; the caller
     * flips the buffer.
     */
    private fun process(
        inputBuffer: ByteBuffer,
        outputBuffer: ByteBuffer,
        remaining: Int
    ) {
        val frameBytes = bytesPerSample * channelCount
        val frames = remaining / frameBytes
        val targetGainDb = SoftBass.targetGainDb.toDouble()

        if (frames == 0 || (targetGainDb == 0.0 && currentGainDb == 0.0)) {
            // Bit-transparent bypass (or a lone partial frame): copy
            // verbatim, remember the tail for a warm filter start.
            if (frames > 0) rememberTail(inputBuffer, frames)
            val copy = inputBuffer.duplicate()
            copy.limit(copy.position() + remaining)
            outputBuffer.put(copy)
            bypassed = true
            return
        }

        if (bypassed) {
            // Warm start from the samples heard during bypass (at 0 dB
            // the shelf is the identity, so y == x for the tail).
            for (ch in 0 until channelCount) {
                x1[ch] = prev1[ch]
                x2[ch] = prev2[ch]
                y1[ch] = prev1[ch]
                y2[ch] = prev2[ch]
            }
            bypassed = false
        }

        // Ramp the gain towards the target across this buffer.
        val maxDelta = RAMP_DB_PER_SECOND * frames / sampleRateHz
        val endGainDb = currentGainDb +
            (targetGainDb - currentGainDb).coerceIn(-maxDelta, maxDelta)

        val startCoeffs = coeffsFor(currentGainDb)
        val endCoeffs = coeffsFor(endGainDb)
        val startScale = headroomScale(currentGainDb)
        val endScale = headroomScale(endGainDb)
        val ramping = endGainDb != currentGainDb

        var pos = inputBuffer.position()
        for (frame in 0 until frames) {
            val b0: Double
            val b1: Double
            val b2: Double
            val a1: Double
            val a2: Double
            val scale: Double
            if (ramping) {
                val t = (frame + 1).toDouble() / frames
                b0 = lerp(startCoeffs[0], endCoeffs[0], t)
                b1 = lerp(startCoeffs[1], endCoeffs[1], t)
                b2 = lerp(startCoeffs[2], endCoeffs[2], t)
                a1 = lerp(startCoeffs[3], endCoeffs[3], t)
                a2 = lerp(startCoeffs[4], endCoeffs[4], t)
                scale = lerp(startScale, endScale, t)
            } else {
                b0 = startCoeffs[0]
                b1 = startCoeffs[1]
                b2 = startCoeffs[2]
                a1 = startCoeffs[3]
                a2 = startCoeffs[4]
                scale = startScale
            }
            for (ch in 0 until channelCount) {
                val x = readSample(inputBuffer, pos)
                val y = b0 * x + b1 * x1[ch] + b2 * x2[ch] -
                    a1 * y1[ch] - a2 * y2[ch]
                x2[ch] = x1[ch]
                x1[ch] = x
                y2[ch] = y1[ch]
                y1[ch] = y
                // Sequential (relative) write: advances the output
                // position. The v1.3.7 bug was an absolute put here,
                // which left position at 0 and made flip() empty.
                writeSample(outputBuffer, softLimit(y * scale))
                pos += bytesPerSample
            }
        }
        // Any trailing partial frame (should not happen) passes through.
        val inputEnd = inputBuffer.position() + remaining
        if (pos < inputEnd) {
            val tail = inputBuffer.duplicate()
            tail.position(pos)
            tail.limit(inputEnd)
            outputBuffer.put(tail)
        }
        currentGainDb = endGainDb
    }

    override fun onFlush() {
        // Seek / track change: clear the filter memory so no tail of
        // the previous position rings into the new one. The gain (and
        // its ramp) carries over.
        x1.fill(0.0)
        x2.fill(0.0)
        y1.fill(0.0)
        y2.fill(0.0)
        prev1.fill(0.0)
        prev2.fill(0.0)
    }

    override fun onReset() {
        onFlush()
        currentGainDb = 0.0
        cachedGainDb = Double.NaN
        bypassed = true
    }

    // -------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------

    /** RBJ low-shelf coefficients (normalized), cached per gain. */
    private fun coeffsFor(gainDb: Double): DoubleArray {
        if (gainDb == cachedGainDb) return cachedCoeffs
        val a = 10.0.pow(gainDb / 40.0)
        val sqrtA = sqrt(a)
        val b0 = a * ((a + 1) - (a - 1) * cosW + 2 * sqrtA * alpha)
        val b1 = 2 * a * ((a - 1) - (a + 1) * cosW)
        val b2 = a * ((a + 1) - (a - 1) * cosW - 2 * sqrtA * alpha)
        val a0 = (a + 1) + (a - 1) * cosW + 2 * sqrtA * alpha
        val a1 = -2 * ((a - 1) + (a + 1) * cosW)
        val a2 = (a + 1) + (a - 1) * cosW - 2 * sqrtA * alpha
        val coeffs = doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        if (gainDb == currentGainDb || cachedGainDb.isNaN()) {
            coeffs.copyInto(cachedCoeffs)
            cachedGainDb = gainDb
            return cachedCoeffs
        }
        return coeffs
    }

    /**
     * Light overall level compensation so boosted bass peaks keep
     * some headroom: -0.2 dB per dB of shelf gain (max -2.4 dB).
     */
    private fun headroomScale(gainDb: Double): Double =
        10.0.pow(-0.2 * gainDb / 20.0)

    /** Soft knee above 0.9 full scale; identity below it. */
    private fun softLimit(x: Double): Double {
        val ax = abs(x)
        if (ax <= LIMIT_THRESHOLD) return x
        val over = (ax - LIMIT_THRESHOLD) / (1.0 - LIMIT_THRESHOLD)
        return sign(x) * (LIMIT_THRESHOLD +
            (1.0 - LIMIT_THRESHOLD) * tanh(over))
    }

    private fun lerp(from: Double, to: Double, t: Double): Double =
        from + (to - from) * t

    /** Remember the last two frames of a bypassed buffer. */
    private fun rememberTail(inputBuffer: ByteBuffer, frames: Int) {
        if (frames <= 0) return
        val frameBytes = bytesPerSample * channelCount
        val start = inputBuffer.position()
        if (frames >= 2) {
            var pos = start + (frames - 2) * frameBytes
            for (ch in 0 until channelCount) {
                prev2[ch] = readSample(inputBuffer, pos)
                pos += bytesPerSample
            }
            for (ch in 0 until channelCount) {
                prev1[ch] = readSample(inputBuffer, pos)
                pos += bytesPerSample
            }
        } else {
            var pos = start
            for (ch in 0 until channelCount) {
                prev2[ch] = prev1[ch]
                prev1[ch] = readSample(inputBuffer, pos)
                pos += bytesPerSample
            }
        }
    }

    private fun readSample(buffer: ByteBuffer, pos: Int): Double =
        when (encoding) {
            C.ENCODING_PCM_8BIT ->
                ((buffer.get(pos).toInt() and 0xFF) - 128) / 128.0
            C.ENCODING_PCM_16BIT ->
                buffer.getShort(pos).toDouble() / 32768.0
            C.ENCODING_PCM_32BIT ->
                buffer.getInt(pos).toDouble() / 2147483648.0
            else -> // PCM float
                buffer.getFloat(pos).toDouble()
        }

    /**
     * Write one sample at the buffer's current position (relative put,
     * advancing the position). Never use absolute puts for output:
     * they leave position untouched and flip() then yields an empty
     * buffer — the v1.3.7 silent-audio bug.
     */
    private fun writeSample(buffer: ByteBuffer, value: Double) {
        when (encoding) {
            C.ENCODING_PCM_8BIT -> buffer.put(
                ((value * 127.0).roundToInt() + 128).coerceIn(0, 255).toByte()
            )
            C.ENCODING_PCM_16BIT -> buffer.putShort(
                (value * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
            )
            C.ENCODING_PCM_32BIT -> buffer.putInt(
                (value * 2147483647.0).roundToInt()
            )
            else -> buffer.putFloat(value.toFloat())
        }
    }

    private companion object {
        /** Full 12 dB swing in ~250 ms: smooth, never zippery. */
        const val RAMP_DB_PER_SECOND = 48.0
        const val LIMIT_THRESHOLD = 0.9
    }
}
