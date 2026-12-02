// Freeverb-style stereo reverb with pre-delay. Buffers allocated in prepare(); process() is allocation-free.
#pragma once
#include <vector>
#include <cmath>
#include <algorithm>
namespace mixdj {

class Reverb {
public:
    void prepare(double fs, double maxPreDelayMs = 250.0) {
        static const int combT[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        static const int apT[4] = {556, 441, 341, 225};
        const double k = fs / 44100.0;
        for (int ch = 0; ch < 2; ++ch) {
            const int spread = ch ? 23 : 0;
            for (int i = 0; i < 8; ++i) comb_[ch][i] = Comb{std::vector<float>(int((combT[i] + spread) * k) + 1, 0.f)};
            for (int i = 0; i < 4; ++i) ap_[ch][i] = Allpass{std::vector<float>(int((apT[i] + spread) * k) + 1, 0.f)};
            pre_[ch].assign(size_t(fs * maxPreDelayMs / 1000.0) + 2, 0.f);
        }
        preIdx_ = 0; fs_ = fs; maxPre_ = int(pre_[0].size()) - 1;
        setParams(0.7f, 0.5f, 0.3f, 1.0f, 1.0f, 0.f);
    }
    // roomSize/damping/wet/dry/width in 0..1, preDelayMs in ms
    void setParams(float room, float damp, float wet, float dry, float width, float preMs) {
        feedback_ = std::clamp(room, 0.f, 1.f) * 0.28f + 0.7f;
        damp1_ = std::clamp(damp, 0.f, 1.f) * 0.4f; damp2_ = 1.f - damp1_;
        wet1_ = wet * 3.f * (width * 0.5f + 0.5f); wet2_ = wet * 3.f * ((1.f - width) * 0.5f); dry_ = dry;
        preSamples_ = std::clamp(int(preMs * fs_ / 1000.0), 0, maxPre_);
    }
    void reset() {
        for (int ch = 0; ch < 2; ++ch) {
            for (auto& c : comb_[ch]) { std::fill(c.buf.begin(), c.buf.end(), 0.f); c.store = 0; }
            for (auto& a : ap_[ch]) std::fill(a.buf.begin(), a.buf.end(), 0.f);
            std::fill(pre_[ch].begin(), pre_[ch].end(), 0.f);
        }
    }
    void process(float* l, float* r, int n) {
        const int psz = int(pre_[0].size());
        for (int i = 0; i < n; ++i) {
            const float inL = l[i], inR = r[i];
            pre_[0][preIdx_] = inL; pre_[1][preIdx_] = inR;
            int rd = preIdx_ - preSamples_; if (rd < 0) rd += psz;
            const float mono = (pre_[0][rd] + pre_[1][rd]) * 0.015f;
            preIdx_ = (preIdx_ + 1) % psz;
            float out[2] = {0, 0};
            for (int ch = 0; ch < 2; ++ch) {
                for (auto& c : comb_[ch]) {
                    const float o = c.buf[c.idx];
                    c.store = o * damp2_ + c.store * damp1_;
                    c.buf[c.idx] = mono + c.store * feedback_;
                    if (++c.idx >= int(c.buf.size())) c.idx = 0;
                    out[ch] += o;
                }
                for (auto& a : ap_[ch]) {
                    const float b = a.buf[a.idx], x = out[ch];
                    out[ch] = -x + b;
                    a.buf[a.idx] = x + b * 0.5f;
                    if (++a.idx >= int(a.buf.size())) a.idx = 0;
                }
            }
            l[i] = out[0] * wet1_ + out[1] * wet2_ + inL * dry_;
            r[i] = out[1] * wet1_ + out[0] * wet2_ + inR * dry_;
        }
    }
private:
    struct Comb { std::vector<float> buf; int idx = 0; float store = 0; };
    struct Allpass { std::vector<float> buf; int idx = 0; };
    Comb comb_[2][8]; Allpass ap_[2][4]; std::vector<float> pre_[2];
    int preIdx_ = 0, preSamples_ = 0, maxPre_ = 0; double fs_ = 44100;
    float feedback_ = 0.84f, damp1_ = 0.2f, damp2_ = 0.8f, wet1_ = 0, wet2_ = 0, dry_ = 1;
};

}  // namespace mixdj
