package com.mixdj.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale

private val Crimson = Color(0xFFDC143C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MixTheme { StudioScreen() } }
    }
}

@Composable
fun MixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Crimson,
            onPrimary = Color.White,
            background = Color(0xFF0A0A0A),
            onBackground = Color(0xFFEDEDED),
            surface = Color(0xFF161618),
            onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF232326),
            onSurfaceVariant = Color(0xFFB8B8BD),
            secondaryContainer = Color(0xFF5A0F1F),
            onSecondaryContainer = Color.White,
        ),
        content = content,
    )
}

private fun fmt(sec: Double): String {
    val s = sec.toInt().coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(vm: StudioViewModel = viewModel()) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importTrack(uri)
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        if (uri != null) vm.export(uri)
    }
    val fx = vm.fx
    val custom = vm.preset === Presets.custom

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("MIX DJ STUDIO", color = Crimson, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)

            Button(
                onClick = { picker.launch(arrayOf("audio/*")) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Crimson),
            ) { Text("Import Audio") }

            // Track card
            Card {
                Text(vm.trackName ?: "No track loaded", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                val p = vm.profile
                if (vm.hasTrack) {
                    val bpm = if (p != null && p.bpm > 0) String.format(Locale.US, "%.1f", p.bpm) else "n/a"
                    val key = if (p != null) p.keyName else "n/a"
                    Text(
                        "BPM $bpm   |   Key $key   |   ${vm.sampleRate / 1000.0} kHz   |   ${fmt(vm.shownSeconds)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                    if (p != null) {
                        Text(
                            String.format(
                                Locale.US, "Bass %.0f%%   Highs %.0f%%   Level %.1f dB   Dynamics %.1f dB",
                                p.bassRatio * 100, p.brightRatio * 100, p.rmsDb, p.crestDb,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                        )
                    }
                }
            }

            // Waveform + transport
            Card {
                Waveform(
                    peaks = vm.peaks, fraction = vm.fraction, onSeek = { vm.seek(it) },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.togglePlay() }, enabled = vm.hasTrack,
                        colors = ButtonDefaults.buttonColors(containerColor = Crimson),
                    ) { Text(if (vm.playing) "Pause" else "Play") }
                    FilterChip(selected = !vm.showAfter, onClick = { vm.setShowAfter(false) }, enabled = vm.hasTrack, label = { Text("Before") })
                    FilterChip(selected = vm.showAfter, onClick = { vm.setShowAfter(true) }, enabled = vm.hasProcessed, label = { Text("After") })
                    Text(
                        "${fmt(vm.fraction * vm.shownSeconds)} / ${fmt(vm.shownSeconds)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                    )
                }
            }

            // Presets
            Card {
                Text("Auto DJ presets", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in Presets.selectable) {
                        FilterChip(
                            selected = vm.preset === p, onClick = { vm.selectPreset(p) },
                            enabled = !vm.busy, label = { Text(p.name, fontSize = 12.sp) },
                        )
                    }
                }
                LabeledSlider(
                    "Effect intensity", vm.intensity, 0f..1.5f, String.format(Locale.US, "%.0f%%", vm.intensity * 100),
                    enabled = vm.hasTrack && !vm.busy && !custom, onChange = { vm.intensity = it }, onDone = { vm.commitIntensity() },
                )
            }

            // Manual controls
            Card {
                Text("Fine-tune (Custom Mix)", fontWeight = FontWeight.Bold)
                val en = vm.hasTrack && !vm.busy
                LabeledSlider("Speed / pitch", fx.rate.toFloat(), 0.5f..1.5f, String.format(Locale.US, "%.2fx", fx.rate), en,
                    { vm.updateFx(fx.copy(rate = it.toDouble())) }, { vm.commitFx() })
                LabeledSlider("Reverb mix", fx.wet, 0f..0.9f, String.format(Locale.US, "%.0f%%", fx.wet * 100), en,
                    { vm.updateFx(fx.copy(wet = it)) }, { vm.commitFx() })
                LabeledSlider("Room size", fx.room, 0f..1f, String.format(Locale.US, "%.0f%%", fx.room * 100), en,
                    { vm.updateFx(fx.copy(room = it)) }, { vm.commitFx() })
                LabeledSlider("Damping", fx.damping, 0f..1f, String.format(Locale.US, "%.0f%%", fx.damping * 100), en,
                    { vm.updateFx(fx.copy(damping = it)) }, { vm.commitFx() })
                LabeledSlider("Pre-delay", fx.preDelayMs, 0f..150f, String.format(Locale.US, "%.0f ms", fx.preDelayMs), en,
                    { vm.updateFx(fx.copy(preDelayMs = it)) }, { vm.commitFx() })
                LabeledSlider("Bass", fx.bassDb.toFloat(), -6f..12f, String.format(Locale.US, "%+.1f dB", fx.bassDb), en,
                    { vm.updateFx(fx.copy(bassDb = it.toDouble())) }, { vm.commitFx() })
                LabeledSlider("Treble", fx.trebleDb.toFloat(), -8f..8f, String.format(Locale.US, "%+.1f dB", fx.trebleDb), en,
                    { vm.updateFx(fx.copy(trebleDb = it.toDouble())) }, { vm.commitFx() })
            }

            OutlinedButton(
                onClick = { saver.launch(vm.suggestedFileName()) },
                enabled = vm.hasTrack && !vm.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Export WAV") }

            if (vm.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Crimson)
            Text(vm.status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: String,
    enabled: Boolean, onChange: (Float) -> Unit, onDone: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp)
            Text(text, fontSize = 13.sp, color = Crimson)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange,
            onValueChangeFinished = onDone, valueRange = range, enabled = enabled,
        )
    }
}

@Composable
private fun Waveform(peaks: FloatArray, fraction: Float, onSeek: (Float) -> Unit, modifier: Modifier) {
    Canvas(
        modifier
            .background(Color(0xFF0F0F11), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) }
            },
    ) {
        val n = peaks.size
        if (n == 0) return@Canvas
        val barW = size.width / n
        val mid = size.height / 2f
        for (i in 0 until n) {
            val h = (peaks[i] * mid).coerceAtLeast(1f)
            val x = i * barW + barW / 2f
            val played = i.toFloat() / n < fraction
            drawLine(
                color = if (played) Crimson else Color(0xFF55555A),
                start = Offset(x, mid - h), end = Offset(x, mid + h),
                strokeWidth = (barW * 0.7f).coerceAtLeast(1f),
            )
        }
        val px = fraction * size.width
        drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2f)
    }
}
