package com.mixdj.studio

/** Result of the native track analysis. */
data class TrackProfile(
    val bpm: Double = 0.0,
    val bpmConf: Double = 0.0,
    val keyTonic: Int = 0,
    val keyMinor: Boolean = false,
    val keyScore: Double = 0.0,
    val bassRatio: Double = 0.3,
    val brightRatio: Double = 0.08,
    val rmsDb: Double = -20.0,
    val peakDb: Double = -3.0,
    val crestDb: Double = 14.0,
    val durationSec: Double = 0.0,
) {
    val keyName: String
        get() = NOTES[keyTonic.coerceIn(0, 11)] + if (keyMinor) " minor" else " major"

    companion object {
        private val NOTES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        fun from(a: DoubleArray) = TrackProfile(
            bpm = a[0], bpmConf = a[1], keyTonic = a[2].toInt(), keyMinor = a[3] > 0.5, keyScore = a[4],
            bassRatio = a[5], brightRatio = a[6], rmsDb = a[7], peakDb = a[8], crestDb = a[9], durationSec = a[10],
        )
    }
}

/** Adapts a preset to the analysed track (not random: driven by measured spectrum and dynamics). */
object AutoMix {
    fun fxFor(preset: Preset, p: TrackProfile?, intensity: Float): Fx {
        val k = intensity.coerceIn(0f, 1.5f).toDouble()
        val t = preset.fx
        var bassScale = 1.0   // tracks that are already bass-heavy get less low-shelf boost
        var wetScale = 1.0    // very punchy (high crest) material gets a drier reverb to keep transients
        var damping = t.damping.toDouble()  // bright material gets more high-frequency damping in the reverb
        if (p != null) {
            bassScale = 1.0 - ((p.bassRatio - 0.35) / 0.4).coerceIn(0.0, 0.7)
            wetScale = (1.15 - (p.crestDb - 10.0) * 0.03).coerceIn(0.7, 1.15)
            damping = (damping + (p.brightRatio - 0.08).coerceIn(-0.1, 0.2) * 1.5).coerceIn(0.1, 0.95)
        }
        return Fx(
            rate = (1.0 + (t.rate - 1.0) * k).coerceIn(0.5, 2.0),
            room = t.room,
            damping = damping.toFloat(),
            wet = (t.wet * k * wetScale).toFloat().coerceIn(0f, 0.9f),
            preDelayMs = t.preDelayMs,
            bassDb = t.bassDb * k * bassScale,
            trebleDb = t.trebleDb * k,
        )
    }
}
