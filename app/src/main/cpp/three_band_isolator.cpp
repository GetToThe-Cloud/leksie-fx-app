#include "three_band_isolator.h"

#include "dsp_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kButterworthQ = 0.70710678118f;
constexpr float kGainSmoothing = 1.0f / 96.0f;

ThreeBandIsolator::Biquad makeBiquad(float sampleRate, float cutoff, bool highPass) noexcept {
    const float safeCutoff = std::clamp(cutoff, 20.0f, sampleRate * 0.42f);
    const float omega = 2.0f * kPi * safeCutoff / sampleRate;
    const float cosine = std::cos(omega);
    const float alpha = std::sin(omega) / (2.0f * kButterworthQ);
    const float a0 = 1.0f + alpha;
    ThreeBandIsolator::Biquad filter;
    if (highPass) {
        filter.b0 = ((1.0f + cosine) * 0.5f) / a0;
        filter.b1 = -(1.0f + cosine) / a0;
        filter.b2 = filter.b0;
    } else {
        filter.b0 = ((1.0f - cosine) * 0.5f) / a0;
        filter.b1 = (1.0f - cosine) / a0;
        filter.b2 = filter.b0;
    }
    filter.a1 = (-2.0f * cosine) / a0;
    filter.a2 = (1.0f - alpha) / a0;
    return filter;
}
}

float ThreeBandIsolator::Biquad::process(float input) noexcept {
    const float output = b0 * input + z1;
    z1 = b1 * input - a1 * output + z2;
    z2 = b2 * input - a2 * output;
    if (!std::isfinite(output) || !std::isfinite(z1) || !std::isfinite(z2)) {
        z1 = 0.0f;
        z2 = 0.0f;
        return 0.0f;
    }
    return output;
}

ThreeBandIsolator::Biquad ThreeBandIsolator::lowPass(float sampleRate, float cutoff) noexcept {
    return makeBiquad(sampleRate, cutoff, false);
}

ThreeBandIsolator::Biquad ThreeBandIsolator::highPass(float sampleRate, float cutoff) noexcept {
    return makeBiquad(sampleRate, cutoff, true);
}

ThreeBandIsolator::ThreeBandIsolator(int sampleRate) noexcept
    : sampleRate_(std::max(sampleRate, 8000)),
      lowLeft1_(lowPass(static_cast<float>(sampleRate_), 250.0f)),
      lowLeft2_(lowPass(static_cast<float>(sampleRate_), 250.0f)),
      lowRight1_(lowPass(static_cast<float>(sampleRate_), 250.0f)),
      lowRight2_(lowPass(static_cast<float>(sampleRate_), 250.0f)),
      midHighLeft1_(highPass(static_cast<float>(sampleRate_), 250.0f)),
      midHighLeft2_(highPass(static_cast<float>(sampleRate_), 250.0f)),
      midHighRight1_(highPass(static_cast<float>(sampleRate_), 250.0f)),
      midHighRight2_(highPass(static_cast<float>(sampleRate_), 250.0f)),
      midLowLeft1_(lowPass(static_cast<float>(sampleRate_), 2500.0f)),
      midLowLeft2_(lowPass(static_cast<float>(sampleRate_), 2500.0f)),
      midLowRight1_(lowPass(static_cast<float>(sampleRate_), 2500.0f)),
      midLowRight2_(lowPass(static_cast<float>(sampleRate_), 2500.0f)),
      highLeft1_(highPass(static_cast<float>(sampleRate_), 2500.0f)),
      highLeft2_(highPass(static_cast<float>(sampleRate_), 2500.0f)),
      highRight1_(highPass(static_cast<float>(sampleRate_), 2500.0f)),
      highRight2_(highPass(static_cast<float>(sampleRate_), 2500.0f)) {}

void ThreeBandIsolator::setParameters(bool enabled, float lowGain, float midGain, float highGain) noexcept {
    const auto safeGain = [](float value) {
        return std::isfinite(value) ? std::clamp(value, 0.0f, 1.9952623f) : 1.0f;
    };
    requestedEnabled_.store(enabled, std::memory_order_relaxed);
    requestedLowGain_.store(safeGain(lowGain), std::memory_order_relaxed);
    requestedMidGain_.store(safeGain(midGain), std::memory_order_relaxed);
    requestedHighGain_.store(safeGain(highGain), std::memory_order_relaxed);
}

void ThreeBandIsolator::beginBlock() noexcept {
    const bool enabled = requestedEnabled_.load(std::memory_order_relaxed);
    targetLowGain_ = enabled ? requestedLowGain_.load(std::memory_order_relaxed) : 1.0f;
    targetMidGain_ = enabled ? requestedMidGain_.load(std::memory_order_relaxed) : 1.0f;
    targetHighGain_ = enabled ? requestedHighGain_.load(std::memory_order_relaxed) : 1.0f;
}

StereoFrame ThreeBandIsolator::process(float left, float right) noexcept {
    const float inLeft = std::isfinite(left) ? left : 0.0f;
    const float inRight = std::isfinite(right) ? right : 0.0f;
    lowGain_ += (targetLowGain_ - lowGain_) * kGainSmoothing;
    midGain_ += (targetMidGain_ - midGain_) * kGainSmoothing;
    highGain_ += (targetHighGain_ - highGain_) * kGainSmoothing;

    const float lowL = lowLeft2_.process(lowLeft1_.process(inLeft));
    const float lowR = lowRight2_.process(lowRight1_.process(inRight));
    const float midHighL = midHighLeft2_.process(midHighLeft1_.process(inLeft));
    const float midHighR = midHighRight2_.process(midHighRight1_.process(inRight));
    const float midL = midLowLeft2_.process(midLowLeft1_.process(midHighL));
    const float midR = midLowRight2_.process(midLowRight1_.process(midHighR));
    const float highL = highLeft2_.process(highLeft1_.process(inLeft));
    const float highR = highRight2_.process(highRight1_.process(inRight));
    return {DspCore::limit(lowL * lowGain_ + midL * midGain_ + highL * highGain_),
            DspCore::limit(lowR * lowGain_ + midR * midGain_ + highR * highGain_)};
}

void ThreeBandIsolator::reset() noexcept {
    lowLeft1_.z1 = lowLeft1_.z2 = lowLeft2_.z1 = lowLeft2_.z2 = 0.0f;
    lowRight1_.z1 = lowRight1_.z2 = lowRight2_.z1 = lowRight2_.z2 = 0.0f;
    midHighLeft1_.z1 = midHighLeft1_.z2 = midHighLeft2_.z1 = midHighLeft2_.z2 = 0.0f;
    midHighRight1_.z1 = midHighRight1_.z2 = midHighRight2_.z1 = midHighRight2_.z2 = 0.0f;
    midLowLeft1_.z1 = midLowLeft1_.z2 = midLowLeft2_.z1 = midLowLeft2_.z2 = 0.0f;
    midLowRight1_.z1 = midLowRight1_.z2 = midLowRight2_.z1 = midLowRight2_.z2 = 0.0f;
    highLeft1_.z1 = highLeft1_.z2 = highLeft2_.z1 = highLeft2_.z2 = 0.0f;
    highRight1_.z1 = highRight1_.z2 = highRight2_.z1 = highRight2_.z2 = 0.0f;
    lowGain_ = midGain_ = highGain_ = 1.0f;
}

} // namespace djfx
