# MIX DJ STUDIO (v0.2)

Native Android app: Kotlin + Jetpack Compose + C++ DSP engine (JNI). Dark / crimson UI.

## Get the APK (no Android Studio needed)
1. Create a GitHub repo and upload everything in this folder (keep `.github/workflows/build.yml`).
2. Open **Actions → Build MIX DJ STUDIO APK → Run workflow** (it also runs on every push).
3. When it finishes, download `MixDJStudio-debug-apk` (or `-release-apk`) from the run's **Artifacts**, unzip, install the `.apk`.
   The release APK is signed with the debug key so it installs; use your own keystore before publishing.

Or open the folder in Android Studio (Koala+, JDK 17, NDK 26.1.10909125, CMake 3.22.1) and press Run.

## What is implemented
- Import MP3 / WAV / FLAC / M4A / AAC / OGG (Android MediaCodec; original file is only read). Tracks over 6 min are truncated.
- Analysis in C++: BPM, musical key, bass/high energy balance, level and dynamics.
- Auto DJ: 11 presets + Custom Mix. Preset parameters are adapted to the analysis (less bass boost on bass-heavy tracks, drier reverb on punchy tracks, more damping on bright tracks).
- DSP chain: varispeed (speed+pitch), low/high shelf, Freeverb-style reverb with pre-delay, loudness match, soft limiter.
- Real waveform from the audio data, playhead, tap-to-seek, Play/Pause, Before/After A/B comparison.
- Manual sliders: speed/pitch, reverb mix, room size, damping, pre-delay, bass, treble.
- Export to WAV (16-bit stereo) via the system file picker.

## Not implemented yet (do not expect these)
Independent pitch/tempo (Rubber Band), 10-band EQ UI (the DSP exists in `engine/`), delay, chorus, flanger, phaser, compressor, bitcrusher, multitrack editor, trim/split/undo, DJ mixer decks, Room project storage, MP3/FLAC/AAC export, presets save/import, background export service, spectrum analyzer.

## Honest test status
- C++ engine: 26/26 host tests pass (`make -C engine test`): filters, EQ, reverb, varispeed, BPM, key, analysis, render.
- JNI bridge: syntax-checked against a stub only.
- Kotlin/Compose/Gradle: **written but never compiled or run on a device** (the authoring environment had no Android SDK). The first GitHub build may show compile errors; send the log and they get fixed.
