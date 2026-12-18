package com.eversorhn.laun.ui

import kotlin.math.abs
import kotlin.math.tanh

/**
 * Plays key tones by MIXING them into one continuous stream — fast dialing used to cut the running
 * tone off mid-wave and open a new audio track per key, which crackled. Here every key adds a voice;
 * voices overlap, a stolen voice (more than [MAX_VOICES]) fades out over a few milliseconds, and the
 * sum goes through a soft limiter so overlapping tones never clip. Pure Kotlin: no Android types,
 * so it is unit-tested on the JVM.
 */
internal class ToneMixer(private val rate: Int) {
    private class Voice(val pcm: FloatArray) {
        var pos = 0
        /** Samples left of a forced fade-out, or -1 while playing normally. */
        var fadeLeft = -1
    }

    private val voices = ArrayList<Voice>()
    private val stealFade = (rate * 0.006f).toInt().coerceAtLeast(16)

    val isIdle: Boolean get() = synchronized(voices) { voices.isEmpty() }

    fun add(pcm: FloatArray) = synchronized(voices) {
        // Oldest still-playing voices fade out instead of stopping dead.
        val playing = voices.filter { it.fadeLeft < 0 }
        if (playing.size >= MAX_VOICES) playing.take(playing.size - MAX_VOICES + 1).forEach { it.fadeLeft = stealFade }
        voices += Voice(pcm)
    }

    /** Fills [out] with the next samples (silence when nothing plays). */
    fun render(out: FloatArray) = synchronized(voices) {
        java.util.Arrays.fill(out, 0f)
        val it = voices.iterator()
        while (it.hasNext()) {
            val v = it.next()
            var i = 0
            while (i < out.size && v.pos < v.pcm.size) {
                var s = v.pcm[v.pos] * VOICE_GAIN
                if (v.fadeLeft >= 0) {
                    s *= v.fadeLeft / stealFade.toFloat()
                    v.fadeLeft--
                    if (v.fadeLeft < 0) { v.pos = v.pcm.size; break }
                }
                out[i] += s
                v.pos++; i++
            }
            if (v.pos >= v.pcm.size) it.remove()
        }
        for (i in out.indices) out[i] = softLimit(out[i])
    }

    companion object {
        const val MAX_VOICES = 4
        /** Headroom so two or three overlapping tones stay clean. */
        const val VOICE_GAIN = 0.7f
        /** Linear up to 0.7, then bends smoothly towards ±1 — never a hard clip. */
        fun softLimit(x: Float): Float {
            val a = abs(x)
            if (a <= 0.7f) return x
            val y = 0.7f + 0.3f * tanh((a - 0.7f) / 0.3f)
            return if (x < 0) -y else y
        }
    }
}
