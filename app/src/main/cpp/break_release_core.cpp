#include "break_release_core.h"
#include "dsp_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {

constexpr std::array<int, 3> kDivisions{2, 4, 8};

std::size_t wrapIndex(long long value, std::size_t length) noexcept {
    const auto signedLength = static_cast<long long>(length);
    const auto wrapped = value % signedLength;
    return static_cast<std::size_t>(wrapped < 0 ? wrapped + signedLength : wrapped);
}

} // namespace

BreakReleaseCore::BreakReleaseCore(int sampleRate) noexcept
    : sampleRate_(std::clamp(sampleRate, 8000, 192000)) {}

void BreakReleaseCore::reset() noexcept {
    delay_.fill(0.0f);
    history_.fill(0.0f);
    loop_.fill(0.0f);
    delayWrite_ = 0U;
    historyWrite_ = 0U;
    historyCount_ = 0U;
    loopLength_ = 0U;
    loopWrite_ = 0U;
    loopRead_ = 0U;
    loopReady_ = false;
    gateEnvelope_ = 1.0f;
    gateFrame_ = 0U;
    releaseMode_ = static_cast<ReleaseFx>(0);
    releaseTotal_ = releaseRemaining_ = 0U;
    lastDelayFrames_ = releaseDelayFrames_ = 1U;
    previousMode_ = mode_;
}

void BreakReleaseCore::configure(BreakMode mode, float amount, int divisionIndex, int bpm, float feedback) noexcept {
    if (static_cast<int>(mode) < 0 || static_cast<int>(mode) > 6) mode = BreakMode::Off;
    mode_ = mode;
    amount_ = std::isfinite(amount) ? std::clamp(amount, 0.0f, 1.0f) : 0.0f;
    feedback_ = std::isfinite(feedback) ? std::clamp(feedback, 0.0f, 0.95f) : 0.35f;
    divisionIndex_ = std::clamp(divisionIndex, 0, 2);
    bpm_ = std::clamp(bpm, 40, 240);
    if (mode_ != previousMode_) {
        resetLoop();
        previousMode_ = mode_;
    }
}

void BreakReleaseCore::triggerRelease(ReleaseFx mode) noexcept {
    if (mode != ReleaseFx::EchoOut && mode != ReleaseFx::Brake && mode != ReleaseFx::Backspin) return;
    releaseMode_ = mode;
    releaseTotal_ = static_cast<std::size_t>(sampleRate_) * (mode == ReleaseFx::EchoOut ? 1200U : 420U) / 1000U;
    releaseRemaining_ = releaseTotal_;
    releaseDelayFrames_ = lastDelayFrames_;
    releaseStep_ = 1.0;
    if (historyCount_ > 1U) {
        if (mode == ReleaseFx::Backspin) {
            releaseCursor_ = static_cast<double>(wrapIndex(static_cast<long long>(historyWrite_) - 1LL, kHistoryFrames));
            releaseStep_ = -1.0;
        } else {
            const auto available = std::min(historyCount_, static_cast<std::size_t>(sampleRate_) * 320U / 1000U);
            releaseCursor_ = static_cast<double>(wrapIndex(static_cast<long long>(historyWrite_) -
                static_cast<long long>(available), kHistoryFrames));
        }
    }
}

StereoFrame BreakReleaseCore::readHistory(double frame) const noexcept {
    const auto first = static_cast<std::size_t>(frame) % kHistoryFrames;
    const auto second = (first + 1U) % kHistoryFrames;
    const float fraction = static_cast<float>(frame - std::floor(frame));
    const float leftA = history_[first * 2U];
    const float rightA = history_[first * 2U + 1U];
    const float leftB = history_[second * 2U];
    const float rightB = history_[second * 2U + 1U];
    return {leftA + (leftB - leftA) * fraction, rightA + (rightB - rightA) * fraction};
}

StereoFrame BreakReleaseCore::processEcho(float left, float right, bool reverb) noexcept {
    const auto beats = static_cast<float>(kDivisions[static_cast<std::size_t>(divisionIndex_)]);
    const auto requestedDelay = static_cast<std::size_t>(static_cast<float>(sampleRate_) * 60.0f /
        static_cast<float>(bpm_) / beats);
    const auto delayFrames = std::clamp<std::size_t>(requestedDelay, 1U, kDelayFrames - 1U);
    lastDelayFrames_ = delayFrames;
    const auto read = (delayWrite_ + kDelayFrames - delayFrames) % kDelayFrames;
    const float delayedLeft = delay_[read * 2U];
    const float delayedRight = delay_[read * 2U + 1U];
    float wetLeft = delayedLeft;
    float wetRight = delayedRight;
    const float feedback = 0.08f + feedback_ * (reverb ? 0.82f : 0.9f);
    if (reverb) {
        const auto secondDelay = std::max<std::size_t>(1U, delayFrames * 3U / 4U);
        const auto secondRead = (delayWrite_ + kDelayFrames - secondDelay) % kDelayFrames;
        const float alternateLeft = delay_[secondRead * 2U];
        const float alternateRight = delay_[secondRead * 2U + 1U];
        wetLeft = 0.64f * delayedLeft + 0.36f * alternateRight;
        wetRight = 0.64f * delayedRight + 0.36f * alternateLeft;
    }
    delay_[delayWrite_ * 2U] = left + wetLeft * feedback;
    delay_[delayWrite_ * 2U + 1U] = right + wetRight * feedback;
    delayWrite_ = (delayWrite_ + 1U) % kDelayFrames;
    const float wet = 0.15f + amount_ * 0.75f;
    return {left * (1.0f - wet) + wetLeft * wet, right * (1.0f - wet) + wetRight * wet};
}

