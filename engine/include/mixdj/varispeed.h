// Varispeed (tape-style): speed and pitch change together. This is the classic "slowed" / "nightcore" effect.
// 4-point Hermite interpolation. Independent pitch/tempo is a later phase (Rubber Band).
#pragma once
#include <vector>
#include <cmath>
#include <cstddef>
namespace mixdj {

inline float hermiteAt(const float* x, long n, double pos) {
    const long i = long(std::floor(pos)); const float f = float(pos - double(i));
    auto s = [&](long k) { return (k < 0 || k >= n) ? 0.f : x[k]; };
    const float y0 = s(i - 1), y1 = s(i), y2 = s(i + 1), y3 = s(i + 2);
    const float c1 = 0.5f * (y2 - y0), c2 = y0 - 2.5f * y1 + 2.f * y2 - 0.5f * y3, c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2);
    return ((c3 * f + c2) * f + c1) * f + y1;
}

// rate < 1 slows down and lowers pitch; rate > 1 speeds up and raises pitch.
inline std::vector<float> varispeed(const std::vector<float>& in, double rate) {
    std::vector<float> out(size_t(double(in.size()) / rate));
    for (size_t k = 0; k < out.size(); ++k) out[k] = hermiteAt(in.data(), long(in.size()), double(k) * rate);
    return out;
}

}  // namespace mixdj
