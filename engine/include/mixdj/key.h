// Musical key estimation: Goertzel chroma (C3..B6) over 24 windows + Krumhansl-Schmuckler profiles.
#pragma once
#include <vector>
#include <cmath>
#include <algorithm>
#include <cstddef>
namespace mixdj {

struct KeyResult { int tonic = 0; bool minor = false; double score = 0; };  // tonic: 0 = C ... 11 = B

inline KeyResult detectKey(const float* x, size_t n, double fs) {
    const size_t N = 16384;
    KeyResult best;
    if (n < N * 2) return best;
    static const double maj[12] = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
    static const double mnr[12] = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};
    std::vector<double> win(N), buf(N);
    for (size_t i = 0; i < N; ++i) win[i] = 0.5 - 0.5 * std::cos(2.0 * M_PI * double(i) / double(N - 1));
    double coef[48];
    for (int k = 0; k < 48; ++k) coef[k] = 2.0 * std::cos(2.0 * M_PI * 440.0 * std::pow(2.0, (48 + k - 69) / 12.0) / fs);
    double chroma[12] = {0};
    const int frames = 24; const size_t span = n - N;
    for (int fr = 0; fr < frames; ++fr) {
        const size_t start = span * size_t(fr) / size_t(frames - 1);
        double e = 0;
        for (size_t i = 0; i < N; ++i) { buf[i] = double(x[start + i]) * win[i]; e += buf[i] * buf[i]; }
        if (e < 1e-6) continue;  // silent window
        double c[12] = {0}, tot = 0;
        for (int k = 0; k < 48; ++k) {
            double s1 = 0, s2 = 0;
            for (size_t i = 0; i < N; ++i) { const double s0 = buf[i] + coef[k] * s1 - s2; s2 = s1; s1 = s0; }
            const double mag = std::sqrt(std::max(0.0, s1 * s1 + s2 * s2 - coef[k] * s1 * s2));
            c[k % 12] += mag; tot += mag;   // (48 + k) % 12 == k % 12
        }
        if (tot > 0) for (int j = 0; j < 12; ++j) chroma[j] += c[j] / tot;
    }
    double cm = 0; for (double v : chroma) cm += v; cm /= 12.0;
    best.score = -2;
    for (int t = 0; t < 12; ++t) {
        for (int m = 0; m < 2; ++m) {
            const double* pr = m ? mnr : maj;
            double pm = 0; for (int i = 0; i < 12; ++i) pm += pr[i]; pm /= 12.0;
            double num = 0, dc = 0, dp = 0;
            for (int i = 0; i < 12; ++i) { const double a = chroma[(t + i) % 12] - cm, b = pr[i] - pm; num += a * b; dc += a * a; dp += b * b; }
            const double r = (dc > 0 && dp > 0) ? num / std::sqrt(dc * dp) : 0.0;
            if (r > best.score) { best.score = r; best.tonic = t; best.minor = (m == 1); }
        }
    }
    return best;
}

}  // namespace mixdj
