// RBJ-cookbook biquad filters + 10-band graphic EQ. No allocation in process().
#pragma once
#include <cmath>
#include <algorithm>
namespace mixdj {

enum class FilterType { LowPass, HighPass, Peaking, LowShelf, HighShelf };
struct BiquadCoeffs { double b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0; };

inline BiquadCoeffs designBiquad(FilterType t, double fs, double freq, double q, double gainDb) {
    freq = std::min(freq, fs * 0.45);
    const double w0 = 2.0 * M_PI * freq / fs, c = std::cos(w0), s = std::sin(w0);
    const double alpha = s / (2.0 * q), A = std::pow(10.0, gainDb / 40.0), sA = 2.0 * std::sqrt(A) * alpha;
    double b0, b1, b2, a0, a1, a2;
    switch (t) {
    case FilterType::LowPass:  b0 = (1 - c) / 2; b1 = 1 - c; b2 = b0; a0 = 1 + alpha; a1 = -2 * c; a2 = 1 - alpha; break;
    case FilterType::HighPass: b0 = (1 + c) / 2; b1 = -(1 + c); b2 = b0; a0 = 1 + alpha; a1 = -2 * c; a2 = 1 - alpha; break;
    case FilterType::Peaking:
        b0 = 1 + alpha * A; b1 = -2 * c; b2 = 1 - alpha * A;
        a0 = 1 + alpha / A; a1 = -2 * c; a2 = 1 - alpha / A; break;
    case FilterType::LowShelf:
        b0 = A * ((A + 1) - (A - 1) * c + sA); b1 = 2 * A * ((A - 1) - (A + 1) * c); b2 = A * ((A + 1) - (A - 1) * c - sA);
        a0 = (A + 1) + (A - 1) * c + sA; a1 = -2 * ((A - 1) + (A + 1) * c); a2 = (A + 1) + (A - 1) * c - sA; break;
    default: // HighShelf
        b0 = A * ((A + 1) + (A - 1) * c + sA); b1 = -2 * A * ((A - 1) + (A + 1) * c); b2 = A * ((A + 1) + (A - 1) * c - sA);
        a0 = (A + 1) - (A - 1) * c + sA; a1 = 2 * ((A - 1) - (A + 1) * c); a2 = (A + 1) - (A - 1) * c - sA; break;
    }
    return {b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0};
}

class Biquad {
public:
    void set(const BiquadCoeffs& c) { c_ = c; }
    void reset() { z1_ = z2_ = 0; }
    float process(float x) {  // transposed direct form II, double state
        const double y = c_.b0 * x + z1_;
        z1_ = c_.b1 * x - c_.a1 * y + z2_;
        z2_ = c_.b2 * x - c_.a2 * y;
        return static_cast<float>(y);
    }
private:
    BiquadCoeffs c_; double z1_ = 0, z2_ = 0;
};

class GraphicEq10 {
public:
    static constexpr int kBands = 10;
    static constexpr double kCenters[kBands] = {31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    void prepare(double fs) { fs_ = fs; for (int i = 0; i < kBands; ++i) setGainDb(i, 0); reset(); }
    void reset() { for (auto& b : l_) b.reset(); for (auto& b : r_) b.reset(); }
    void setGainDb(int band, double db) {
        gain_[band] = db;
        const auto c = designBiquad(FilterType::Peaking, fs_, kCenters[band], 1.41, db);
        l_[band].set(c); r_[band].set(c);
    }
    void process(float* l, float* r, int n) {
        for (int b = 0; b < kBands; ++b) {
            if (std::fabs(gain_[b]) < 0.01) continue;  // bypass flat bands
            for (int i = 0; i < n; ++i) { l[i] = l_[b].process(l[i]); r[i] = r_[b].process(r[i]); }
        }
    }
private:
    double fs_ = 44100, gain_[kBands] = {};
    Biquad l_[kBands], r_[kBands];
};

}  // namespace mixdj
