package com.mixdj.studio

/** JNI bridge to the C++ DSP engine (engine/include/mixdj). PCM is interleaved stereo int16. */
object NativeEngine {
    init { System.loadLibrary("mixdj") }

    /** Returns [bpm, bpmConf, keyTonic, keyMinor, keyScore, bassRatio, brightRatio, rmsDb, peakDb, crestDb, durationSec]. */
    external fun analyze(pcm: ShortArray, sampleRate: Int): DoubleArray?

    external fun render(
        pcm: ShortArray, sampleRate: Int, rate: Double, room: Float, damping: Float,
        wet: Float, preDelayMs: Float, bassDb: Double, trebleDb: Double
    ): ShortArray?
}
