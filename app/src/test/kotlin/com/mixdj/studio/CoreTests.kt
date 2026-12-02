package com.mixdj.studio

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTests {
    private fun preset(name: String) = Presets.all.first { it.name == name }

    @Test fun zeroIntensityIsNeutral() {
        val fx = AutoMix.fxFor(preset("Slowed + Reverb"), TrackProfile(), 0f)
        assertEquals(1.0, fx.rate, 1e-9)
        assertEquals(0f, fx.wet, 1e-9f)
    }

    @Test fun bassHeavyTrackGetsLessBassBoost() {
        val p = preset("Slowed + Bass Boost")
        val light = AutoMix.fxFor(p, TrackProfile(bassRatio = 0.10), 1f)
        val heavy = AutoMix.fxFor(p, TrackProfile(bassRatio = 0.75), 1f)
        assertTrue(light.bassDb > heavy.bassDb)
    }

    @Test fun wavHeaderIsCorrect() {
        val os = ByteArrayOutputStream()
        WavWriter.write(os, ShortArray(8) { it.toShort() }, 44100)
        val b = ByteBuffer.wrap(os.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44 + 16, b.capacity())
        assertEquals(44100, b.getInt(24))
        assertEquals(16, b.getInt(40))
        assertEquals(2, b.getShort(22).toInt())
    }
}
