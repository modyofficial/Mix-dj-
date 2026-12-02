#include "mixdj/biquad.h"
#include "mixdj/reverb.h"
#include "mixdj/varispeed.h"
#include "mixdj/bpm.h"
#include "mixdj/autodj.h"
#include "mixdj/analysis.h"
#include <cstdio>
#include <cstdlib>
using namespace mixdj;
static int fails = 0, total = 0;
#define CHECK(c, msg, ...) do { ++total; if (!(c)) { ++fails; printf("FAIL: " msg "\n", ##__VA_ARGS__); } else printf("ok:   " msg "\n", ##__VA_ARGS__); } while (0)
static const double FS = 44100;

static std::vector<float> sine(double f, double sec, double amp = 0.5) {
    std::vector<float> v(size_t(FS * sec)); for (size_t i = 0; i < v.size(); ++i) v[i] = float(amp * std::sin(2 * M_PI * f * i / FS)); return v;
}
static double rms(const float* x, size_t a, size_t b) { double s = 0; for (size_t i = a; i < b; ++i) s += double(x[i]) * x[i]; return std::sqrt(s / double(b - a)); }
static double gainDb(Biquad& bq, double f) {  // steady-state gain of a filter at frequency f
    bq.reset(); auto x = sine(f, 1.0); for (auto& s : x) s = bq.process(s);
    return 20 * std::log10(rms(x.data(), x.size() / 2, x.size()) / rms(sine(f, 1.0).data(), 22050, 44100));
}
static std::vector<float> clicks(double bpm, double sec) {
    std::vector<float> v(size_t(FS * sec), 0.f); const double step = FS * 60 / bpm;
    for (double p = 0; p < v.size() - 300; p += step) for (int i = 0; i < 220; ++i) v[size_t(p) + i] += float(0.8 * std::sin(2 * M_PI * 1000 * i / FS) * std::exp(-i / 40.0));
    return v;
}

