#pragma once

#include <atomic>

namespace djfx {

struct StereoFrame;

class ThreeBandIsolator final {
public:
    explicit ThreeBandIsolator(int sampleRate) noexcept;

    struct Biquad {
        float b0 = 0.0f;
        float b1 = 0.0f;
        float b2 = 0.0f;
        float a1 = 0.0f;
        float a2 = 0.0f;
        float z1 = 0.0f;
        float z2 = 0.0f;
        float process(float input) noexcept;
    };
    void setParameters(bool enabled, float lowGain, float midGain, float highGain) noexcept;
    void beginBlock() noexcept;
    StereoFrame process(float left, float right) noexcept;
    void reset() noexcept;

private:
    static Biquad lowPass(float sampleRate, float cutoff) noexcept;
    static Biquad highPass(float sampleRate, float cutoff) noexcept;
    int sampleRate_;
    Biquad lowLeft1_, lowLeft2_, lowRight1_, lowRight2_;
    Biquad midHighLeft1_, midHighLeft2_, midHighRight1_, midHighRight2_;
    Biquad midLowLeft1_, midLowLeft2_, midLowRight1_, midLowRight2_;
    Biquad highLeft1_, highLeft2_, highRight1_, highRight2_;
    float lowGain_ = 1.0f;
    float midGain_ = 1.0f;
    float highGain_ = 1.0f;
    float targetLowGain_ = 1.0f;
    float targetMidGain_ = 1.0f;
    float targetHighGain_ = 1.0f;
    std::atomic<bool> requestedEnabled_{false};
    std::atomic<float> requestedLowGain_{1.0f};
    std::atomic<float> requestedMidGain_{1.0f};
    std::atomic<float> requestedHighGain_{1.0f};
};

} // namespace djfx
