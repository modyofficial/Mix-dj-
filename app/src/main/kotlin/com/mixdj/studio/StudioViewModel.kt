package com.mixdj.studio

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class StudioViewModel(app: Application) : AndroidViewModel(app) {
    private val player = PcmPlayer()
    private val renderLock = Mutex()
    private var renderJob: Job? = null
    private var renderId = 0
    private var original: Pcm? = null
    private var processed: Pcm? = null

    var status by mutableStateOf("Import a track to begin.")
        private set
    var busy by mutableStateOf(false)
        private set
    var trackName by mutableStateOf<String?>(null)
        private set
    var profile by mutableStateOf<TrackProfile?>(null)
        private set
    var sampleRate by mutableIntStateOf(0)
        private set
    var preset by mutableStateOf(Presets.all.first())
        private set
    var intensity by mutableFloatStateOf(1f)
    var fx by mutableStateOf(Presets.all.first().fx)
        private set
    var showAfter by mutableStateOf(false)
        private set
    var peaks by mutableStateOf(FloatArray(0))
        private set
    var fraction by mutableFloatStateOf(0f)
        private set
    var playing by mutableStateOf(false)
        private set
    var shownSeconds by mutableDoubleStateOf(0.0)
        private set
    val hasTrack: Boolean get() = original != null
    val hasProcessed: Boolean get() = processed != null

    init {
        viewModelScope.launch {
            while (true) {
                fraction = player.fraction()
                playing = player.playing
                delay(60)
            }
        }
    }

    // ---------- import ----------
    fun importTrack(uri: Uri) {
        renderJob?.cancel()
        player.pause()
        busy = true
        status = "Decoding…"
        viewModelScope.launch {
            try {
                val name = displayName(uri)
                val pcm = withContext(Dispatchers.Default) { AudioDecoder.decode(getApplication<Application>(), uri) }
                status = "Analyzing tempo, key and spectrum…"
                val prof = withContext(Dispatchers.Default) { NativeEngine.analyze(pcm.data, pcm.sr)?.let { TrackProfile.from(it) } }
                original = pcm
                processed = null
                trackName = name
                profile = prof
                sampleRate = pcm.sr
                fraction = 0f
                showAfter = false
                loadPcm(pcm, autoplay = false)
                if (pcm.truncated) status = "Track truncated to ${AudioDecoder.MAX_SECONDS / 60} minutes."
                if (preset === Presets.custom) preset = Presets.all.first()
                fx = AutoMix.fxFor(preset, prof, intensity)
                render()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = false
                status = "Could not import this file: ${e.message ?: "unsupported format"}"
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val n: String? = try {
            getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
        return n ?: "track"
    }

    // ---------- presets and controls ----------
    fun selectPreset(p: Preset) {
        preset = p
        if (p === Presets.custom) return
        fx = AutoMix.fxFor(p, profile, intensity)
        render()
    }

    fun commitIntensity() {
        if (preset === Presets.custom) return
        fx = AutoMix.fxFor(preset, profile, intensity)
        render()
    }

    fun updateFx(f: Fx) {
        fx = f
        preset = Presets.custom
    }

    fun commitFx() = render()

    // ---------- render ----------
    private fun render() {
        val src = original ?: return
        renderJob?.cancel()
        val id = ++renderId
        val label = preset.name
        val f = fx
        renderJob = viewModelScope.launch {
            busy = true
            status = "Rendering $label…"
            try {
                val out = renderLock.withLock {
                    withContext(Dispatchers.Default) {
                        NativeEngine.render(src.data, src.sr, f.rate, f.room, f.damping, f.wet, f.preDelayMs, f.bassDb, f.trebleDb)
                    }
                }
                if (id != renderId) return@launch
                if (out == null) {
                    status = "Rendering failed (not enough memory?)"
                } else {
                    val p = Pcm(out, src.sr)
                    processed = p
                    showAfter = true
                    loadPcm(p, autoplay = true)
                    status = "Ready: $label"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                status = "Rendering failed: ${e.message}"
            } finally {
                if (id == renderId) busy = false
            }
        }
    }

    // ---------- playback ----------
    private fun loadPcm(p: Pcm, autoplay: Boolean) {
        player.load(p.data, p.sr, fraction, autoplay)
        shownSeconds = p.seconds
        peaks = computePeaks(p.data)
    }

    fun setShowAfter(after: Boolean) {
        val p = (if (after) processed else original) ?: return
        val wasPlaying = player.playing
        showAfter = after
        loadPcm(p, wasPlaying)
    }

    fun togglePlay() {
        if (player.playing) player.pause() else player.play()
    }

    fun seek(f: Float) {
        player.seek(f)
        fraction = f
    }

    private fun computePeaks(d: ShortArray, bins: Int = 360): FloatArray {
        val frames = d.size / 2
        val out = FloatArray(bins)
        if (frames == 0) return out
        val per = maxOf(1, frames / bins)
        val step = maxOf(1, per / 256)
        for (b in 0 until bins) {
            val s = b * per
            val e = minOf(frames, s + per)
            var m = 0
            var i = s
            while (i < e) {
                val v = Math.abs(d[2 * i].toInt())
                if (v > m) m = v
                i += step
            }
            out[b] = m / 32768f
        }
        return out
    }

    // ---------- export ----------
    fun suggestedFileName(): String =
        "${(trackName ?: "track").substringBeforeLast('.')} - ${preset.name}.wav"

    fun export(uri: Uri) {
        val p = processed ?: original ?: return
        viewModelScope.launch {
            busy = true
            status = "Exporting WAV…"
            try {
                withContext(Dispatchers.IO) {
                    val os = getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open the output file")
                    os.buffered().use { WavWriter.write(it, p.data, p.sr) }
                }
                status = "Exported successfully. The original file was not modified."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                status = "Export failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}