int main() {
    // Biquad
    Biquad b; b.set(designBiquad(FilterType::LowPass, FS, 1000, 0.707, 0));
    double g100 = gainDb(b, 100), g10k = gainDb(b, 10000);
    CHECK(std::fabs(g100) < 0.2, "LPF 1k passes 100 Hz (%.2f dB)", g100);
    CHECK(g10k < -30, "LPF 1k attenuates 10 kHz (%.1f dB)", g10k);
    b.set(designBiquad(FilterType::HighPass, FS, 1000, 0.707, 0));
    double h100 = gainDb(b, 100), h10k = gainDb(b, 10000);
    CHECK(h100 < -30 && std::fabs(h10k) < 0.2, "HPF 1k: 100 Hz %.1f dB, 10 kHz %.2f dB", h100, h10k);
    b.set(designBiquad(FilterType::Peaking, FS, 1000, 1.41, 12));
    double pk = gainDb(b, 1000);
    CHECK(std::fabs(pk - 12) < 0.3, "Peaking +12 dB @1k measures %.2f dB", pk);
    b.set(designBiquad(FilterType::LowShelf, FS, 120, 0.707, 9));
    double ls = gainDb(b, 40), lsHi = gainDb(b, 5000);
    CHECK(std::fabs(ls - 9) < 0.7 && std::fabs(lsHi) < 0.3, "LowShelf +9 dB: 40 Hz %.2f dB, 5 kHz %.2f dB", ls, lsHi);

    // 10-band EQ: +12 dB at 1 kHz band only
    GraphicEq10 eq; eq.prepare(FS); eq.setGainDb(5, 12);
    auto xl = sine(1000, 1.0), xr = xl; eq.process(xl.data(), xr.data(), int(xl.size()));
    double eg = 20 * std::log10(rms(xl.data(), 22050, 44100) / rms(sine(1000, 1).data(), 22050, 44100));
    CHECK(std::fabs(eg - 12) < 0.3, "10-band EQ band 6 +12 dB measures %.2f dB", eg);

    // Reverb
    {
        Reverb rv; rv.prepare(FS); rv.setParams(0.9f, 0.3f, 1.f, 0.f, 1.f, 0.f);
        const int n = int(FS * 4); std::vector<float> l(n, 0.f), r(n, 0.f); l[0] = r[0] = 1.f;
        rv.process(l.data(), r.data(), n);
        bool finite = true; for (int i = 0; i < n; ++i) if (!std::isfinite(l[i]) || !std::isfinite(r[i])) finite = false;
        double early = rms(l.data(), 0, 44100), late = rms(l.data(), 3 * 44100, 4 * 44100), mid = rms(l.data(), 22050, 33075);
        CHECK(finite, "Reverb output finite");
        CHECK(mid > 1e-5, "Reverb has audible tail at 0.5 s (rms %.2e)", mid);
        CHECK(late < early * 0.5, "Reverb decays (0-1 s rms %.2e -> 3-4 s rms %.2e)", early, late);
        Reverb pd; pd.prepare(FS); pd.setParams(0.8f, 0.5f, 1.f, 0.f, 1.f, 100.f);
        std::vector<float> a(n, 0.f), c(n, 0.f); a[0] = c[0] = 1.f; pd.process(a.data(), c.data(), n);
        CHECK(rms(a.data(), 0, 4400) < 1e-9 && rms(a.data(), 4400, 12000) > 1e-6, "Pre-delay 100 ms holds wet signal back");
        Reverb dry; dry.prepare(FS); dry.setParams(0.8f, 0.5f, 0.f, 1.f, 1.f, 0.f);
        auto s = sine(440, 0.2), s2 = s; auto t = s; dry.process(s.data(), s2.data(), int(s.size()));
        double md = 0; for (size_t i = 0; i < s.size(); ++i) md = std::max(md, double(std::fabs(s[i] - t[i])));
        CHECK(md < 1e-7, "wet=0/dry=1 is transparent (max diff %.1e)", md);
    }

    // Varispeed
    {
        auto x = sine(440, 2.0); auto y = varispeed(x, 0.8);
        CHECK(std::abs(double(y.size()) - 110250.0) < 2, "Varispeed 0.8x length %zu (expect 110250)", y.size());
        int up = 0; for (size_t i = 1; i < y.size(); ++i) if (y[i - 1] < 0 && y[i] >= 0) ++up;
        double f = up / (double(y.size()) / FS);
        CHECK(std::fabs(f - 352) < 1.5, "Varispeed 0.8x: 440 Hz -> %.1f Hz (expect 352)", f);
    }

    // BPM
    for (double bpm : {90.0, 120.0, 140.0}) {
        auto c = clicks(bpm, 20); auto r = detectBpm(c.data(), c.size(), FS);
        CHECK(std::fabs(r.bpm - bpm) < 1.5, "BPM click track %.0f detected as %.2f (conf %.1f)", bpm, r.bpm, r.confidence);
    }
    {   // survives varispeed: 120 BPM at 0.85x -> 102 BPM
        auto c = varispeed(clicks(120, 24), 0.85); auto r = detectBpm(c.data(), c.size(), FS);
        CHECK(std::fabs(r.bpm - 102) < 1.5, "BPM after 0.85x slow-down: %.2f (expect 102)", r.bpm);
    }

    // Auto-DJ slowed+reverb end-to-end (offline, int16)
    {
        auto m = sine(220, 3.0, 0.5); std::vector<int16_t> st(m.size() * 2);
        for (size_t i = 0; i < m.size(); ++i) st[2 * i] = st[2 * i + 1] = int16_t(m[i] * 32767);
        SlowedReverbParams p; p.rate = 0.8; p.bassDb = 6; p.trebleDb = -3;
        auto out = renderInt16(st.data(), m.size(), FS, p);
        int pk2 = 0; for (auto v : out) pk2 = std::max(pk2, std::abs(int(v)));
        size_t expect = size_t(m.size() / 0.8) + size_t(FS * 2.5);
        CHECK(pk2 > 3000 && pk2 <= 32767, "render peak %d in range", pk2);
        CHECK(std::abs(double(out.size() / 2) - double(expect)) < 3, "render length %zu frames (expect %zu incl. reverb tail)", out.size() / 2, expect);
        double rIn = 0, rOut = 0; for (auto v : st) rIn += double(v) * v; for (size_t i = 0; i < size_t(FS * 2); ++i) rOut += double(out[i]) * out[i];
        rIn = std::sqrt(rIn / st.size()); rOut = std::sqrt(rOut / (FS * 2));
        CHECK(std::fabs(20 * std::log10(rOut / rIn)) < 4.0, "loudness stays within 4 dB of the input (%.2f dB)", 20 * std::log10(rOut / rIn));
    }

    // Key detection
    {
        auto chord = [&](std::initializer_list<double> fr, double sec) {
            std::vector<float> v(size_t(FS * sec), 0.f);
            for (double f : fr) for (int h = 1; h <= 3; ++h) for (size_t i = 0; i < v.size(); ++i) v[i] += float(0.2 / h * std::sin(2 * M_PI * f * h * i / FS));
            return v; };
        auto c = chord({261.63, 329.63, 392.00}, 6); auto k = detectKey(c.data(), c.size(), FS);
        CHECK(k.tonic == 0 && !k.minor, "Key of C-E-G chord: tonic %d minor %d (expect C major)", k.tonic, k.minor);
        auto a = chord({220.0, 261.63, 329.63}, 6); auto k2 = detectKey(a.data(), a.size(), FS);
        CHECK(k2.tonic == 9 && k2.minor, "Key of A-C-E chord: tonic %d minor %d (expect A minor)", k2.tonic, k2.minor);
        auto d = chord({293.66, 369.99, 440.0}, 6); auto k3 = detectKey(d.data(), d.size(), FS);
        CHECK(k3.tonic == 2 && !k3.minor, "Key of D-F#-A chord: tonic %d minor %d (expect D major)", k3.tonic, k3.minor);
    }

    // Track analysis
    {
        auto toSt = [&](const std::vector<float>& m) { std::vector<int16_t> s(m.size() * 2); for (size_t i = 0; i < m.size(); ++i) s[2*i] = s[2*i+1] = int16_t(m[i] * 32767); return s; };
        auto lo = toSt(sine(60, 6, 0.5)); auto pl = analyzeTrack(lo.data(), lo.size() / 2, FS);
        auto hi = toSt(sine(8000, 6, 0.5)); auto ph = analyzeTrack(hi.data(), hi.size() / 2, FS);
        CHECK(pl.bassRatio > 0.9 && pl.brightRatio < 0.01, "60 Hz tone: bass %.2f bright %.3f", pl.bassRatio, pl.brightRatio);
        CHECK(ph.brightRatio > 0.9 && ph.bassRatio < 0.01, "8 kHz tone: bright %.2f bass %.3f", ph.brightRatio, ph.bassRatio);
        CHECK(std::fabs(pl.rmsDb - (-9.0)) < 0.5 && std::fabs(pl.crestDb - 3.0) < 0.5, "sine level: rms %.1f dB crest %.1f dB", pl.rmsDb, pl.crestDb);
    }

    printf("\n%d/%d checks passed\n", total - fails, total);
    return fails ? 1 : 0;
}
