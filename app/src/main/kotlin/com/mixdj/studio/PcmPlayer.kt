package com.mixdj.studio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Streams interleaved stereo int16 PCM with AudioTrack using non-blocking writes (no deadlock on pause/seek). */
class PcmPlayer {
    private val lock = Any()
    private var track: AudioTrack? = null
    private var data = ShortArray(0)
    private var totalFrames = 0

    @Volatile private var pos = 0
    @Volatile var playing = false
        private set
    @Volatile private var alive = true
    private val thread = Thread { loop() }.also { it.name = "pcm-player"; it.start() }

    fun load(pcm: ShortArray, sampleRate: Int, startFraction: Float, autoplay: Boolean) {
      synchronized(lock) {
        track?.let { try { it.pause() } catch (e: Exception) {}; it.release() }
        data = pcm
        totalFrames = pcm.size / 2
        pos = (startFraction.coerceIn(0f, 1f) * totalFrames).toInt().coerceIn(0, maxOf(0, totalFrames - 1))
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, sampleRate / 2 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        playing = autoplay
        if (autoplay) t.play()
      }
    }

    fun play() {
      synchronized(lock) {
        val t = track ?: return@synchronized
        if (pos >= totalFrames - 1) pos = 0
        t.play()
        playing = true
      }
    }

    fun pause() {
      synchronized(lock) {
        try { track?.pause() } catch (e: Exception) {}
        playing = false
      }
    }

    fun seek(fraction: Float) {
      synchronized(lock) {
        val t = track ?: return@synchronized
        val was = playing
        try { t.pause(); t.flush() } catch (e: Exception) {}
        pos = (fraction.coerceIn(0f, 1f) * totalFrames).toInt().coerceIn(0, maxOf(0, totalFrames - 1))
        if (was) t.play()
      }
    }

    fun fraction(): Float = if (totalFrames > 0) pos.toFloat() / totalFrames else 0f

    private fun loop() {
        while (alive) {
            var wrote = 0
            synchronized(lock) {
                val t = track
                if (t != null && playing) {
                    val n = minOf(4096, totalFrames - pos)
                    if (n <= 0) {
                        try { t.stop() } catch (e: Exception) {}
                        playing = false
                        pos = 0
                    } else {
                        val w = t.write(data, pos * 2, n * 2, AudioTrack.WRITE_NON_BLOCKING)
                        if (w > 0) { pos += w / 2; wrote = w } else if (w < 0) playing = false
                    }
                }
            }
            if (wrote == 0) try { Thread.sleep(8) } catch (e: InterruptedException) { }
        }
    }

    fun release() {
        alive = false
        thread.interrupt()
        synchronized(lock) {
            playing = false
            track?.release()
            track = null
        }
    }
}
