#include "buildup_core.h"

#include "dsp_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {
constexpr float kPi = 3.14159265358979323846f;
constexpr float kLevelSmoothing = 1.0f / 96.0f;
constexpr float kTableSize = 2048.0f;

float nextNoise(std::uint32_t& state) noexcept {
    state ^= state << 13U;
    state ^= state >> 17U;
    state ^= state << 5U;
    return static_cast<float>(state & 0x00ffffffU) / 8388607.5f - 1.0f;
}
}

BuildupCore::BuildupCore(int sampleRate) noexcept : sampleRate_(std::max(sampleRate, 8000)) {
    for (std::size_t index = 0; index < sineTable_.size(); ++index) {
        sineTable_[index] = std::sin(2.0f * kPi * static_cast<float>(index) / kTableSize);
    }
}

void BuildupCore::setParameters(bool enabled, float progress, float intensity) noexcept {
    requestedEnabled_.store(enabled, std::memory_order_relaxed);
    requestedProgress_.store(std::isfinite(progress) ? std::clamp(progress, 0.0f, 1.0f) : 0.0f,
                             std::memory_order_relaxed);
    requestedIntensity_.store(std::isfinite(intensity) ? std::clamp(intensity, 0.0f, 0.75f) : 0.0f,
                              std::memory_order_relaxed);
}

void BuildupCore::beginBlock(int bpm) noexcept {
    const bool enabled = requestedEnabled_.load(std::memory_order_relaxed);
    progress_ = requestedProgress_.load(std::memory_order_relaxed);
    const float intensity = requestedIntensity_.load(std::memory_order_relaxed);
    targetLevel_ = enabled ? progress_ * intensity : 0.0f;
    const float cutoff = 250.0f + progress_ * 5_000.0f;
    filterAlpha_ = 1.0f - std::exp(-2.0f * kPi * cutoff / static_cast<float>(sampleRate_));
    const int rollSubdivision = 2 << std::min(3, static_cast<int>(progress_ * 4.0f));
    const float beatFrames = static_cast<float>(sampleRate_) * 60.0f /
                             static_cast<float>(std::clamp(bpm, 40, 240));
    rollPeriodFrames_ = std::max<std::size_t>(
        1U, static_cast<std::size_t>(beatFrames / static_cast<float>(rollSubdivision)));
    const float riserFrequency = 90.0f + progress_ * 1_300.0f;
    oscillatorIncrement_ = riserFrequency / static_cast<float>(sampleRate_);
}

StereoFrame BuildupCore::process(float left, float right) noexcept {
    const float inLeft = std::isfinite(left) ? left : 0.0f;
    const float inRight = std::isfinite(right) ? right : 0.0f;
    currentLevel_ += (targetLevel_ - currentLevel_) * kLevelSmoothing;

    if (rollCounter_ >= rollPeriodFrames_) {
        rollCounter_ = 0;
        snareEnvelope_ = 1.0f;
    }
    ++rollCounter_;

    const float rawNoiseLeft = nextNoise(randomLeft_);
    const float rawNoiseRight = nextNoise(randomRight_);
    noiseLeft_ += filterAlpha_ * (rawNoiseLeft - noiseLeft_);
    noiseRight_ += filterAlpha_ * (rawNoiseRight - noiseRight_);

    const auto tableIndex = static_cast<std::size_t>(oscillatorPhase_ * sineTable_.size());
    const auto nextIndex = (tableIndex + 1U) % sineTable_.size();
    const float fraction = oscillatorPhase_ * kTableSize - static_cast<float>(tableIndex);
    const float riser = sineTable_[tableIndex] + (sineTable_[nextIndex] - sineTable_[tableIndex]) * fraction;
    oscillatorPhase_ += oscillatorIncrement_;
    if (oscillatorPhase_ >= 1.0f) oscillatorPhase_ -= 1.0f;
    snareEnvelope_ *= 0.9992f;

    const float leftBuild = currentLevel_ * (noiseLeft_ * 0.18f + riser * 0.10f +
                                          rawNoiseLeft * snareEnvelope_ * 0.22f);
    const float rightBuild = currentLevel_ * (noiseRight_ * 0.18f + riser * 0.10f +
                                           rawNoiseRight * snareEnvelope_ * 0.22f);
    return {DspCore::limit(inLeft + leftBuild), DspCore::limit(inRight + rightBuild)};
}

void BuildupCore::reset() noexcept {
    progress_ = currentLevel_ = targetLevel_ = 0.0f;
    filterAlpha_ = noiseLeft_ = noiseRight_ = 0.0f;
    oscillatorPhase_ = snareEnvelope_ = 0.0f;
    rollPeriodFrames_ = 1;
    rollCounter_ = 0;
    randomLeft_ = 0x13579bdfU;
    randomRight_ = 0x2468ace1U;
}

} // namespace djfx
