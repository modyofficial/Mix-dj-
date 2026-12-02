// Track analysis used by Auto DJ: BPM, key, band balance, level and dynamics.
#pragma once
#include "bpm.h"
#include "key.h"
#include "biquad.h"
#include <cstdint>
#include <vector>
namespace mixdj {

struct TrackProfile {
    double bpm = 0, bpmConfidence = 0;
    int keyTonic = 0; bool keyMinor = false; double keyScore = 0;
    double bassRatio = 0;     // fraction of energy below ~150 Hz
    double brightRatio = 0;   // fraction of energy above ~4 kHz
    double rmsDb = -120, peakDb = -120, crestDb = 0, durationSec = 0;
};

// stereo: interleaved int16. Analyses up to 90 s taken from the middle of the track.
inline TrackProfile analyzeTrack(const int16_t* stereo, size_t frames, double fs) {
    TrackProfile p; p.durationSec = double(frames) / fs;
    if (frames < size_t(fs)) return p;
    const size_t maxLen = size_t(fs * 90), len = std::min(frames, maxLen), start = (frames - len) / 2;
    std::vector<float> mono(len);
    for (size_t i = 0; i < len; ++i) mono[i] = (float(stereo[2 * (start + i)]) + float(stereo[2 * (start + i) + 1])) * (0.5f / 32768.f);
    const auto b = detectBpm(mono.data(), mono.size(), fs); p.bpm = b.bpm; p.bpmConfidence = b.confidence;
    const auto k = detectKey(mono.data(), mono.size(), fs); p.keyTonic = k.tonic; p.keyMinor = k.minor; p.keyScore = k.score;
    Biquad lp1, lp2, hp1, hp2;
    lp1.set(designBiquad(FilterType::LowPass, fs, 150, 0.707, 0)); lp2.set(designBiquad(FilterType::LowPass, fs, 150, 0.707, 0));
    hp1.set(designBiquad(FilterType::HighPass, fs, 4000, 0.707, 0)); hp2.set(designBiquad(FilterType::HighPass, fs, 4000, 0.707, 0));
    double eT = 0, eL = 0, eH = 0, pk = 0;
    for (size_t i = 0; i < len; ++i) {
        const double x = mono[i]; const double lo = lp2.process(lp1.process(mono[i])), hi = hp2.process(hp1.process(mono[i]));
        eT += x * x; eL += lo * lo; eH += hi * hi; pk = std::max(pk, std::fabs(x));
    }
    p.bassRatio = eL / (eT + 1e-12); p.brightRatio = eH / (eT + 1e-12);
    p.rmsDb = 20 * std::log10(std::sqrt(eT / double(len)) + 1e-9); p.peakDb = 20 * std::log10(pk + 1e-9);
    p.crestDb = p.peakDb - p.rmsDb;
    return p;
}

}  // namespace mixdj
