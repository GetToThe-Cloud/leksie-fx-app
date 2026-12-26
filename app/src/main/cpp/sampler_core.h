#pragma once

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>

namespace djfx {

constexpr std::size_t kSamplerPadCount = 16;
constexpr std::size_t kSamplerVoiceCount = 8;
constexpr int kSamplerSampleRate = 48000;

struct SampleBuffer {
    const float* samples = nullptr;
    std::size_t frameCount = 0;
    std::atomic<std::uint32_t> activeVoices{0};
    std::atomic<bool> pending{true};
};

enum class PlaybackMode : std::uint8_t { OneShot = 0, Hold = 1, ToggleLoop = 2 };
enum class RetriggerPolicy : std::uint8_t { Restart = 0, Overlap = 1, Ignore = 2 };

struct PadConfig final {
    float gain = 1.0f;
    float trimStart = 0.0f;
    float trimEnd = 1.0f;
    int fadeInMs = 0;
    int fadeOutMs = 0;
    PlaybackMode mode = PlaybackMode::OneShot;
    RetriggerPolicy retrigger = RetriggerPolicy::Restart;
    int chokeGroup = 0;
    int quantizeDivision = 0;
    bool routeThroughFx = false;
    int pitchSemitones = 0;
    bool reverse = false;
};

class SamplerCore final {
public:
    void setSample(std::size_t pad, SampleBuffer* sample) noexcept;
    void configure(std::size_t pad, const PadConfig& config) noexcept;
    bool trigger(std::size_t pad, int bpm) noexcept;
    void release(std::size_t pad) noexcept;
    void stopAll() noexcept;
    void resetClock() noexcept;
    void renderFrame(float& dryLeft, float& dryRight, float& fxLeft, float& fxRight) noexcept;
    float progress(std::size_t pad) const noexcept;
    std::size_t activeVoiceCount() const noexcept;

    static std::uint64_t packConfig(const PadConfig& config) noexcept;
    static PadConfig unpackConfig(std::uint64_t packed) noexcept;

private:
    struct Voice final {
        SampleBuffer* sample = nullptr;
        std::size_t pad = 0;
        double cursorFrame = 0.0;
        std::size_t startFrame = 0;
        std::size_t endFrame = 0;
        std::size_t fadeInFrames = 0;
        std::size_t fadeOutFrames = 0;
        std::uint64_t age = 0;
        std::uint64_t scheduledFrame = 0;
        std::size_t releaseTotal = 0;
        std::size_t releaseRemaining = 0;
        float gain = 1.0f;
        float playbackStep = 1.0f;
        PlaybackMode mode = PlaybackMode::OneShot;
        RetriggerPolicy retrigger = RetriggerPolicy::Restart;
        int chokeGroup = 0;
        bool routeThroughFx = false;
        bool reverse = false;
        bool scheduled = false;
    };

    static PadConfig normalize(const PadConfig& config) noexcept;
    void startVoice(Voice& voice, std::size_t pad, SampleBuffer* sample,
                    const PadConfig& config, int bpm) noexcept;
    void beginRelease(Voice& voice, std::size_t minimumFrames = 64U) noexcept;
    static void releaseVoice(Voice& voice) noexcept;
    Voice* findPadVoice(std::size_t pad, SampleBuffer* sample) noexcept;

    std::array<SampleBuffer*, kSamplerPadCount> samples_{};
    std::array<PadConfig, kSamplerPadCount> configs_{};
    std::array<Voice, kSamplerVoiceCount> voices_{};
    std::uint64_t frameClock_ = 0;
    std::uint64_t voiceAge_ = 0;
};

} // namespace djfx

