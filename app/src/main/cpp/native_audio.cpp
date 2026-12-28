#include "audio_ring.h"
#include "dsp_core.h"
#include "sampler_core.h"
#include "three_band_isolator.h"
#include "beat_repeat_core.h"
#include "break_release_core.h"
#include "buildup_core.h"

#include <oboe/Oboe.h>
#include <jni.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <new>
#include <thread>
#include <vector>

namespace {
constexpr int kSampleRate = 48000;
constexpr std::size_t kMaxSampleBytes = 48U * 1024U * 1024U;
constexpr std::size_t kMaxTotalSampleBytes = 96U * 1024U * 1024U;
constexpr std::size_t kMaxSampleFrames = kMaxSampleBytes / (sizeof(float) * 2U);
constexpr std::size_t kCommandCapacity = 256;

using StereoRing = djfx::StereoRing;

struct Sample final : djfx::SampleBuffer {
    explicit Sample(std::vector<float>&& samplesIn) : pcm(std::move(samplesIn)) {
        samples = pcm.data();
        frameCount = pcm.size() / 2U;
    }
    std::vector<float> pcm;
};

enum class CommandType : std::uint8_t {
    Trigger = 1, StopAll = 2, SetSample = 3, Release = 4, AssignSample = 5, ReleaseFx = 6
};
struct Command final {
    CommandType type = CommandType::StopAll;
    std::uint8_t pad = 0;
    djfx::SampleBuffer* sample = nullptr;
    std::uint8_t sourcePad = 0;
};

class Engine final : public oboe::AudioStreamDataCallback,
                     public oboe::AudioStreamErrorCallback {
public:
    Engine() : dsp_(kSampleRate), sampleDsp_(kSampleRate), breakRelease_(kSampleRate) {
        for (auto& sample : sampleSlots_) sample.store(nullptr, std::memory_order_relaxed);
        for (auto& config : padConfigs_) {
            config.store(djfx::SamplerCore::packConfig(djfx::PadConfig{}), std::memory_order_relaxed);
        }
        for (auto& progress : padProgress_) progress.store(-1.0f, std::memory_order_relaxed);
        for (auto& field : diagnostics_) field.store(0, std::memory_order_relaxed);
        diagnostics_[9].store(-1, std::memory_order_relaxed);
        diagnostics_[10].store(-1, std::memory_order_relaxed);
        cleanupThread_ = std::thread([this] { cleanupSamples(); });
    }

    ~Engine() override {
        stop();
        cleanupStop_.store(true, std::memory_order_release);
        if (cleanupThread_.joinable()) cleanupThread_.join();
    }

    int start(int inputDeviceId, int outputDeviceId) {
        stop();
        sampler_.resetClock();
        lastError_.store(0, std::memory_order_relaxed);
        ring_.reset();
        driftCorrector_.reset();
        driftCorrectionPpm_.store(0, std::memory_order_relaxed);
        isolator_.reset();
        sampleIsolator_.reset();
        beatRepeat_.reset();
        buildup_.reset();
        breakRelease_.reset();
        inputFrameClock_ = 0;
        publishedFrameClock_.store(0, std::memory_order_relaxed);
        onsetWrite_ = 0;
        publishedOnsetWrite_.store(0, std::memory_order_relaxed);
        onsetRead_.store(0, std::memory_order_relaxed);
        onsetBaseline_ = 0.0f;
        previousInputRms_ = 0.0f;
        hasOnset_ = false;
        ringOverruns_.store(0, std::memory_order_relaxed);
        ringUnderruns_.store(0, std::memory_order_relaxed);
        inputEnabled_.store(inputDeviceId >= 0, std::memory_order_release);

        oboe::AudioStreamBuilder outputBuilder;
        outputBuilder.setDirection(oboe::Direction::Output);
        outputBuilder.setDeviceId(outputDeviceId);
        outputBuilder.setSampleRate(kSampleRate);
        outputBuilder.setChannelCount(oboe::ChannelCount::Stereo);
        outputBuilder.setFormat(oboe::AudioFormat::Float);
        outputBuilder.setSharingMode(oboe::SharingMode::Shared);
        outputBuilder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
        outputBuilder.setDataCallback(this);
        outputBuilder.setErrorCallback(this);
        auto result = outputBuilder.openStream(output_);
        if (result != oboe::Result::OK || output_ == nullptr) return fail(2);

        if (inputDeviceId >= 0) {
            oboe::AudioStreamBuilder inputBuilder;
            inputBuilder.setDirection(oboe::Direction::Input);
            inputBuilder.setDeviceId(inputDeviceId);
            inputBuilder.setSampleRate(kSampleRate);
            inputBuilder.setChannelCount(oboe::ChannelCount::Stereo);
            inputBuilder.setFormat(oboe::AudioFormat::Float);
            inputBuilder.setSharingMode(oboe::SharingMode::Shared);
            inputBuilder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
            inputBuilder.setDataCallback(this);
            inputBuilder.setErrorCallback(this);
            result = inputBuilder.openStream(input_);
            if (result != oboe::Result::OK || input_ == nullptr) return fail(1);
        }

        if (!isStereo48k(output_) || (input_ != nullptr && !isStereo48k(input_))) return fail(5);
        if (input_ != nullptr) {
            result = input_->requestStart();
            if (result != oboe::Result::OK) return fail(3);
        }
        result = output_->requestStart();
        if (result != oboe::Result::OK) return fail(4);
        state_.store(1, std::memory_order_release);
        cacheDiagnostics();
        return 0;
    }

    void stop() {
        state_.store(0, std::memory_order_release);
        muted_.store(true, std::memory_order_release);
        inputEnabled_.store(false, std::memory_order_release);
        if (output_ != nullptr) {
            output_->requestStop();
            output_->close();
            output_.reset();
        }
        if (input_ != nullptr) {
            input_->requestStop();
            input_->close();
            input_.reset();
        }
        drainCommands();
        sampler_.stopAll();
        for (std::size_t frame = 0; frame < 64U; ++frame) {
            float dryLeft = 0.0f, dryRight = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
            sampler_.renderFrame(dryLeft, dryRight, fxLeft, fxRight);
        }
        for (auto& progress : padProgress_) progress.store(-1.0f, std::memory_order_relaxed);
        ring_.reset();
        for (auto& field : diagnostics_) field.store(0, std::memory_order_relaxed);
        diagnostics_[9].store(-1, std::memory_order_relaxed);
        diagnostics_[10].store(-1, std::memory_order_relaxed);
    }

    int state() const noexcept { return state_.load(std::memory_order_acquire); }
    int lastError() const noexcept { return lastError_.load(std::memory_order_relaxed); }

    std::array<int, 16> diagnostics() const noexcept {
        std::array<int, 16> result{};
        for (std::size_t index = 0; index < diagnostics_.size(); ++index) {
            result[index] = diagnostics_[index].load(std::memory_order_relaxed);
        }
        result[0] = state();
        result[12] = static_cast<int>(std::min<std::uint32_t>(ringOverruns_.load(std::memory_order_relaxed), 0x7fffffffU));
        result[13] = static_cast<int>(std::min<std::uint32_t>(ringUnderruns_.load(std::memory_order_relaxed), 0x7fffffffU));
        result[14] = driftCorrectionPpm_.load(std::memory_order_relaxed);
        result[15] = static_cast<int>(ring_.occupancy());
        return result;
    }

    std::array<float, 6> meters() const noexcept {
        return {inputPeak_.load(std::memory_order_relaxed),
                inputRms_.load(std::memory_order_relaxed),
                outputPeak_.load(std::memory_order_relaxed),
                outputRms_.load(std::memory_order_relaxed),
                samplePeak_.load(std::memory_order_relaxed),
                sampleRms_.load(std::memory_order_relaxed)};
    }

    std::array<float, djfx::kSamplerPadCount> padProgress() const noexcept {
        std::array<float, djfx::kSamplerPadCount> result{};
        for (std::size_t index = 0; index < result.size(); ++index) {
            result[index] = padProgress_[index].load(std::memory_order_relaxed);
        }
        return result;
    }

    std::array<jint, 18> beatSnapshot() noexcept {
        std::array<jint, 18> result{};
        result[0] = static_cast<jint>(publishedFrameClock_.load(std::memory_order_acquire));
        auto read = onsetRead_.load(std::memory_order_relaxed);
        const auto write = publishedOnsetWrite_.load(std::memory_order_acquire);
        auto available = static_cast<std::uint32_t>(write - read);
        if (available > kOnsetCapacity) {
            read = write - static_cast<std::uint32_t>(kOnsetCapacity);
            available = static_cast<std::uint32_t>(kOnsetCapacity);
        }
        const auto count = std::min<std::uint32_t>(available, 16U);
        result[1] = static_cast<jint>(count);
        for (std::uint32_t index = 0; index < count; ++index) {
            result[2U + index] = static_cast<jint>(
                onsetEvents_[(read + index) % kOnsetCapacity].load(std::memory_order_relaxed));
        }
        onsetRead_.store(read + count, std::memory_order_release);
        return result;
    }

    void setFx(int type, float amount, float wet, float feedback,
               float cutoffHz, float delayMs, bool bypassed) noexcept {
        const auto safeType = type >= 0 && type <= 2 ? static_cast<djfx::FxType>(type) : djfx::FxType::LowPass;
        dsp_.setParameters(safeType, amount, wet, feedback, cutoffHz, delayMs);
        sampleDsp_.setParameters(safeType, amount, wet, feedback, cutoffHz, delayMs);
        breakFeedback_.store(std::isfinite(feedback) ? std::clamp(feedback, 0.0f, 0.95f) : 0.35f,
                             std::memory_order_relaxed);
        dsp_.setBypass(bypassed);
        sampleDsp_.setBypass(bypassed);
    }

    void setIsolator(bool enabled, float lowGain, float midGain, float highGain) noexcept {
        isolator_.setParameters(enabled, lowGain, midGain, highGain);
        sampleIsolator_.setParameters(enabled, lowGain, midGain, highGain);
    }

    void setBeatRepeat(bool enabled, int divisionIndex) noexcept {
        beatRepeat_.setParameters(enabled, divisionIndex);
    }

    void setBuildup(bool enabled, float progress, float intensity) noexcept {
        buildup_.setParameters(enabled, progress, intensity);
    }

    void setSampleGain(float gain) noexcept {
        sampleGain_.store(std::isfinite(gain) ? std::clamp(gain, 0.0f, 1.0f) : 0.0f,
                          std::memory_order_relaxed);
    }

    void setOutputGain(float gain) noexcept {
        outputGainTarget_.store(std::isfinite(gain) ? std::clamp(gain, 0.0f, 1.0f) : 0.0f,
                                std::memory_order_relaxed);
    }

    void setPanicMute(bool muted) noexcept { muted_.store(muted, std::memory_order_relaxed); }

    void setBpm(int bpm) noexcept { bpm_.store(std::clamp(bpm, 40, 240), std::memory_order_relaxed); }

    void setBreakFx(int mode, float amount, int division) noexcept {
        breakMode_.store(std::clamp(mode, 0, 6), std::memory_order_relaxed);
        breakAmount_.store(std::isfinite(amount) ? std::clamp(amount, 0.0f, 1.0f) : 0.0f,
                           std::memory_order_relaxed);
        breakDivision_.store(std::clamp(division, 0, 2), std::memory_order_relaxed);
    }

    bool triggerRelease(int mode) noexcept {
        if (mode < 1 || mode > 3) return false;
        return enqueue({CommandType::ReleaseFx, 0, nullptr, static_cast<std::uint8_t>(mode)});
    }

    void setPadConfig(int pad, const djfx::PadConfig& config) noexcept {
        if (pad < 0 || pad >= static_cast<int>(djfx::kSamplerPadCount)) return;
        padConfigs_[static_cast<std::size_t>(pad)].store(
            djfx::SamplerCore::packConfig(config), std::memory_order_relaxed);
    }

    void setDucking(bool enabled, float depthDb, float attackMs, float releaseMs) noexcept {
        duckingEnabled_.store(enabled, std::memory_order_relaxed);
        duckDepthDb_.store(std::isfinite(depthDb) ? std::clamp(depthDb, 0.0f, 18.0f) : 6.0f,
                           std::memory_order_relaxed);
        duckAttackMs_.store(std::isfinite(attackMs) ? std::clamp(attackMs, 1.0f, 250.0f) : 10.0f,
                            std::memory_order_relaxed);
        duckReleaseMs_.store(std::isfinite(releaseMs) ? std::clamp(releaseMs, 10.0f, 1000.0f) : 180.0f,
                             std::memory_order_relaxed);
    }

    bool loadSample(int pad, const float* input, std::size_t floatCount) {
        if (pad < 0 || pad >= static_cast<int>(djfx::kSamplerPadCount) || input == nullptr ||
            floatCount < 2U || (floatCount % 2U) != 0U || floatCount / 2U > kMaxSampleFrames) {
            return false;
        }
        const std::size_t sampleBytes = floatCount * sizeof(float);
        std::lock_guard<std::mutex> guard(sampleMutex_);
        const auto write = commandWrite_.load(std::memory_order_relaxed);
        const auto read = commandRead_.load(std::memory_order_acquire);
        if (write - read >= kCommandCapacity || sampleBytes > kMaxTotalSampleBytes - ownedSampleBytes_) return false;
        std::vector<float> pcm(floatCount);
        for (std::size_t i = 0; i < floatCount; ++i) pcm[i] = std::isfinite(input[i]) ? input[i] : 0.0f;
        auto owner = std::make_unique<Sample>(std::move(pcm));
        djfx::SampleBuffer* pointer = owner.get();
        ownedSamples_.push_back(std::move(owner));
        ownedSampleBytes_ += sampleBytes;
        commands_[write % kCommandCapacity] = {CommandType::SetSample, static_cast<std::uint8_t>(pad), pointer};
        commandWrite_.store(write + 1U, std::memory_order_release);
        return true;
    }

    bool trigger(int pad) noexcept {
        if (pad < 0 || pad >= static_cast<int>(djfx::kSamplerPadCount)) return false;
        return enqueue({CommandType::Trigger, static_cast<std::uint8_t>(pad), nullptr});
    }

    bool release(int pad) noexcept {
        if (pad < 0 || pad >= static_cast<int>(djfx::kSamplerPadCount)) return false;
        return enqueue({CommandType::Release, static_cast<std::uint8_t>(pad), nullptr});
    }

    bool clearSample(int pad) noexcept {
        if (pad < 0 || pad >= static_cast<int>(djfx::kSamplerPadCount)) return false;
        return enqueue({CommandType::SetSample, static_cast<std::uint8_t>(pad), nullptr});
    }

    bool assignSample(int sourcePad, int targetPad) noexcept {
        if (sourcePad < 0 || targetPad < 0 ||
            sourcePad >= static_cast<int>(djfx::kSamplerPadCount) ||
            targetPad >= static_cast<int>(djfx::kSamplerPadCount)) return false;
        return enqueue({CommandType::AssignSample, static_cast<std::uint8_t>(targetPad), nullptr,
                        static_cast<std::uint8_t>(sourcePad)});
    }

    bool stopSamples() noexcept { return enqueue({CommandType::StopAll, 0, nullptr}); }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t frames) override {
        if (audioData == nullptr || frames <= 0) return oboe::DataCallbackResult::Continue;
        if (stream->getDirection() == oboe::Direction::Input) {
            if (state() != 1) return oboe::DataCallbackResult::Continue;
            const auto* samples = static_cast<const float*>(audioData);
            double sum = 0.0;
            float peak = 0.0f;
            for (int32_t frame = 0; frame < frames; ++frame) {
                const float left = samples[frame * 2];
                const float right = samples[frame * 2 + 1];
                if (std::isfinite(left) && std::isfinite(right)) {
                    peak = std::max(peak, std::max(std::abs(left), std::abs(right)));
                    sum += static_cast<double>(left) * left + static_cast<double>(right) * right;
                }
            }
            ringOverruns_.fetch_add(static_cast<std::uint32_t>(ring_.push(samples, frames)), std::memory_order_relaxed);
            const float rms = static_cast<float>(std::sqrt(sum / (static_cast<double>(frames) * 2.0)));
            inputFrameClock_ += static_cast<std::uint32_t>(frames);
            publishedFrameClock_.store(inputFrameClock_, std::memory_order_relaxed);
            const float onsetThreshold = std::max(0.012f, onsetBaseline_ * 1.65f);
            const bool refractoryPassed = !hasOnset_ ||
                static_cast<std::uint32_t>(inputFrameClock_ - lastOnsetFrame_) > static_cast<std::uint32_t>(kSampleRate / 5);
            if (rms > onsetThreshold && rms > previousInputRms_ * 1.18f && refractoryPassed) {
                onsetEvents_[onsetWrite_ % kOnsetCapacity].store(inputFrameClock_, std::memory_order_relaxed);
                ++onsetWrite_;
                publishedOnsetWrite_.store(onsetWrite_, std::memory_order_release);
                lastOnsetFrame_ = inputFrameClock_;
                hasOnset_ = true;
            }
            onsetBaseline_ += (rms - onsetBaseline_) * 0.0025f;
            previousInputRms_ = rms;
            inputPeak_.store(peak, std::memory_order_relaxed);
            inputRms_.store(rms, std::memory_order_relaxed);
            return oboe::DataCallbackResult::Continue;
        }
        if (stream->getDirection() != oboe::Direction::Output) return oboe::DataCallbackResult::Continue;

        const bool liveInput = inputEnabled_.load(std::memory_order_relaxed);
        const float inputStep = liveInput ? driftCorrector_.update(ring_.occupancy(), frames, kSampleRate) : 1.0f;
        driftCorrectionPpm_.store(liveInput ? driftCorrector_.correctionPpm() : 0, std::memory_order_relaxed);
        drainCommands();
        dsp_.beginBlock();
        sampleDsp_.beginBlock();
        isolator_.beginBlock();
        sampleIsolator_.beginBlock();
        const int currentBpm = bpm_.load(std::memory_order_relaxed);
        beatRepeat_.beginBlock(currentBpm);
        buildup_.beginBlock(currentBpm);
        breakRelease_.configure(static_cast<djfx::BreakMode>(breakMode_.load(std::memory_order_relaxed)),
            breakAmount_.load(std::memory_order_relaxed), breakDivision_.load(std::memory_order_relaxed), currentBpm,
            breakFeedback_.load(std::memory_order_relaxed));
        auto* output = static_cast<float*>(audioData);
        double sum = 0.0;
        double sampleSum = 0.0;
        float peak = 0.0f;
        float samplePeak = 0.0f;
        const float targetGain = outputGainTarget_.load(std::memory_order_relaxed);
        const float targetSampleGain = sampleGain_.load(std::memory_order_relaxed);
        const bool ducking = duckingEnabled_.load(std::memory_order_relaxed);
        const float duckDepth = duckDepthDb_.load(std::memory_order_relaxed);
        const float duckAttack = duckAttackMs_.load(std::memory_order_relaxed);
        const float duckRelease = duckReleaseMs_.load(std::memory_order_relaxed);
        const float duckReduction = 1.0f - std::pow(10.0f, -duckDepth / 20.0f);
        const float duckAttackCoefficient = std::exp(-1.0f / (std::max(duckAttack, 1.0f) * 48.0f));
        const float duckReleaseCoefficient = std::exp(-1.0f / (std::max(duckRelease, 1.0f) * 48.0f));
        for (int32_t frame = 0; frame < frames; ++frame) {
            float inputLeft = 0.0f;
            float inputRight = 0.0f;
            if (inputEnabled_.load(std::memory_order_relaxed) && !ring_.popResampled(inputLeft, inputRight, inputStep)) {
                ringUnderruns_.fetch_add(1, std::memory_order_relaxed);
            }
            const auto filtered = dsp_.process(inputLeft, inputRight);
            const auto isolated = isolator_.process(filtered.left, filtered.right);
            const auto repeated = beatRepeat_.process(isolated.left, isolated.right);
            const auto effected = buildup_.process(repeated.left, repeated.right);
            const auto breakOutput = breakRelease_.process(effected.left, effected.right);
            float sampleDryLeft = 0.0f;
            float sampleDryRight = 0.0f;
            float sampleFxLeft = 0.0f;
            float sampleFxRight = 0.0f;
            sampler_.renderFrame(sampleDryLeft, sampleDryRight, sampleFxLeft, sampleFxRight);
            const auto effectedSamples = sampleDsp_.process(sampleFxLeft, sampleFxRight);
            const auto sampleIsolated = sampleIsolator_.process(
                sampleDryLeft + effectedSamples.left, sampleDryRight + effectedSamples.right);
            const float sampleLeft = sampleIsolated.left;
            const float sampleRight = sampleIsolated.right;
            const float sampleDetector = std::min(1.0f, std::max(std::abs(sampleLeft), std::abs(sampleRight)));
            const float duckCoefficient = sampleDetector > duckEnvelope_ ? duckAttackCoefficient : duckReleaseCoefficient;
            duckEnvelope_ = duckCoefficient * duckEnvelope_ + (1.0f - duckCoefficient) * sampleDetector;
            const float musicGain = ducking ? 1.0f - duckReduction * duckEnvelope_ : 1.0f;
            outputGainCurrent_ += (targetGain - outputGainCurrent_) * 0.0015f;
            sampleGainCurrent_ += (targetSampleGain - sampleGainCurrent_) * 0.0025f;
            const float panic = muted_.load(std::memory_order_relaxed) ? 0.0f : 1.0f;
            const float left = djfx::DspCore::limit((breakOutput.left * musicGain + sampleLeft *
                sampleGainCurrent_) * outputGainCurrent_ * panic);
            const float right = djfx::DspCore::limit((breakOutput.right * musicGain + sampleRight *
                sampleGainCurrent_) * outputGainCurrent_ * panic);
            output[frame * 2] = left;
            output[frame * 2 + 1] = right;
            peak = std::max(peak, std::max(std::abs(left), std::abs(right)));
            samplePeak = std::max(samplePeak, std::max(std::abs(sampleLeft), std::abs(sampleRight)));
            sum += static_cast<double>(left) * left + static_cast<double>(right) * right;
            sampleSum += static_cast<double>(sampleLeft) * sampleLeft + static_cast<double>(sampleRight) * sampleRight;
        }
        outputPeak_.store(peak, std::memory_order_relaxed);
        outputRms_.store(static_cast<float>(std::sqrt(sum / (static_cast<double>(frames) * 2.0))),
                         std::memory_order_relaxed);
        samplePeak_.store(samplePeak, std::memory_order_relaxed);
        sampleRms_.store(static_cast<float>(std::sqrt(sampleSum / (static_cast<double>(frames) * 2.0))),
                         std::memory_order_relaxed);
        for (std::size_t pad = 0; pad < padProgress_.size(); ++pad) {
            padProgress_[pad].store(sampler_.progress(pad), std::memory_order_relaxed);
        }
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorBeforeClose(oboe::AudioStream*, oboe::Result) override {
        muted_.store(true, std::memory_order_relaxed);
        lastError_.store(6, std::memory_order_relaxed);
        state_.store(2, std::memory_order_release);
    }

    void onErrorAfterClose(oboe::AudioStream*, oboe::Result) override {
        muted_.store(true, std::memory_order_relaxed);
        lastError_.store(6, std::memory_order_relaxed);
        state_.store(2, std::memory_order_release);
    }

private:
    static bool isStereo48k(const std::shared_ptr<oboe::AudioStream>& stream) {
        return stream != nullptr && stream->getSampleRate() == kSampleRate &&
               stream->getChannelCount() == oboe::ChannelCount::Stereo &&
               stream->getFormat() == oboe::AudioFormat::Float;
    }

    void cacheDiagnostics() noexcept {
        diagnostics_[0].store(state(), std::memory_order_relaxed);
        diagnostics_[1].store(input_ == nullptr ? 0 : input_->getSampleRate(), std::memory_order_relaxed);
        diagnostics_[2].store(output_ == nullptr ? 0 : output_->getSampleRate(), std::memory_order_relaxed);
        diagnostics_[3].store(input_ == nullptr ? 0 : input_->getChannelCount(), std::memory_order_relaxed);
        diagnostics_[4].store(output_ == nullptr ? 0 : output_->getChannelCount(), std::memory_order_relaxed);
        diagnostics_[5].store(input_ == nullptr ? 0 : input_->getFramesPerBurst(), std::memory_order_relaxed);
        diagnostics_[6].store(output_ == nullptr ? 0 : output_->getFramesPerBurst(), std::memory_order_relaxed);
        diagnostics_[7].store(input_ == nullptr ? 0 : input_->getBufferSizeInFrames(), std::memory_order_relaxed);
        diagnostics_[8].store(output_ == nullptr ? 0 : output_->getBufferSizeInFrames(), std::memory_order_relaxed);
        diagnostics_[9].store(input_ == nullptr ? -1 : input_->getDeviceId(), std::memory_order_relaxed);
        diagnostics_[10].store(output_ == nullptr ? -1 : output_->getDeviceId(), std::memory_order_relaxed);
        diagnostics_[11].store(output_ == nullptr ? 0 : static_cast<int>(output_->getAudioApi()), std::memory_order_relaxed);
    }

    int fail(int code) {
        lastError_.store(code, std::memory_order_relaxed);
        state_.store(2, std::memory_order_release);
        muted_.store(true, std::memory_order_release);
        inputEnabled_.store(false, std::memory_order_release);
        if (output_ != nullptr) {
            output_->close();
            output_.reset();
        }
        if (input_ != nullptr) {
            input_->close();
            input_.reset();
        }
        return code;
    }

    bool enqueue(Command command) noexcept {
        const auto write = commandWrite_.load(std::memory_order_relaxed);
        const auto read = commandRead_.load(std::memory_order_acquire);
        if (write - read >= kCommandCapacity) return false;
        commands_[write % kCommandCapacity] = command;
        commandWrite_.store(write + 1U, std::memory_order_release);
        return true;
    }

    void drainCommands() noexcept {
        auto read = commandRead_.load(std::memory_order_relaxed);
        const auto write = commandWrite_.load(std::memory_order_acquire);
        while (read < write) {
            const auto command = commands_[read % kCommandCapacity];
            if (command.type == CommandType::StopAll) {
                sampler_.stopAll();
            } else if (command.type == CommandType::SetSample) {
                sampler_.setSample(command.pad, command.sample);
                sampleSlots_[command.pad].store(command.sample, std::memory_order_release);
                if (command.sample != nullptr) command.sample->pending.store(false, std::memory_order_release);
            } else if (command.type == CommandType::AssignSample) {
                auto* sample = sampleSlots_[command.sourcePad].load(std::memory_order_acquire);
                sampler_.setSample(command.pad, sample);
                sampleSlots_[command.pad].store(sample, std::memory_order_release);
            } else if (command.type == CommandType::ReleaseFx) {
                breakRelease_.triggerRelease(static_cast<djfx::ReleaseFx>(command.sourcePad));
            } else if (command.type == CommandType::Release) {
                sampler_.release(command.pad);
            } else {
                const auto pad = static_cast<std::size_t>(command.pad);
                sampler_.configure(pad, djfx::SamplerCore::unpackConfig(
                    padConfigs_[pad].load(std::memory_order_relaxed)));
                sampler_.trigger(pad, bpm_.load(std::memory_order_relaxed));
            }
            ++read;
        }
        commandRead_.store(read, std::memory_order_release);
    }

    void cleanupSamples() {
        while (!cleanupStop_.load(std::memory_order_acquire)) {
            {
                std::lock_guard<std::mutex> guard(sampleMutex_);
                auto isCurrent = [this](const djfx::SampleBuffer* candidate) {
                    for (const auto& slot : sampleSlots_) {
                        if (slot.load(std::memory_order_acquire) == candidate) return true;
                    }
                    return false;
                };
                for (auto sample = ownedSamples_.begin(); sample != ownedSamples_.end();) {
                    const bool releasable = !(*sample)->pending.load(std::memory_order_acquire) &&
                        (*sample)->activeVoices.load(std::memory_order_acquire) == 0U &&
                        !isCurrent(sample->get());
                    if (releasable) {
                        ownedSampleBytes_ -= (*sample)->pcm.size() * sizeof(float);
                        sample = ownedSamples_.erase(sample);
                    } else {
                        ++sample;
                    }
                }
            }
            std::this_thread::sleep_for(std::chrono::milliseconds(25));
        }
    }

    std::shared_ptr<oboe::AudioStream> input_;
    std::shared_ptr<oboe::AudioStream> output_;
    StereoRing ring_;
    djfx::DspCore dsp_;
    djfx::DspCore sampleDsp_;
    djfx::ThreeBandIsolator isolator_{kSampleRate};
    djfx::ThreeBandIsolator sampleIsolator_{kSampleRate};
    djfx::BeatRepeatCore beatRepeat_{kSampleRate};
    djfx::BuildupCore buildup_{kSampleRate};
    djfx::BreakReleaseCore breakRelease_;
    djfx::SamplerCore sampler_;
    std::atomic<int> state_{0};
    std::atomic<int> lastError_{0};
    std::atomic<bool> muted_{true};
    std::atomic<bool> inputEnabled_{false};
    std::atomic<float> sampleGain_{0.7f};
    std::atomic<int> bpm_{120};
    std::atomic<int> breakMode_{0};
    std::atomic<float> breakAmount_{0.45f};
    std::atomic<float> breakFeedback_{0.35f};
    std::atomic<int> breakDivision_{1};
    std::atomic<float> outputGainTarget_{0.25f};
    float outputGainCurrent_ = 0.0f;
    float sampleGainCurrent_ = 0.0f;
    std::atomic<float> inputPeak_{0.0f};
    std::atomic<float> inputRms_{0.0f};
    std::atomic<float> outputPeak_{0.0f};
    std::atomic<float> outputRms_{0.0f};
    std::atomic<float> samplePeak_{0.0f};
    std::atomic<float> sampleRms_{0.0f};
    std::array<std::atomic<float>, djfx::kSamplerPadCount> padProgress_{};
    std::atomic<bool> duckingEnabled_{false};
    std::atomic<float> duckDepthDb_{6.0f};
    std::atomic<float> duckAttackMs_{10.0f};
    std::atomic<float> duckReleaseMs_{180.0f};
    float duckEnvelope_ = 0.0f;
    std::array<std::atomic<int>, 12> diagnostics_{};
    djfx::AdaptiveDriftCorrector driftCorrector_;
    std::atomic<int> driftCorrectionPpm_{0};
    std::atomic<std::uint32_t> ringOverruns_{0};
    std::atomic<std::uint32_t> ringUnderruns_{0};
    static constexpr std::uint32_t kOnsetCapacity = 64U;
    std::array<std::atomic<std::uint32_t>, kOnsetCapacity> onsetEvents_{};
    std::uint32_t inputFrameClock_ = 0;
    std::uint32_t onsetWrite_ = 0;
    std::uint32_t lastOnsetFrame_ = 0;
    float onsetBaseline_ = 0.0f;
    float previousInputRms_ = 0.0f;
    bool hasOnset_ = false;
    std::atomic<std::uint32_t> publishedFrameClock_{0};
    std::atomic<std::uint32_t> publishedOnsetWrite_{0};
    std::atomic<std::uint32_t> onsetRead_{0};
    std::array<std::atomic<djfx::SampleBuffer*>, djfx::kSamplerPadCount> sampleSlots_{};
    std::array<std::atomic<std::uint64_t>, djfx::kSamplerPadCount> padConfigs_{};
    std::array<Command, kCommandCapacity> commands_{};
    std::atomic<std::uint64_t> commandWrite_{0};
    std::atomic<std::uint64_t> commandRead_{0};
    std::mutex sampleMutex_;
    std::vector<std::unique_ptr<Sample>> ownedSamples_;
    std::size_t ownedSampleBytes_ = 0;
    std::atomic<bool> cleanupStop_{false};
    std::thread cleanupThread_;
};

Engine* getEngine(jlong handle) { return reinterpret_cast<Engine*>(static_cast<intptr_t>(handle)); }
}

