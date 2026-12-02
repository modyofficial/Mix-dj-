package com.mixdj.studio

data class Fx(
    val rate: Double = 1.0,
    val room: Float = 0.7f,
    val damping: Float = 0.5f,
    val wet: Float = 0f,
    val preDelayMs: Float = 0f,
    val bassDb: Double = 0.0,
    val trebleDb: Double = 0.0,
)

data class Preset(val name: String, val fx: Fx)

object Presets {
    val all = listOf(
        Preset("Slowed + Reverb", Fx(0.85, 0.80f, 0.50f, 0.35f, 20f, 0.0, 0.0)),
        Preset("Deep Slowed", Fx(0.78, 0.85f, 0.50f, 0.40f, 25f, 2.0, 0.0)),
        Preset("Ultra Slowed", Fx(0.68, 0.90f, 0.55f, 0.45f, 30f, 2.0, -1.0)),
        Preset("Slowed + Bass Boost", Fx(0.85, 0.75f, 0.50f, 0.25f, 15f, 8.0, 0.0)),
        Preset("Night Drive", Fx(0.90, 0.70f, 0.60f, 0.30f, 20f, 4.0, -2.0)),
        Preset("Dark Atmospheric", Fx(0.82, 0.95f, 0.75f, 0.50f, 35f, 3.0, -5.0)),
        Preset("Dreamy Reverb", Fx(0.92, 0.90f, 0.30f, 0.55f, 40f, 0.0, 2.0)),
        Preset("Phonk Mix", Fx(0.93, 0.50f, 0.50f, 0.15f, 10f, 10.0, 1.0)),
        Preset("Nightcore", Fx(1.25, 0.40f, 0.50f, 0.08f, 0f, 0.0, 2.0)),
        Preset("Speed Up", Fx(1.15, 0.40f, 0.50f, 0.0f, 0f, 0.0, 0.0)),
        Preset("Cinematic Mix", Fx(0.95, 0.95f, 0.40f, 0.45f, 30f, 4.0, 2.0)),
    )
    val custom = Preset("Custom Mix", Fx())
    val selectable = all + custom
}
