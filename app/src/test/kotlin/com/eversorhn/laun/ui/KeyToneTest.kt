package com.eversorhn.laun.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Fast dialing must never crackle: no tone starts/ends on a step, the mixer never cuts a voice off
 *  and never clips, at any tapping speed with every sound. */
class KeyToneTest {
    private val rate = KEY_TONE_RATE
    private val keys = "123456789*0#"

    @Test fun everyToneHasSoftEdgesAndNoClipping() {
        for (kind in 1 until PHONE_KEY_SOUNDS.size) for (k in keys) {
            val pcm = synthKeyTone(kind, k, rate)
            assertTrue("${PHONE_KEY_SOUNDS[kind]} $k start", abs(pcm.first()) < 0.01f)
            assertTrue("${PHONE_KEY_SOUNDS[kind]} $k end", abs(pcm.last()) < 0.01f)
            assertTrue("${PHONE_KEY_SOUNDS[kind]} $k finite", pcm.all { it.isFinite() && abs(it) <= 1f })
        }
    }

    /** Random keys at random speeds (machine-gun 25 ms up to slow 400 ms), every sound: the output
     *  never jumps more than the tones themselves do, and never reaches full scale. */
    @Test fun randomFastDialingStaysClean() {
        val rnd = Random(7)
        for (kind in 1 until PHONE_KEY_SOUNDS.size) {
            val tones = keys.associateWith { synthKeyTone(kind, it, rate) }
            // The biggest sample-to-sample step inside any single tone of this sound.
            val ownStep = tones.values.maxOf { p -> (1 until p.size).maxOf { abs(p[it] - p[it - 1]) } } * ToneMixer.VOICE_GAIN
            val mixer = ToneMixer(rate)
            val block = FloatArray(256)
            var prev = 0f
            var maxStep = 0f
            var peak = 0f
            var nextTap = 0
            var t = 0
            while (t < rate * 20) {
                if (t >= nextTap) {
                    mixer.add(tones.getValue(keys[rnd.nextInt(keys.length)]))
                    val gapMs = listOf(25, 40, 60, 90, 140, 220, 400)[rnd.nextInt(7)]
                    nextTap = t + rate * gapMs / 1000
                }
                mixer.render(block)
                for (s in block) { maxStep = maxOf(maxStep, abs(s - prev)); peak = maxOf(peak, abs(s)); prev = s }
                t += block.size
            }
            // Overlapping voices can add their steps; anything beyond that would be a cut-off click.
            assertTrue("${PHONE_KEY_SOUNDS[kind]}: step $maxStep > ${ownStep * ToneMixer.MAX_VOICES}", maxStep <= ownStep * ToneMixer.MAX_VOICES + 0.02f)
            assertTrue("${PHONE_KEY_SOUNDS[kind]}: peak $peak", peak < 1f)
        }
    }

    /** Worst case for voice stealing: loud constant voices; the stolen one must ramp out. */
    @Test fun stolenVoicesFadeOut() {
        val mixer = ToneMixer(rate)
        val dc = FloatArray(rate) { 0.5f }
        repeat(ToneMixer.MAX_VOICES) { mixer.add(dc) }
        val block = FloatArray(64)
        mixer.render(block)
        var prev = block.last()
        mixer.add(dc) // steals the oldest
        repeat(20) {
            mixer.render(block)
            for (s in block) { assertTrue("jump ${abs(s - prev)}", abs(s - prev) < 0.05f); prev = s }
        }
    }
}
