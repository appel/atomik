package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ClockSoundCue {
    TICK,
    TOCK,
    FIVE_SECONDS_LEFT,
    MINUTE_MARK
}

/**
 * Pure mapping of a second within the minute (0..59) to its minimal acoustic cue:
 * - :00 => gentle resolved minute chime-tock
 * - :55 => soft warm two-note "5 seconds left" cue
 * - :05, :10, ..., :50 => deeper warm tock every 5 seconds
 * - all other seconds => crisp soft tick
 */
fun soundCueForSecond(secondOfMinute: Int): ClockSoundCue {
    val sec = ((secondOfMinute % 60) + 60) % 60
    return when {
        sec == 0 -> ClockSoundCue.MINUTE_MARK
        sec == 55 -> ClockSoundCue.FIVE_SECONDS_LEFT
        sec % 5 == 0 -> ClockSoundCue.TOCK
        else -> ClockSoundCue.TICK
    }
}

/**
 * Ultra-minimal, zero-permission acoustic clock cue synthesizer using pre-baked PCM AudioTracks.
 *
 * All waveforms use smooth raised-cosine (Hann) attacks and natural exponential decay so cues
 * sound organic, understated, and free of harsh digital clicks.
 */
class ClockTickSynthesizer {

    private val tracks: Map<ClockSoundCue, AudioTrack?> = mapOf(
        ClockSoundCue.TICK to createStaticTrack(synthesizeTick()),
        ClockSoundCue.TOCK to createStaticTrack(synthesizeTock()),
        ClockSoundCue.FIVE_SECONDS_LEFT to createStaticTrack(synthesizeFiveSecondsLeftCue()),
        ClockSoundCue.MINUTE_MARK to createStaticTrack(synthesizeMinuteMarkCue())
    )

    @Volatile
    private var released = false

    fun playForSecond(secondOfMinute: Int) {
        if (released) return
        val cue = soundCueForSecond(secondOfMinute)
        val track = tracks[cue] ?: return
        try {
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.reloadStaticData()
            track.play()
        } catch (_: IllegalStateException) {
            // Ignore transient audio focus or teardown races.
        }
    }

    fun release() {
        released = true
        tracks.values.forEach { track ->
            try {
                if (track?.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track?.release()
            } catch (_: Exception) {
                // Safe cleanup.
            }
        }
    }

    private fun createStaticTrack(pcm: ShortArray): AudioTrack? {
        return try {
            val bufferBytes = pcm.size * 2
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
                .apply {
                    write(pcm, 0, pcm.size)
                }
        } catch (_: Exception) {
            null
        }
    }

    // Soft, muted woody tick (~20 ms)
    private fun synthesizeTick(): ShortArray {
        val durationSec = 0.022
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val attackSec = 0.0014
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = smoothEnvelope(t, attackSec, decayTau = 0.0038, durationSec = durationSec)
            val wave = sin(2.0 * PI * 1240.0 * t) * 0.65 +
                sin(2.0 * PI * 2480.0 * t) * 0.22 +
                sin(2.0 * PI * 620.0 * t) * 0.18
            out[i] = toPcmSample(wave * env * 0.22)
        }
        return out
    }

    // Deeper, warmer resonant tock every 5 seconds (~32 ms)
    private fun synthesizeTock(): ShortArray {
        val durationSec = 0.034
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val attackSec = 0.0018
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = smoothEnvelope(t, attackSec, decayTau = 0.0068, durationSec = durationSec)
            val wave = sin(2.0 * PI * 740.0 * t) * 0.62 +
                sin(2.0 * PI * 370.0 * t) * 0.34 +
                sin(2.0 * PI * 1480.0 * t) * 0.16
            out[i] = toPcmSample(wave * env * 0.32)
        }
        return out
    }

    // Minimal, pleasant two-note ascending soft wooden chime at :55 ("5 seconds left")
    private fun synthesizeFiveSecondsLeftCue(): ShortArray {
        val durationSec = 0.135
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val secondNoteStart = 0.052
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var sample = 0.0

            // Note 1: warm E5 (659.25 Hz)
            if (t < 0.068) {
                val env1 = smoothEnvelope(t, attackSec = 0.0025, decayTau = 0.015, durationSec = 0.068)
                sample += (sin(2.0 * PI * 659.25 * t) * 0.8 + sin(2.0 * PI * 1318.5 * t) * 0.2) * env1 * 0.26
            }

            // Note 2: gentle B5 (987.77 Hz)
            val t2 = t - secondNoteStart
            if (t2 >= 0.0) {
                val rem = durationSec - secondNoteStart
                val env2 = smoothEnvelope(t2, attackSec = 0.0025, decayTau = 0.020, durationSec = rem)
                sample += (sin(2.0 * PI * 987.77 * t2) * 0.82 + sin(2.0 * PI * 1975.5 * t2) * 0.15) * env2 * 0.24
            }

            out[i] = toPcmSample(sample)
        }
        return out
    }

    // Calm, resolved warm single harmonic cue at :00 (top of the minute)
    private fun synthesizeMinuteMarkCue(): ShortArray {
        val durationSec = 0.120
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = smoothEnvelope(t, attackSec = 0.0025, decayTau = 0.028, durationSec = durationSec)
            val wave = sin(2.0 * PI * 880.0 * t) * 0.62 +
                sin(2.0 * PI * 440.0 * t) * 0.28 +
                sin(2.0 * PI * 1318.5 * t) * 0.18
            out[i] = toPcmSample(wave * env * 0.30)
        }
        return out
    }

    private fun smoothEnvelope(
        t: Double,
        attackSec: Double,
        decayTau: Double,
        durationSec: Double
    ): Double {
        val attack = if (t < attackSec) {
            0.5 * (1.0 - cos(PI * t / attackSec))
        } else {
            1.0
        }
        val decay = exp(-t / decayTau)
        val tailStart = durationSec - 0.004
        val release = if (t > tailStart && durationSec > tailStart) {
            val frac = ((t - tailStart) / (durationSec - tailStart)).coerceIn(0.0, 1.0)
            0.5 * (1.0 + cos(PI * frac))
        } else {
            1.0
        }
        return attack * decay * release
    }

    private fun toPcmSample(normalized: Double): Short {
        return (normalized.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).roundToInt().toShort()
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
    }
}
