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
    const std::uint64_t gain = quantize(config.gain, 1.5f, 1023U);
    const std::uint64_t trimStart = quantize(config.trimStart, 1.0f, 4095U);
    const std::uint64_t trimEnd = quantize(config.trimEnd, 1.0f, 4095U);
    const std::uint64_t fadeIn = quantize(static_cast<float>(config.fadeInMs), 1000.0f, 255U);
    const std::uint64_t fadeOut = quantize(static_cast<float>(config.fadeOutMs), 1000.0f, 255U);
    return gain |
           (trimStart << 10U) |
           (trimEnd << 22U) |
           (fadeIn << 34U) |
           (fadeOut << 42U) |
           (static_cast<std::uint64_t>(config.mode) << 50U) |
           (static_cast<std::uint64_t>(config.retrigger) << 52U) |
           (static_cast<std::uint64_t>(config.chokeGroup) << 54U) |
           (static_cast<std::uint64_t>(config.quantizeDivision) << 58U) |
           (static_cast<std::uint64_t>(config.routeThroughFx ? 1U : 0U) << 61U);
}

PadConfig SamplerCore::unpackConfig(std::uint64_t packed) noexcept {
    PadConfig result;
    const auto gain = packed & 0x3FFU;
    const auto trimStart = (packed >> 10U) & 0xFFFU;
    const auto trimEnd = (packed >> 22U) & 0xFFFU;
    const auto fadeIn = (packed >> 34U) & 0xFFU;
    const auto fadeOut = (packed >> 42U) & 0xFFU;
    const auto mode = (packed >> 50U) & 0x3U;
    const auto retrigger = (packed >> 52U) & 0x3U;
    const auto choke = (packed >> 54U) & 0xFU;
    const auto quantize = (packed >> 58U) & 0x7U;
    result.gain = static_cast<float>(gain) / 1023.0f * 1.5f;
    result.trimStart = static_cast<float>(trimStart) / 4095.0f;
    result.trimEnd = static_cast<float>(trimEnd) / 4095.0f;
    result.fadeInMs = static_cast<int>(std::lround(static_cast<float>(fadeIn) / 255.0f * 1000.0f));
    result.fadeOutMs = static_cast<int>(std::lround(static_cast<float>(fadeOut) / 255.0f * 1000.0f));
    result.mode = clampEnum<PlaybackMode>(mode, 2U, PlaybackMode::OneShot);
    result.retrigger = clampEnum<RetriggerPolicy>(retrigger, 2U, RetriggerPolicy::Restart);
    result.chokeGroup = static_cast<int>(std::min<std::uint64_t>(choke, 8U));
    result.quantizeDivision = static_cast<int>(std::min<std::uint64_t>(quantize, 4U));
    result.routeThroughFx = ((packed >> 61U) & 1U) != 0U;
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
    voice.cursor = start;
    voice.startFrame = start;
    voice.endFrame = end;
    voice.fadeInFrames = msToFrames(safe.fadeInMs);
    voice.fadeOutFrames = msToFrames(safe.fadeOutMs);
    voice.age = ++voiceAge_;
    voice.releaseTotal = 0;
    voice.releaseRemaining = 0;
    voice.gain = safe.gain;
    voice.mode = safe.mode;
    voice.retrigger = safe.retrigger;
    voice.chokeGroup = safe.chokeGroup;
    voice.routeThroughFx = safe.routeThroughFx;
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
    voice.cursor = 0;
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
        if (voice.cursor >= voice.endFrame) {
            if (voice.mode == PlaybackMode::ToggleLoop) {
                voice.cursor = voice.startFrame;
            } else {
                releaseVoice(voice);
                continue;
            }
        }

        float envelope = 1.0f;
        const std::size_t elapsed = voice.cursor - voice.startFrame;
        const std::size_t remaining = voice.endFrame - voice.cursor;
        if (voice.fadeInFrames > 0U && elapsed < voice.fadeInFrames) {
            envelope *= static_cast<float>(elapsed + 1U) / static_cast<float>(voice.fadeInFrames);
        }
        if (voice.fadeOutFrames > 0U && remaining <= voice.fadeOutFrames) {
            envelope *= static_cast<float>(remaining) / static_cast<float>(voice.fadeOutFrames);
        }
        if (voice.releaseRemaining > 0U) {
            envelope *= static_cast<float>(voice.releaseRemaining) / static_cast<float>(voice.releaseTotal);
        }
        const float left = voice.sample->samples[voice.cursor * 2U] * voice.gain * envelope;
        const float right = voice.sample->samples[voice.cursor * 2U + 1U] * voice.gain * envelope;
        if (voice.routeThroughFx) {
            fxLeft += left;
            fxRight += right;
        } else {
            dryLeft += left;
            dryRight += right;
        }
        ++voice.cursor;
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
    const auto elapsed = latest->cursor > latest->startFrame ? latest->cursor - latest->startFrame : 0U;
    const auto length = latest->endFrame - latest->startFrame;
    return std::clamp(static_cast<float>(elapsed) / static_cast<float>(length), 0.0f, 1.0f);
}

} // namespace djfx

