// Tempo estimation: RMS envelope -> log-compressed positive flux -> autocorrelation -> tempo prior.
#pragma once
#include <vector>
#include <cmath>
#include <algorithm>
#include <cstddef>
namespace mixdj {

struct BpmResult { double bpm = 0; double confidence = 0; };  // confidence: peak / mean autocorrelation

inline BpmResult detectBpm(const float* mono, size_t n, double fs, double minBpm = 60, double maxBpm = 200) {
    const int hop = 256; const size_t frames = n / hop;
    if (frames < 256) return {};
    std::vector<double> env(frames), on(frames, 0.0);
    for (size_t f = 0; f < frames; ++f) {
        double e = 0; for (int i = 0; i < hop; ++i) { const double v = mono[f * hop + i]; e += v * v; }
        env[f] = std::sqrt(e / hop);
    }
    double mean = 0;
    for (size_t f = 1; f < frames; ++f) { on[f] = std::max(0.0, std::log1p(100 * env[f]) - std::log1p(100 * env[f - 1])); mean += on[f]; }
    mean /= double(frames); for (auto& v : on) v -= mean;
    const double fr = fs / hop;
    const int lo = std::max(2, int(fr * 60 / maxBpm) - 1), hi = std::min(int(frames / 2), int(fr * 60 / minBpm) + 1);
    if (hi <= lo + 2) return {};
    std::vector<double> ac(hi + 2, 0.0);
    double acSum = 0;
    for (int lag = lo - 1; lag <= hi + 1; ++lag) {
        double s = 0; for (size_t i = 0; i + lag < frames; ++i) s += on[i] * on[i + lag];
        ac[lag] = s / double(frames - lag);
    }
    int best = lo; double bestScore = -1e300;
    for (int lag = lo; lag <= hi; ++lag) {
        const double bpm = 60.0 * fr / lag, z = std::log2(bpm / 120.0) / 0.8;
        const double score = ac[lag] * std::exp(-0.5 * z * z);   // log-Gaussian prior centred on 120 BPM
        acSum += std::max(0.0, ac[lag]);
        if (score > bestScore) { bestScore = score; best = lag; }
    }
    const double a = ac[best - 1], b = ac[best], c = ac[best + 1], den = a - 2 * b + c;
    const double off = std::fabs(den) > 1e-18 ? 0.5 * (a - c) / den : 0.0;   // parabolic peak interpolation
    BpmResult r; r.bpm = 60.0 * fr / (best + std::clamp(off, -1.0, 1.0));
    r.confidence = ac[best] / (acSum / double(hi - lo + 1) + 1e-18);
    return r;
}

}  // namespace mixdj
