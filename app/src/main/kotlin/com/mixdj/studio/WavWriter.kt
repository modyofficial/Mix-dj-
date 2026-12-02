package com.mixdj.studio

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes interleaved stereo 16-bit PCM as a canonical WAV file. */
object WavWriter {
    fun write(out: OutputStream, pcm: ShortArray, sampleRate: Int, channels: Int = 2) {
        val dataLen = pcm.size * 2
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + dataLen).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
        h.putInt(sampleRate).putInt(sampleRate * channels * 2).putShort((channels * 2).toShort()).putShort(16)
        h.put("data".toByteArray()).putInt(dataLen)
        out.write(h.array())
        val buf = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i < pcm.size) {
            val n = minOf(pcm.size - i, 32768)
            buf.clear()
            buf.asShortBuffer().put(pcm, i, n)
            out.write(buf.array(), 0, n * 2)
            i += n
        }
        out.flush()
    }
}
