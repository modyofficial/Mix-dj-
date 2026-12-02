package com.mixdj.studio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import java.nio.ShortBuffer

/** Interleaved stereo 16-bit PCM. */
class Pcm(val data: ShortArray, val sr: Int, val truncated: Boolean = false) {
    val frames: Int get() = data.size / 2
    val seconds: Double get() = frames.toDouble() / sr
}

private class ShortBuilder {
    var data = ShortArray(1 shl 20)
    var size = 0
    fun append(sb: ShortBuffer) {
        val n = sb.remaining()
        if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
        sb.get(data, size, n)
        size += n
    }
}

/** Decodes MP3 / WAV / FLAC / M4A / AAC / OGG with the platform MediaCodec. The source file is only read. */
object AudioDecoder {
    const val MAX_SECONDS = 360   // longer tracks are truncated to keep memory bounded

    fun decode(ctx: Context, uri: Uri): Pcm {
        val extractor = MediaExtractor()
        extractor.setDataSource(ctx, uri, null)
        var track = -1
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) { track = i; break }
        }
        if (track < 0) { extractor.release(); throw IllegalArgumentException("No audio track in this file") }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var sr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        var ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        val info = MediaCodec.BufferInfo()
        val out = ShortBuilder()
        var inputDone = false
        var outputDone = false
        var truncated = false
        try {
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val b = codec.getOutputBuffer(o)!!
                    if (info.size > 0) {
                        b.position(info.offset)
                        b.limit(info.offset + info.size)
                        out.append(b.order(ByteOrder.nativeOrder()).asShortBuffer())
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    if (out.size.toLong() >= MAX_SECONDS.toLong() * sr * ch) { truncated = true; outputDone = true }
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = codec.outputFormat
                    sr = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
            }
        } finally {
            try { codec.stop() } catch (e: Exception) {}
            codec.release()
            extractor.release()
        }
        if (out.size == 0) throw IllegalStateException("The file decoded to no audio")
        val raw = out.data
        val total = out.size
        val stereo: ShortArray = when {
            ch == 2 -> raw.copyOf(total - total % 2)
            ch == 1 -> ShortArray(total * 2).also { s -> for (i in 0 until total) { s[2 * i] = raw[i]; s[2 * i + 1] = raw[i] } }
            else -> {
                val frames = total / ch
                ShortArray(frames * 2).also { s -> for (i in 0 until frames) { s[2 * i] = raw[i * ch]; s[2 * i + 1] = raw[i * ch + 1] } }
            }
        }
        return Pcm(stereo, sr, truncated)
    }
}
