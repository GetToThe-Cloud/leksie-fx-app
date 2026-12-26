#include "sampler_core.h"

#include <algorithm>
#include <cmath>

namespace djfx {
namespace {

template <typename Enum>
Enum clampEnum(std::uint64_t raw, std::uint64_t maximum, Enum fallback) noexcept {
    return raw <= maximum ? static_cast<Enum>(raw) : fallback;
}

std::size_t msToFrames(int milliseconds) noexcept {
    return static_cast<std::size_t>(std::clamp(milliseconds, 0, 1000)) *
           static_cast<std::size_t>(kSamplerSampleRate) / 1000U;
}

constexpr std::array<float, 25> kPitchRatios{
    0.5f, 0.52973155f, 0.56123102f, 0.59460356f, 0.62996052f,
    0.66741993f, 0.70710678f, 0.74915354f, 0.79370053f, 0.84089642f,
    0.89089872f, 0.94387431f, 1.0f, 1.05946309f, 1.12246205f,
    1.18920712f, 1.25992105f, 1.33483985f, 1.41421356f, 1.49830708f,
    1.58740105f, 1.68179283f, 1.78179744f, 1.88774863f, 2.0f,
};

} // namespace

PadConfig SamplerCore::normalize(const PadConfig& source) noexcept {
    PadConfig result = source;
    result.gain = std::isfinite(result.gain) ? std::clamp(result.gain, 0.0f, 1.5f) : 1.0f;
    result.trimStart = std::isfinite(result.trimStart) ? std::clamp(result.trimStart, 0.0f, 0.99f) : 0.0f;
    result.trimEnd = std::isfinite(result.trimEnd) ? std::clamp(result.trimEnd, 0.01f, 1.0f) : 1.0f;
    if (result.trimEnd <= result.trimStart) result.trimEnd = std::min(1.0f, result.trimStart + 0.01f);
    result.fadeInMs = std::clamp(result.fadeInMs, 0, 1000);
    result.fadeOutMs = std::clamp(result.fadeOutMs, 0, 1000);
    result.chokeGroup = std::clamp(result.chokeGroup, 0, 8);
    result.quantizeDivision = std::clamp(result.quantizeDivision, 0, 4);
    result.pitchSemitones = std::clamp(result.pitchSemitones, -12, 12);
    if (static_cast<unsigned>(result.mode) > static_cast<unsigned>(PlaybackMode::ToggleLoop)) {
        result.mode = PlaybackMode::OneShot;
    }
    if (static_cast<unsigned>(result.retrigger) > static_cast<unsigned>(RetriggerPolicy::Ignore)) {
        result.retrigger = RetriggerPolicy::Restart;
    }
    return result;
}

std::uint64_t SamplerCore::packConfig(const PadConfig& source) noexcept {
    const auto config = normalize(source);
    const auto quantize = [](float value, float maximum, std::uint64_t steps) {
        return static_cast<std::uint64_t>(std::lround((value / maximum) * static_cast<float>(steps)));
    };
    const std::uint64_t gain = quantize(config.gain, 1.5f, 255U);
    const std::uint64_t trimStart = quantize(config.trimStart, 1.0f, 2047U);
    const std::uint64_t trimEnd = quantize(config.trimEnd, 1.0f, 2047U);
    const std::uint64_t fadeIn = quantize(static_cast<float>(config.fadeInMs), 1000.0f, 255U);
    const std::uint64_t fadeOut = quantize(static_cast<float>(config.fadeOutMs), 1000.0f, 255U);
    return gain |
           (trimStart << 8U) |
           (trimEnd << 19U) |
           (fadeIn << 30U) |
           (fadeOut << 38U) |
           (static_cast<std::uint64_t>(config.mode) << 46U) |
           (static_cast<std::uint64_t>(config.retrigger) << 48U) |
           (static_cast<std::uint64_t>(config.chokeGroup) << 50U) |
           (static_cast<std::uint64_t>(config.quantizeDivision) << 54U) |
           (static_cast<std::uint64_t>(config.routeThroughFx ? 1U : 0U) << 57U) |
           (static_cast<std::uint64_t>(config.pitchSemitones + 12) << 58U) |
           (static_cast<std::uint64_t>(config.reverse ? 1U : 0U) << 63U);
}

PadConfig SamplerCore::unpackConfig(std::uint64_t packed) noexcept {
    PadConfig result;
    const auto gain = packed & 0xFFU;
    const auto trimStart = (packed >> 8U) & 0x7FFU;
    const auto trimEnd = (packed >> 19U) & 0x7FFU;
    const auto fadeIn = (packed >> 30U) & 0xFFU;
    const auto fadeOut = (packed >> 38U) & 0xFFU;
    const auto mode = (packed >> 46U) & 0x3U;
    const auto retrigger = (packed >> 48U) & 0x3U;
    const auto choke = (packed >> 50U) & 0xFU;
    const auto quantize = (packed >> 54U) & 0x7U;
    const auto pitch = (packed >> 58U) & 0x1FU;
    result.gain = static_cast<float>(gain) / 255.0f * 1.5f;
    result.trimStart = static_cast<float>(trimStart) / 2047.0f;
    result.trimEnd = static_cast<float>(trimEnd) / 2047.0f;
    result.fadeInMs = static_cast<int>(std::lround(static_cast<float>(fadeIn) / 255.0f * 1000.0f));
    result.fadeOutMs = static_cast<int>(std::lround(static_cast<float>(fadeOut) / 255.0f * 1000.0f));
    result.mode = clampEnum<PlaybackMode>(mode, 2U, PlaybackMode::OneShot);
    result.retrigger = clampEnum<RetriggerPolicy>(retrigger, 2U, RetriggerPolicy::Restart);
    result.chokeGroup = static_cast<int>(std::min<std::uint64_t>(choke, 8U));
    result.quantizeDivision = static_cast<int>(std::min<std::uint64_t>(quantize, 4U));
    result.routeThroughFx = ((packed >> 57U) & 1U) != 0U;
    result.pitchSemitones = static_cast<int>(std::min<std::uint64_t>(pitch, 24U)) - 12;
    result.reverse = ((packed >> 63U) & 1U) != 0U;
    return normalize(result);
}

void SamplerCore::setSample(std::size_t pad, SampleBuffer* sample) noexcept {
    if (pad >= samples_.size()) return;
    samples_[pad] = sample;
}

void SamplerCore::configure(std::size_t pad, const PadConfig& config) noexcept {
    if (pad >= configs_.size()) return;
    configs_[pad] = normalize(config);
}

SamplerCore::Voice* SamplerCore::findPadVoice(std::size_t pad, SampleBuffer* sample) noexcept {
    for (auto& voice : voices_) {
        if (voice.sample == sample && voice.pad == pad && sample != nullptr) return &voice;
    }
    return nullptr;
}

bool SamplerCore::trigger(std::size_t pad, int bpm) noexcept {
    if (pad >= samples_.size()) return false;
    SampleBuffer* const sample = samples_[pad];
    if (sample == nullptr || sample->samples == nullptr || sample->frameCount == 0U) return false;
    const auto config = configs_[pad];
    Voice* samePad = findPadVoice(pad, sample);

    if (config.mode == PlaybackMode::ToggleLoop && samePad != nullptr) {
        if (samePad->releaseRemaining == 0U) {
            beginRelease(*samePad);
            return true;
        }
        releaseVoice(*samePad);
        samePad = nullptr;
    } else if (config.mode == PlaybackMode::Hold && samePad != nullptr) {
        return true;
    } else if (config.mode == PlaybackMode::OneShot && samePad != nullptr) {
        if (config.retrigger == RetriggerPolicy::Ignore && samePad->releaseRemaining == 0U) return true;
        if (config.retrigger == RetriggerPolicy::Restart) {
            startVoice(*samePad, pad, sample, config, bpm);
            return true;
        }
    }

    Voice* target = nullptr;
    for (auto& voice : voices_) {
        if (voice.sample == nullptr) {
            target = &voice;
            break;
        }
        if (target == nullptr || voice.age < target->age) target = &voice;
    }
    if (target == nullptr) return false;
    startVoice(*target, pad, sample, config, bpm);
    return true;
}

void SamplerCore::startVoice(Voice& voice, std::size_t pad, SampleBuffer* sample,
                             const PadConfig& config, int bpm) noexcept {
    releaseVoice(voice);
    const auto safe = normalize(config);
    const std::size_t start = std::min(sample->frameCount - 1U,
        static_cast<std::size_t>(std::floor(safe.trimStart * static_cast<float>(sample->frameCount))));
    const std::size_t requestedEnd = static_cast<std::size_t>(std::ceil(safe.trimEnd * static_cast<float>(sample->frameCount)));
    const std::size_t end = std::clamp(requestedEnd, start + 1U, sample->frameCount);
    voice.sample = sample;
    voice.pad = pad;
    voice.cursorFrame = safe.reverse ? static_cast<double>(end - 1U) : static_cast<double>(start);
    voice.startFrame = start;
    voice.endFrame = end;
    voice.fadeInFrames = msToFrames(safe.fadeInMs);
    voice.fadeOutFrames = msToFrames(safe.fadeOutMs);
    voice.age = ++voiceAge_;
    voice.releaseTotal = 0;
    voice.releaseRemaining = 0;
    voice.gain = safe.gain;
    voice.playbackStep = kPitchRatios[static_cast<std::size_t>(safe.pitchSemitones + 12)];
    voice.mode = safe.mode;
    voice.retrigger = safe.retrigger;
    voice.chokeGroup = safe.chokeGroup;
    voice.routeThroughFx = safe.routeThroughFx;
    voice.reverse = safe.reverse;
    voice.scheduled = false;
    voice.scheduledFrame = 0;
    if (safe.quantizeDivision > 0) {
        constexpr std::array<int, 5> subdivisions{0, 1, 2, 4, 8};
        const int safeBpm = std::clamp(bpm, 40, 240);
        const std::uint64_t framesPerBeat = static_cast<std::uint64_t>(kSamplerSampleRate) * 60U /
                                            static_cast<std::uint64_t>(safeBpm);
        const auto gridFrames = std::max<std::uint64_t>(1U,
            framesPerBeat / static_cast<std::uint64_t>(subdivisions[static_cast<std::size_t>(safe.quantizeDivision)]));
        voice.scheduledFrame = ((frameClock_ / gridFrames) + 1U) * gridFrames;
        voice.scheduled = true;
    }
    if (safe.chokeGroup != 0) {
        for (auto& other : voices_) {
            if (&other != &voice && other.sample != nullptr && other.chokeGroup == safe.chokeGroup && other.pad != pad) {
                beginRelease(other);
            }
        }
    }
    sample->activeVoices.fetch_add(1U, std::memory_order_relaxed);
}

void SamplerCore::beginRelease(Voice& voice, std::size_t minimumFrames) noexcept {
    if (voice.sample == nullptr) return;
    if (voice.scheduled) {
        releaseVoice(voice);
        return;
    }
    if (voice.releaseRemaining != 0U) return;
    voice.releaseTotal = std::max(minimumFrames, voice.fadeOutFrames);
    voice.releaseRemaining = voice.releaseTotal;
}

void SamplerCore::releaseVoice(Voice& voice) noexcept {
    if (voice.sample != nullptr) {
        voice.sample->activeVoices.fetch_sub(1U, std::memory_order_relaxed);
        voice.sample = nullptr;
    }
    voice.cursorFrame = 0.0;
    voice.scheduled = false;
    voice.releaseTotal = 0;
    voice.releaseRemaining = 0;
}

void SamplerCore::release(std::size_t pad) noexcept {
    if (pad >= samples_.size()) return;
    for (auto& voice : voices_) {
        if (voice.sample != nullptr && voice.pad == pad && voice.mode == PlaybackMode::Hold) beginRelease(voice);
    }
}

void SamplerCore::stopAll() noexcept {
    for (auto& voice : voices_) beginRelease(voice);
}

void SamplerCore::resetClock() noexcept { frameClock_ = 0; }

void SamplerCore::renderFrame(float& dryLeft, float& dryRight, float& fxLeft, float& fxRight) noexcept {
    dryLeft = dryRight = fxLeft = fxRight = 0.0f;
    for (auto& voice : voices_) {
        if (voice.sample == nullptr) continue;
        if (voice.scheduled) {
            if (frameClock_ < voice.scheduledFrame) continue;
            voice.scheduled = false;
        }
        const bool atEnd = voice.reverse ? voice.cursorFrame < static_cast<double>(voice.startFrame)
                                         : voice.cursorFrame >= static_cast<double>(voice.endFrame);
        if (atEnd) {
            if (voice.mode == PlaybackMode::ToggleLoop) {
                voice.cursorFrame = voice.reverse ? static_cast<double>(voice.endFrame - 1U)
                                                  : static_cast<double>(voice.startFrame);
            } else {
                releaseVoice(voice);
                continue;
            }
        }

        float envelope = 1.0f;
        const double elapsed = voice.reverse
            ? static_cast<double>(voice.endFrame - 1U) - voice.cursorFrame
            : voice.cursorFrame - static_cast<double>(voice.startFrame);
        const double remaining = voice.reverse
            ? voice.cursorFrame - static_cast<double>(voice.startFrame) + 1.0
            : static_cast<double>(voice.endFrame) - voice.cursorFrame;
        if (voice.fadeInFrames > 0U && elapsed < static_cast<double>(voice.fadeInFrames)) {
            envelope *= static_cast<float>(elapsed + 1.0) / static_cast<float>(voice.fadeInFrames);
        }
        if (voice.fadeOutFrames > 0U && remaining <= static_cast<double>(voice.fadeOutFrames)) {
            envelope *= static_cast<float>(remaining) / static_cast<float>(voice.fadeOutFrames);
        }
        if (voice.releaseRemaining > 0U) {
            envelope *= static_cast<float>(voice.releaseRemaining) / static_cast<float>(voice.releaseTotal);
        }
        const auto firstFrame = static_cast<std::size_t>(voice.cursorFrame);
        const auto secondFrame = std::min(firstFrame + 1U, voice.endFrame - 1U);
        const float fraction = static_cast<float>(voice.cursorFrame - static_cast<double>(firstFrame));
        const float leftSample = voice.sample->samples[firstFrame * 2U] +
            (voice.sample->samples[secondFrame * 2U] - voice.sample->samples[firstFrame * 2U]) * fraction;
        const float rightSample = voice.sample->samples[firstFrame * 2U + 1U] +
            (voice.sample->samples[secondFrame * 2U + 1U] - voice.sample->samples[firstFrame * 2U + 1U]) * fraction;
        const float left = leftSample * voice.gain * envelope;
        const float right = rightSample * voice.gain * envelope;
        if (voice.routeThroughFx) {
            fxLeft += left;
            fxRight += right;
        } else {
            dryLeft += left;
            dryRight += right;
        }
        voice.cursorFrame += voice.reverse ? -static_cast<double>(voice.playbackStep)
                                           : static_cast<double>(voice.playbackStep);
        if (voice.releaseRemaining > 0U && --voice.releaseRemaining == 0U) {
            releaseVoice(voice);
        }
    }
    dryLeft = std::clamp(dryLeft, -2.0f, 2.0f);
    dryRight = std::clamp(dryRight, -2.0f, 2.0f);
    fxLeft = std::clamp(fxLeft, -2.0f, 2.0f);
    fxRight = std::clamp(fxRight, -2.0f, 2.0f);
    ++frameClock_;
}

std::size_t SamplerCore::activeVoiceCount() const noexcept {
    return static_cast<std::size_t>(std::count_if(voices_.begin(), voices_.end(),
        [](const Voice& voice) { return voice.sample != nullptr; }));
}

float SamplerCore::progress(std::size_t pad) const noexcept {
    if (pad >= samples_.size()) return -1.0f;
    const Voice* latest = nullptr;
    for (const auto& voice : voices_) {
        if (voice.sample != nullptr && voice.pad == pad && (latest == nullptr || voice.age > latest->age)) {
            latest = &voice;
        }
    }
    if (latest == nullptr || latest->endFrame <= latest->startFrame) return -1.0f;
    const double length = static_cast<double>(latest->endFrame - latest->startFrame);
    const double elapsed = latest->reverse
        ? static_cast<double>(latest->endFrame - 1U) - latest->cursorFrame
        : latest->cursorFrame - static_cast<double>(latest->startFrame);
    return std::clamp(static_cast<float>(elapsed / length), 0.0f, 1.0f);
}

} // namespace djfx

