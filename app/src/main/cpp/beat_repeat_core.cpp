#include "beat_repeat_core.h"

#include "dsp_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {
constexpr float kMixSmoothing = 1.0f / 64.0f;
}

BeatRepeatCore::BeatRepeatCore(int sampleRate)
    : sampleRate_(std::max(sampleRate, 8000)),
      leftRing_(static_cast<std::size_t>(std::max(sampleRate_, 8000)) * 2U, 0.0f),
      rightRing_(leftRing_.size(), 0.0f) {}

void BeatRepeatCore::setParameters(bool enabled, int divisionIndex) noexcept {
    requestedDivision_.store(std::clamp(divisionIndex, 0, 4), std::memory_order_relaxed);
    requestedEnabled_.store(enabled, std::memory_order_relaxed);
}

void BeatRepeatCore::beginBlock(int bpm) noexcept {
    const bool requested = requestedEnabled_.load(std::memory_order_relaxed);
    const int division = requestedDivision_.load(std::memory_order_relaxed);
    const int safeBpm = std::clamp(bpm, 40, 240);
    const float beatFrames = static_cast<float>(sampleRate_) * 60.0f / static_cast<float>(safeBpm);
    const auto nextWindow = std::clamp<std::size_t>(
        static_cast<std::size_t>(beatFrames / static_cast<float>(1 << division)),
        1U, leftRing_.size() - 1U);

    if (!requested) {
        active_ = false;
    } else {
        if (nextWindow != windowFrames_) active_ = false;
        windowFrames_ = nextWindow;
        if (!active_ && historyFrames_ >= windowFrames_) {
            playbackStart_ = (writeIndex_ + leftRing_.size() - windowFrames_) % leftRing_.size();
            playbackOffset_ = 0;
            active_ = true;
        }
    }
}

StereoFrame BeatRepeatCore::process(float left, float right) noexcept {
    const float inLeft = std::isfinite(left) ? left : 0.0f;
    const float inRight = std::isfinite(right) ? right : 0.0f;
    const float targetMix = active_ ? 1.0f : 0.0f;
    mix_ += (targetMix - mix_) * kMixSmoothing;

    if (active_) {
        const auto readIndex = (playbackStart_ + playbackOffset_) % leftRing_.size();
        lastRepeatLeft_ = leftRing_[readIndex];
        lastRepeatRight_ = rightRing_[readIndex];
        playbackOffset_ = (playbackOffset_ + 1U) % windowFrames_;
    } else {
        leftRing_[writeIndex_] = inLeft;
        rightRing_[writeIndex_] = inRight;
        writeIndex_ = (writeIndex_ + 1U) % leftRing_.size();
        historyFrames_ = std::min(historyFrames_ + 1U, leftRing_.size());
    }

    return {DspCore::limit(inLeft * (1.0f - mix_) + lastRepeatLeft_ * mix_),
            DspCore::limit(inRight * (1.0f - mix_) + lastRepeatRight_ * mix_)};
}

void BeatRepeatCore::reset() noexcept {
    std::fill(leftRing_.begin(), leftRing_.end(), 0.0f);
    std::fill(rightRing_.begin(), rightRing_.end(), 0.0f);
    writeIndex_ = historyFrames_ = playbackStart_ = playbackOffset_ = 0;
    windowFrames_ = 1;
    active_ = false;
    mix_ = lastRepeatLeft_ = lastRepeatRight_ = 0.0f;
}

} // namespace djfx
