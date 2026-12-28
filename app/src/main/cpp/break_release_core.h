#pragma once

#include <array>
#include <cstddef>

namespace djfx {

struct StereoFrame;

enum class BreakMode : int { Off = 0, Echo = 1, Reverb = 2, Gate = 3, Stutter = 4, Roll = 5, ReverseRoll = 6 };
enum class ReleaseFx : int { EchoOut = 1, Brake = 2, Backspin = 3 };

/** Fixed-storage live-input break and release effects. No callback allocations or locks. */
class BreakReleaseCore final {
public:
    explicit BreakReleaseCore(int sampleRate) noexcept;
    void reset() noexcept;
    void configure(BreakMode mode, float amount, int divisionIndex, int bpm, float feedback = 0.35f) noexcept;
    void triggerRelease(ReleaseFx mode) noexcept;
    StereoFrame process(float left, float right) noexcept;

private:
    static constexpr std::size_t kDelayFrames = 32768U;
    static constexpr std::size_t kHistoryFrames = 16384U;
    static constexpr std::size_t kMaxLoopFrames = 8192U;

    StereoFrame readHistory(double frame) const noexcept;
    StereoFrame processEcho(float left, float right, bool reverb) noexcept;
    StereoFrame processRelease(float left, float right) noexcept;
    void resetLoop() noexcept;

    int sampleRate_;
    BreakMode mode_ = BreakMode::Off;
    BreakMode previousMode_ = BreakMode::Off;
    float amount_ = 0.0f;
    float feedback_ = 0.35f;
    int divisionIndex_ = 1;
    int bpm_ = 120;
    std::array<float, kDelayFrames * 2U> delay_{};
    std::array<float, kHistoryFrames * 2U> history_{};
    std::array<float, kMaxLoopFrames * 2U> loop_{};
    std::size_t delayWrite_ = 0;
    std::size_t historyWrite_ = 0;
    std::size_t historyCount_ = 0;
    std::size_t loopLength_ = 0;
    std::size_t loopWrite_ = 0;
    std::size_t loopRead_ = 0;
    bool loopReady_ = false;
    float gateEnvelope_ = 1.0f;
    std::size_t gateFrame_ = 0;
    ReleaseFx releaseMode_ = static_cast<ReleaseFx>(0);
    std::size_t releaseTotal_ = 0;
    std::size_t releaseRemaining_ = 0;
    std::size_t lastDelayFrames_ = 1U;
    std::size_t releaseDelayFrames_ = 1U;
    double releaseCursor_ = 0.0;
    double releaseStep_ = 1.0;
};

} // namespace djfx
