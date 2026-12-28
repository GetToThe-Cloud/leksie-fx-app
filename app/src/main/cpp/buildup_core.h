#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <atomic>

namespace djfx {

struct StereoFrame;

class BuildupCore final {
public:
    explicit BuildupCore(int sampleRate) noexcept;
    void setParameters(bool enabled, float progress, float intensity) noexcept;
    void beginBlock(int bpm) noexcept;
    StereoFrame process(float left, float right) noexcept;
    void reset() noexcept;

private:
    int sampleRate_;
    std::array<float, 2048> sineTable_{};
    std::atomic<bool> requestedEnabled_{false};
    std::atomic<float> requestedProgress_{0.0f};
    std::atomic<float> requestedIntensity_{0.7f};
    float progress_ = 0.0f;
    float currentLevel_ = 0.0f;
    float targetLevel_ = 0.0f;
    float filterAlpha_ = 0.0f;
    float noiseLeft_ = 0.0f;
    float noiseRight_ = 0.0f;
    float oscillatorPhase_ = 0.0f;
    float oscillatorIncrement_ = 0.0f;
    float snareEnvelope_ = 0.0f;
    std::size_t rollPeriodFrames_ = 1;
    std::size_t rollCounter_ = 0;
    std::uint32_t randomLeft_ = 0x13579bdfU;
    std::uint32_t randomRight_ = 0x2468ace1U;
};

} // namespace djfx
