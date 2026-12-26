#include "dsp_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kFeedback = 0.35f;
constexpr float kWetSmoothing = 1.0f / 128.0f;
}

DspCore::DspCore(int sampleRate)
    : sampleRate_(std::max(sampleRate, 8000)),
      delayLeft_(static_cast<std::size_t>(std::max(sampleRate_, 8000)) * 2U, 0.0f),
      delayRight_(delayLeft_.size(), 0.0f) {
    beginBlock();
}

void DspCore::setParameters(FxType type, float wet, float cutoffHz, float delayMs) noexcept {
    requestedType_.store(static_cast<int>(type), std::memory_order_relaxed);
    requestedWet_.store(std::isfinite(wet) ? std::clamp(wet, 0.0f, 1.0f) : 0.0f, std::memory_order_relaxed);
    requestedCutoffHz_.store(std::isfinite(cutoffHz)
                                 ? std::clamp(cutoffHz, 25.0f, static_cast<float>(sampleRate_) * 0.45f)
                                 : 1200.0f,
                             std::memory_order_relaxed);
    requestedDelayMs_.store(std::isfinite(delayMs) ? std::clamp(delayMs, 1.0f, 2000.0f) : 375.0f,
                            std::memory_order_relaxed);
}

void DspCore::setBypass(bool bypassed) noexcept {
    requestedBypass_.store(bypassed, std::memory_order_relaxed);
}

void DspCore::beginBlock() noexcept {
    const int requested = requestedType_.load(std::memory_order_relaxed);
    type_ = requested >= 0 && requested <= 2 ? static_cast<FxType>(requested) : FxType::LowPass;
    targetWet_ = requestedBypass_.load(std::memory_order_relaxed)
                     ? 0.0f
                     : requestedWet_.load(std::memory_order_relaxed);
    targetCutoffHz_ = requestedCutoffHz_.load(std::memory_order_relaxed);
    targetDelayMs_ = requestedDelayMs_.load(std::memory_order_relaxed);
    const float cutoff = std::clamp(targetCutoffHz_, 25.0f, static_cast<float>(sampleRate_) * 0.45f);
    const float radians = 2.0f * kPi * cutoff / static_cast<float>(sampleRate_);
    lowAlpha_ = 1.0f - std::exp(-radians);
    highAlpha_ = std::exp(-radians);
}

StereoFrame DspCore::process(float inputLeft, float inputRight) noexcept {
    const float left = std::isfinite(inputLeft) ? inputLeft : 0.0f;
    const float right = std::isfinite(inputRight) ? inputRight : 0.0f;
    currentWet_ += (targetWet_ - currentWet_) * kWetSmoothing;

    float effectedLeft = left;
    float effectedRight = right;
    if (type_ == FxType::LowPass) {
        lowLeft_ += lowAlpha_ * (left - lowLeft_);
        lowRight_ += lowAlpha_ * (right - lowRight_);
        effectedLeft = lowLeft_;
        effectedRight = lowRight_;
    } else if (type_ == FxType::HighPass) {
        const float nextLeft = highAlpha_ * (hpPrevOutputLeft_ + left - hpPrevInputLeft_);
        const float nextRight = highAlpha_ * (hpPrevOutputRight_ + right - hpPrevInputRight_);
        hpPrevInputLeft_ = left;
        hpPrevInputRight_ = right;
        hpPrevOutputLeft_ = nextLeft;
        hpPrevOutputRight_ = nextRight;
        effectedLeft = nextLeft;
        effectedRight = nextRight;
    } else {
        const auto delayFrames = std::clamp<std::size_t>(
            static_cast<std::size_t>(static_cast<float>(sampleRate_) * targetDelayMs_ / 1000.0f),
            1U,
            delayLeft_.size() - 1U);
        const std::size_t readIndex = (delayWrite_ + delayLeft_.size() - delayFrames) % delayLeft_.size();
        effectedLeft = delayLeft_[readIndex];
        effectedRight = delayRight_[readIndex];
        delayLeft_[delayWrite_] = left + effectedLeft * kFeedback;
        delayRight_[delayWrite_] = right + effectedRight * kFeedback;
        delayWrite_ = (delayWrite_ + 1U) % delayLeft_.size();
    }

    return {limit(left * (1.0f - currentWet_) + effectedLeft * currentWet_),
            limit(right * (1.0f - currentWet_) + effectedRight * currentWet_)};
}

void DspCore::reset() noexcept {
    std::fill(delayLeft_.begin(), delayLeft_.end(), 0.0f);
    std::fill(delayRight_.begin(), delayRight_.end(), 0.0f);
    delayWrite_ = 0;
    lowLeft_ = 0.0f;
    lowRight_ = 0.0f;
    hpPrevInputLeft_ = 0.0f;
    hpPrevInputRight_ = 0.0f;
    hpPrevOutputLeft_ = 0.0f;
    hpPrevOutputRight_ = 0.0f;
    currentWet_ = 0.0f;
}

float DspCore::limit(float value) noexcept {
    if (!std::isfinite(value)) return 0.0f;
    constexpr float threshold = 0.92f;
    constexpr float knee = 0.08f;
    const float magnitude = std::abs(value);
    if (magnitude <= threshold) return value;
    const float over = magnitude - threshold;
    const float softened = threshold + knee * over / (knee + over);
    return std::copysign(std::min(softened, 0.999f), value);
}

} // namespace djfx
