#pragma once

#include <atomic>
#include <cstddef>
#include <vector>

namespace djfx {

enum class FxType : int { LowPass = 0, HighPass = 1, Echo = 2 };

struct StereoFrame {
    float left;
    float right;
};

class DspCore final {
public:
    explicit DspCore(int sampleRate);
    void setParameters(FxType type, float wet, float cutoffHz, float delayMs) noexcept;
    void setParameters(FxType type, float amount, float wet, float feedback,
                       float cutoffHz, float delayMs) noexcept;
    void setBypass(bool bypassed) noexcept;
    void beginBlock() noexcept;
    StereoFrame process(float inputLeft, float inputRight) noexcept;
    void reset() noexcept;

    static float limit(float value) noexcept;

private:
    int sampleRate_;
    std::vector<float> delayLeft_;
    std::vector<float> delayRight_;
    std::size_t delayWrite_ = 0;
    float lowLeft_ = 0.0f;
    float lowRight_ = 0.0f;
    float hpPrevInputLeft_ = 0.0f;
    float hpPrevInputRight_ = 0.0f;
    float hpPrevOutputLeft_ = 0.0f;
    float hpPrevOutputRight_ = 0.0f;
    float currentWet_ = 0.0f;
    float targetWet_ = 0.0f;
    float currentAmount_ = 1.0f;
    float targetAmount_ = 1.0f;
    float currentFeedback_ = 0.35f;
    float targetFeedback_ = 0.35f;
    float lowAlpha_ = 0.0f;
    float highAlpha_ = 0.0f;
    float targetCutoffHz_ = 1200.0f;
    float targetDelayMs_ = 375.0f;
    FxType type_ = FxType::LowPass;
    std::atomic<int> requestedType_{static_cast<int>(FxType::LowPass)};
    std::atomic<float> requestedWet_{0.0f};
    std::atomic<float> requestedAmount_{1.0f};
    std::atomic<float> requestedFeedback_{0.35f};
    std::atomic<float> requestedCutoffHz_{1200.0f};
    std::atomic<float> requestedDelayMs_{375.0f};
    std::atomic<bool> requestedBypass_{true};
};

} // namespace djfx