extern "C" JNIEXPORT jlong JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeCreate(JNIEnv*, jobject) {
    auto* engine = new (std::nothrow) Engine();
    return static_cast<jlong>(reinterpret_cast<intptr_t>(engine));
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    delete getEngine(handle);
}

extern "C" JNIEXPORT jint JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeStart(JNIEnv*, jobject, jlong handle,
                                                  jint inputDeviceId, jint outputDeviceId) {
    auto* engine = getEngine(handle);
    return engine == nullptr ? 7 : engine->start(inputDeviceId, outputDeviceId);
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeStop(JNIEnv*, jobject, jlong handle) {
    if (auto* engine = getEngine(handle)) engine->stop();
}

extern "C" JNIEXPORT jint JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeState(JNIEnv*, jobject, jlong handle) {
    auto* engine = getEngine(handle);
    return engine == nullptr ? 2 : engine->state();
}

extern "C" JNIEXPORT jint JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeLastError(JNIEnv*, jobject, jlong handle) {
    auto* engine = getEngine(handle);
    return engine == nullptr ? 7 : engine->lastError();
}

extern "C" JNIEXPORT jintArray JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeDiagnostics(JNIEnv* env, jobject, jlong handle) {
    const auto values = getEngine(handle) == nullptr ? std::array<int, 16>{} : getEngine(handle)->diagnostics();
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetIntArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeMeters(JNIEnv* env, jobject, jlong handle) {
    const auto values = getEngine(handle) == nullptr ? std::array<float, 6>{} : getEngine(handle)->meters();
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetFloatArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativePadProgress(JNIEnv* env, jobject, jlong handle) {
    const auto values = getEngine(handle) == nullptr
        ? std::array<float, djfx::kSamplerPadCount>{}
        : getEngine(handle)->padProgress();
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetFloatArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetFx(JNIEnv*, jobject, jlong handle, jint type, jfloat amount,
                                                  jfloat wet, jfloat feedback, jfloat cutoffHz,
                                                  jfloat delayMs, jboolean bypassed) {
    if (auto* engine = getEngine(handle)) {
        engine->setFx(type, amount, wet, feedback, cutoffHz, delayMs, bypassed == JNI_TRUE);
    }
}

extern "C" JNIEXPORT jintArray JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeBeatSnapshot(JNIEnv* env, jobject, jlong handle) {
    const auto values = getEngine(handle) == nullptr ? std::array<jint, 18>{} : getEngine(handle)->beatSnapshot();
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetIntArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetIsolator(JNIEnv*, jobject, jlong handle, jboolean enabled,
                                                        jfloat lowGain, jfloat midGain, jfloat highGain) {
    if (auto* engine = getEngine(handle)) {
        engine->setIsolator(enabled == JNI_TRUE, lowGain, midGain, highGain);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetBeatRepeat(JNIEnv*, jobject, jlong handle, jboolean enabled,
                                                          jint divisionIndex) {
    if (auto* engine = getEngine(handle)) engine->setBeatRepeat(enabled == JNI_TRUE, divisionIndex);
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetBuildup(JNIEnv*, jobject, jlong handle, jboolean enabled,
                                                       jfloat progress, jfloat intensity) {
    if (auto* engine = getEngine(handle)) {
        engine->setBuildup(enabled == JNI_TRUE, progress, intensity);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetBreakFx(JNIEnv*, jobject, jlong handle, jint mode,
                                                       jfloat amount, jint division) {
    if (auto* engine = getEngine(handle)) engine->setBreakFx(mode, amount, division);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeTriggerRelease(JNIEnv*, jobject, jlong handle, jint mode) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->triggerRelease(mode) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetBpm(JNIEnv*, jobject, jlong handle, jint bpm) {
    if (auto* engine = getEngine(handle)) engine->setBpm(bpm);
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetPadConfig(JNIEnv*, jobject, jlong handle, jint pad,
                                                         jfloat gain, jfloat trimStart, jfloat trimEnd,
                                                         jint fadeInMs, jint fadeOutMs, jint mode,
                                                         jint retrigger, jint chokeGroup, jint quantize,
                                                         jboolean routeThroughFx, jint pitchSemitones,
                                                         jboolean reverse) {
    if (auto* engine = getEngine(handle)) {
        djfx::PadConfig config;
        config.gain = gain;
        config.trimStart = trimStart;
        config.trimEnd = trimEnd;
        config.fadeInMs = fadeInMs;
        config.fadeOutMs = fadeOutMs;
        config.mode = static_cast<djfx::PlaybackMode>(mode);
        config.retrigger = static_cast<djfx::RetriggerPolicy>(retrigger);
        config.chokeGroup = chokeGroup;
        config.quantizeDivision = quantize;
        config.routeThroughFx = routeThroughFx == JNI_TRUE;
        config.pitchSemitones = pitchSemitones;
        config.reverse = reverse == JNI_TRUE;
        engine->setPadConfig(pad, config);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetDucking(JNIEnv*, jobject, jlong handle, jboolean enabled,
                                                       jfloat depthDb, jfloat attackMs, jfloat releaseMs) {
    if (auto* engine = getEngine(handle)) {
        engine->setDucking(enabled == JNI_TRUE, depthDb, attackMs, releaseMs);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetSampleGain(JNIEnv*, jobject, jlong handle, jfloat gain) {
    if (auto* engine = getEngine(handle)) engine->setSampleGain(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetOutputGain(JNIEnv*, jobject, jlong handle, jfloat gain) {
    if (auto* engine = getEngine(handle)) engine->setOutputGain(gain);
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativePanicMute(JNIEnv*, jobject, jlong handle, jboolean muted) {
    if (auto* engine = getEngine(handle)) engine->setPanicMute(muted == JNI_TRUE);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeLoadSample(JNIEnv* env, jobject, jlong handle, jint pad,
                                                       jfloatArray pcm) {
    auto* engine = getEngine(handle);
    if (engine == nullptr || pcm == nullptr) return JNI_FALSE;
    const jsize count = env->GetArrayLength(pcm);
    if (count < 2 || (count % 2) != 0 || static_cast<std::size_t>(count / 2) > kMaxSampleFrames) return JNI_FALSE;
    jboolean copied = JNI_FALSE;
    jfloat* data = env->GetFloatArrayElements(pcm, &copied);
    if (data == nullptr) return JNI_FALSE;
    const bool loaded = engine->loadSample(pad, data, static_cast<std::size_t>(count));
    env->ReleaseFloatArrayElements(pcm, data, JNI_ABORT);
    return loaded ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeAssignSample(JNIEnv*, jobject, jlong handle,
                                                         jint sourcePad, jint targetPad) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->assignSample(sourcePad, targetPad) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeClearSample(JNIEnv*, jobject, jlong handle, jint pad) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->clearSample(pad) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeTrigger(JNIEnv*, jobject, jlong handle, jint pad) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->trigger(pad) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeRelease(JNIEnv*, jobject, jlong handle, jint pad) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->release(pad) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeStopSamples(JNIEnv*, jobject, jlong handle) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->stopSamples() ? JNI_TRUE : JNI_FALSE;
}

