#pragma once

#include <atomic>
#include <cstddef>
#include <vector>

namespace djfx {

struct StereoFrame;

class BeatRepeatCore final {
public:
    explicit BeatRepeatCore(int sampleRate);
    void setParameters(bool enabled, int divisionIndex) noexcept;
    void beginBlock(int bpm) noexcept;
    StereoFrame process(float left, float right) noexcept;
    void reset() noexcept;

private:
    int sampleRate_;
    std::vector<float> leftRing_;
    std::vector<float> rightRing_;
    std::size_t writeIndex_ = 0;
    std::size_t historyFrames_ = 0;
    std::size_t windowFrames_ = 1;
    std::size_t playbackStart_ = 0;
    std::size_t playbackOffset_ = 0;
    bool active_ = false;
    float mix_ = 0.0f;
    float lastRepeatLeft_ = 0.0f;
    float lastRepeatRight_ = 0.0f;
    std::atomic<bool> requestedEnabled_{false};
    std::atomic<int> requestedDivision_{0};
};

} // namespace djfx
