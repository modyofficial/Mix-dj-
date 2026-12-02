# Architecture

```
MixDJStudio/
  engine/                  C++17 DSP, no Android deps, unit-tested on host
    include/mixdj/         biquad, reverb, varispeed, bpm, autodj  (Phase 1, done)
    tests/
  app/                     Android app (Phase 2+)
    src/main/cpp/          JNI bridge, Oboe stream, command queue, ring buffers, FFmpeg wrapper
    src/main/kotlin/
      ui/                  Compose screens: home, autodj, studio, mixer, presets, projects, settings
      audio/               AudioEngine facade (JNI), RenderService (foreground service)
      analysis/            AnalysisRepository (BPM, key, spectrum, sections)
      data/                Room (projects, presets), SAF/MediaStore access
      export/              Offline render + encode pipeline
```

## Rules the engine follows
- No allocation, locks or I/O in the audio callback. Buffers are sized in `prepare()`.
- UI -> audio via a lock-free SPSC command queue; audio -> UI (meters, FFT, position) via atomics.
- Realtime graph and offline renderer share the same DSP classes, so preview matches export.
- Originals are never modified. Projects store source URIs + an edit list (non-destructive).

## Phases
1. **DSP core + host tests** (done)
2. Gradle/NDK/CMake skeleton, JNI, Oboe playback of a decoded WAV, minimal Compose player
3. FFmpeg decode/encode, Rubber Band, remaining effects (delay, chorus, flanger, phaser, compressor, bitcrusher...), key detection (FFT)
4. Auto DJ pipeline + presets + Room
5. Studio editor (waveform, trim/split/copy/paste, undo/redo, multitrack)
6. DJ mixer (2 decks, sync, crossfader, loops)
7. Export service, polish, instrumented tests, APK builds