StereoFrame BreakReleaseCore::processRelease(float left, float right) noexcept {
    if (releaseRemaining_ == 0U) return {left, right};
    const auto elapsed = releaseTotal_ - releaseRemaining_;
    const float attack = std::min(1.0f, static_cast<float>(elapsed + 1U) / (static_cast<float>(sampleRate_) * 0.008f));
    const float tail = std::min(1.0f, static_cast<float>(releaseRemaining_) / (static_cast<float>(sampleRate_) * 0.030f));
    const float blend = attack * tail;
    StereoFrame released{};
    if (releaseMode_ == ReleaseFx::EchoOut) {
        const auto read = (delayWrite_ + kDelayFrames - releaseDelayFrames_) % kDelayFrames;
        released = {delay_[read * 2U], delay_[read * 2U + 1U]};
        delay_[delayWrite_ * 2U] = released.left * 0.68f;
        delay_[delayWrite_ * 2U + 1U] = released.right * 0.68f;
        delayWrite_ = (delayWrite_ + 1U) % kDelayFrames;
    } else {
        released = readHistory(releaseCursor_);
        const float progress = static_cast<float>(elapsed) / static_cast<float>(std::max<std::size_t>(releaseTotal_, 1U));
        const float slow = std::max(0.0f, 1.0f - progress);
        releaseCursor_ += releaseStep_ * slow;
        if (releaseCursor_ < 0.0) releaseCursor_ += static_cast<double>(kHistoryFrames);
        else if (releaseCursor_ >= static_cast<double>(kHistoryFrames)) releaseCursor_ -= static_cast<double>(kHistoryFrames);
    }
    const float fade = releaseMode_ == ReleaseFx::EchoOut
        ? static_cast<float>(releaseRemaining_) / static_cast<float>(std::max<std::size_t>(releaseTotal_, 1U))
        : 1.0f;
    released.left *= fade;
    released.right *= fade;
    if (--releaseRemaining_ == 0U) {
        releaseMode_ = static_cast<ReleaseFx>(0);
        releaseTotal_ = 0U;
    }
    return {left * (1.0f - blend) + released.left * blend,
            right * (1.0f - blend) + released.right * blend};
}

void BreakReleaseCore::resetLoop() noexcept {
    loopLength_ = 0U;
    loopWrite_ = 0U;
    loopRead_ = 0U;
    loopReady_ = false;
}

StereoFrame BreakReleaseCore::process(float left, float right) noexcept {
    if (releaseRemaining_ > 0U) return processRelease(left, right);
    history_[historyWrite_ * 2U] = left;
    history_[historyWrite_ * 2U + 1U] = right;
    historyWrite_ = (historyWrite_ + 1U) % kHistoryFrames;
    historyCount_ = std::min(historyCount_ + 1U, kHistoryFrames);

    StereoFrame output{left, right};
    if (mode_ == BreakMode::Echo) output = processEcho(left, right, false);
    else if (mode_ == BreakMode::Reverb) output = processEcho(left, right, true);
    else if (mode_ == BreakMode::Gate) {
        const auto beatFrames = static_cast<std::size_t>(sampleRate_) * 60U / static_cast<std::size_t>(bpm_);
        const auto period = std::max<std::size_t>(1U, beatFrames / 4U);
        const float openRatio = 0.85f - amount_ * 0.55f;
        const float target = static_cast<float>(gateFrame_ % period) < static_cast<float>(period) * openRatio ? 1.0f : 0.0f;
        const float coefficient = target > gateEnvelope_ ? 0.90f : 0.96f;
        gateEnvelope_ = coefficient * gateEnvelope_ + (1.0f - coefficient) * target;
        output = {left * gateEnvelope_, right * gateEnvelope_};
        ++gateFrame_;
    } else if (mode_ == BreakMode::Stutter || mode_ == BreakMode::Roll || mode_ == BreakMode::ReverseRoll) {
        const auto beats = static_cast<float>(kDivisions[static_cast<std::size_t>(divisionIndex_)]);
        const auto requested = static_cast<std::size_t>(static_cast<float>(sampleRate_) * 60.0f /
            static_cast<float>(bpm_) / beats / (mode_ == BreakMode::Roll ? 2.0f : 1.0f));
        const auto length = std::clamp<std::size_t>(requested, 32U, kMaxLoopFrames);
        if (length != loopLength_) resetLoop();
        loopLength_ = length;
        if (!loopReady_) {
            loop_[loopWrite_ * 2U] = left;
            loop_[loopWrite_ * 2U + 1U] = right;
            if (++loopWrite_ >= loopLength_) {
                loopReady_ = true;
                loopRead_ = 0U;
            }
        } else {
            const auto source = mode_ == BreakMode::ReverseRoll
                ? (loopLength_ - 1U - loopRead_) : loopRead_;
            const float capturedLeft = loop_[source * 2U];
            const float capturedRight = loop_[source * 2U + 1U];
            output = {left * (1.0f - amount_) + capturedLeft * amount_,
                      right * (1.0f - amount_) + capturedRight * amount_};
            loopRead_ = (loopRead_ + 1U) % loopLength_;
        }
    }
    return processRelease(output.left, output.right);
}

} // namespace djfx
