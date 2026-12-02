// Offline render for the Auto DJ presets. Input/output: interleaved stereo int16.
// Chain: varispeed -> low/high shelf -> reverb (+tail) -> loudness match to the input -> soft limiter.
#pragma once
#include "biquad.h"
#include "reverb.h"
#include "varispeed.h"
#include <cstdint>
#include <vector>
namespace mixdj {

struct SlowedReverbParams {
    double rate = 0.85; float room = 0.8f, damping = 0.5f, wet = 0.35f, preDelayMs = 20.f;
    double bassDb = 0.0, trebleDb = 0.0;
};

inline float softLimit(float x) {
    const float a = std::fabs(x);
    return a < 0.9f ? x : std::copysign(0.9f + 0.1f * std::tanh((a - 0.9f) / 0.1f), x);
}

inline std::vector<int16_t> renderInt16(const int16_t* in, size_t frames, double fs, const SlowedReverbParams& p) {
    double eIn = 0; for (size_t i = 0; i < frames * 2; ++i) eIn += double(in[i]) * double(in[i]);
    const double rmsIn = frames ? std::sqrt(eIn / double(frames * 2)) / 32768.0 : 0.0;
    auto chan = [&](int c) {
        std::vector<float> v(frames);
        for (size_t i = 0; i < frames; ++i) v[i] = float(in[2 * i + c]) * (1.f / 32768.f);
        return std::fabs(p.rate - 1.0) < 1e-6 ? v : varispeed(v, p.rate);
    };
    std::vector<float> L = chan(0), R = chan(1);
    const size_t tail = p.wet > 0.01f ? size_t(fs * 2.5) : 0;
    L.resize(L.size() + tail, 0.f); R.resize(R.size(), 0.f); R.resize(L.size(), 0.f);
    const int n = int(L.size());
    if (p.bassDb != 0.0) {
        Biquad a, b; const auto c = designBiquad(FilterType::LowShelf, fs, 120.0, 0.707, p.bassDb); a.set(c); b.set(c);
        for (int i = 0; i < n; ++i) { L[i] = a.process(L[i]); R[i] = b.process(R[i]); }
    }
    if (p.trebleDb != 0.0) {
        Biquad a, b; const auto c = designBiquad(FilterType::HighShelf, fs, 8000.0, 0.707, p.trebleDb); a.set(c); b.set(c);
        for (int i = 0; i < n; ++i) { L[i] = a.process(L[i]); R[i] = b.process(R[i]); }
    }
    if (p.wet > 0.001f) { Reverb rv; rv.prepare(fs); rv.setParams(p.room, p.damping, p.wet, 1.f, 1.f, p.preDelayMs); rv.process(L.data(), R.data(), n); }
    double eOut = 0; for (int i = 0; i < n; ++i) eOut += double(L[i]) * L[i] + double(R[i]) * R[i];
    const double rmsOut = n ? std::sqrt(eOut / (2.0 * n)) : 0.0;
    const float gain = rmsOut > 1e-6 ? float(std::min(2.0, std::max(0.4, rmsIn / rmsOut))) : 1.f;   // loudness match
    std::vector<int16_t> out(size_t(n) * 2);
    for (int i = 0; i < n; ++i) {
        out[2 * i]     = int16_t(std::lrint(std::max(-1.f, std::min(1.f, softLimit(L[i] * gain))) * 32767.f));
        out[2 * i + 1] = int16_t(std::lrint(std::max(-1.f, std::min(1.f, softLimit(R[i] * gain))) * 32767.f));
    }
    return out;
}

}  // namespace mixdj
