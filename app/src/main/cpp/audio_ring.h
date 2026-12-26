#pragma once

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>

namespace djfx {

class StereoRing final {
public:
    static constexpr std::size_t kCapacity = 32768U;
    static constexpr std::size_t kMask = kCapacity - 1U;

    void reset() noexcept {
        writeFrame_.store(0, std::memory_order_relaxed);
        readFrame_.store(0, std::memory_order_relaxed);
        readPosition_ = 0.0;
    }

    std::size_t push(const float* input, int frames) noexcept {
        if (input == nullptr || frames <= 0) return 0;
        const auto write = writeFrame_.load(std::memory_order_relaxed);
        const auto read = readFrame_.load(std::memory_order_acquire);
        const auto occupied = static_cast<std::size_t>(write - read);
        const auto available = occupied < kCapacity ? kCapacity - occupied : 0U;
        const auto count = std::min<std::size_t>(available, static_cast<std::size_t>(frames));
        for (std::size_t frame = 0; frame < count; ++frame) {
            const auto offset = static_cast<std::size_t>((write + frame) & kMask) * 2U;
            samples_[offset] = input[frame * 2U];
            samples_[offset + 1U] = input[frame * 2U + 1U];
        }
        writeFrame_.store(write + count, std::memory_order_release);
        return static_cast<std::size_t>(frames) - count;
    }

    bool popResampled(float& left, float& right, float inputFramesPerOutputFrame) noexcept {
        const auto publishedRead = readFrame_.load(std::memory_order_relaxed);
        const auto write = writeFrame_.load(std::memory_order_acquire);
        if (readPosition_ < static_cast<double>(publishedRead)) {
            readPosition_ = static_cast<double>(publishedRead);
        }

        const auto frame = static_cast<std::uint64_t>(readPosition_);
        if (frame + 1U >= write) return false;

        const float fraction = static_cast<float>(readPosition_ - static_cast<double>(frame));
        const auto offset = static_cast<std::size_t>(frame & kMask) * 2U;
        const auto nextOffset = static_cast<std::size_t>((frame + 1U) & kMask) * 2U;
        const float leftA = samples_[offset];
        const float rightA = samples_[offset + 1U];
        const float leftB = samples_[nextOffset];
        const float rightB = samples_[nextOffset + 1U];
        left = leftA + (leftB - leftA) * fraction;
        right = rightA + (rightB - rightA) * fraction;

        const float safeStep = std::clamp(inputFramesPerOutputFrame, 0.995f, 1.005f);
        readPosition_ += static_cast<double>(safeStep);
        readFrame_.store(static_cast<std::uint64_t>(readPosition_), std::memory_order_release);
        return true;
    }

    std::size_t occupancy() const noexcept {
        const auto write = writeFrame_.load(std::memory_order_acquire);
        const auto read = readFrame_.load(std::memory_order_acquire);
        const auto queued = write - read;
        return static_cast<std::size_t>(std::min<std::uint64_t>(queued, kCapacity));
    }

private:
    std::array<float, kCapacity * 2U> samples_{};
    std::atomic<std::uint64_t> writeFrame_{0};
    std::atomic<std::uint64_t> readFrame_{0};
    double readPosition_ = 0.0;
};

class AdaptiveDriftCorrector final {
public:
    static constexpr std::size_t kTargetFrames = 512U;
    static constexpr float kMaximumCorrectionPpm = 5000.0f;

    void reset() noexcept {
        integralPpm_ = 0.0f;
        correctionPpm_ = 0.0f;
    }

    float update(std::size_t occupancyFrames, int callbackFrames, int sampleRate) noexcept {
        if (callbackFrames <= 0 || sampleRate <= 0) return ratio();
        const float elapsedSeconds = static_cast<float>(callbackFrames) / static_cast<float>(sampleRate);
        const float errorFrames = static_cast<float>(occupancyFrames) - static_cast<float>(kTargetFrames);

        // A small PI loop disciplines the consumer against ring fill, with a 0.5% hard limit.
        integralPpm_ = std::clamp(integralPpm_ + errorFrames * elapsedSeconds * 0.5f,
                                  -kMaximumCorrectionPpm, kMaximumCorrectionPpm);
        const float requestedPpm = std::clamp(errorFrames * 4.0f + integralPpm_,
                                              -kMaximumCorrectionPpm, kMaximumCorrectionPpm);
        const float smoothing = std::min(1.0f, elapsedSeconds * 10.0f);
        correctionPpm_ += (requestedPpm - correctionPpm_) * smoothing;
        return ratio();
    }

    float ratio() const noexcept {
        return 1.0f + correctionPpm_ / 1'000'000.0f;
    }

    int correctionPpm() const noexcept {
        return static_cast<int>(correctionPpm_);
    }

private:
    float integralPpm_ = 0.0f;
    float correctionPpm_ = 0.0f;
};

} // namespace djfx
