#include "dsp_core.h"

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
constexpr std::size_t kRingFrames = 32768;
constexpr std::size_t kRingMask = kRingFrames - 1U;
constexpr std::size_t kPadCount = 16;
constexpr std::size_t kVoiceCount = 8;
constexpr std::size_t kMaxSampleFrames = static_cast<std::size_t>(kSampleRate) * 10U;
constexpr std::size_t kCommandCapacity = 64;

struct StereoRing final {
    std::array<float, kRingFrames * 2U> samples{};
    std::atomic<std::uint64_t> writeFrame{0};
    std::atomic<std::uint64_t> readFrame{0};

    void reset() noexcept {
        writeFrame.store(0, std::memory_order_relaxed);
        readFrame.store(0, std::memory_order_relaxed);
    }

    std::size_t push(const float* input, int frames) noexcept {
        if (input == nullptr || frames <= 0) return 0;
        const auto write = writeFrame.load(std::memory_order_relaxed);
        const auto read = readFrame.load(std::memory_order_acquire);
        const auto available = kRingFrames - static_cast<std::size_t>(write - read);
        const auto count = std::min<std::size_t>(available, static_cast<std::size_t>(frames));
        for (std::size_t frame = 0; frame < count; ++frame) {
            const auto offset = static_cast<std::size_t>((write + frame) & kRingMask) * 2U;
            samples[offset] = input[frame * 2U];
            samples[offset + 1U] = input[frame * 2U + 1U];
        }
        writeFrame.store(write + count, std::memory_order_release);
        return static_cast<std::size_t>(frames) - count;
    }

    bool pop(float& left, float& right) noexcept {
        const auto read = readFrame.load(std::memory_order_relaxed);
        const auto write = writeFrame.load(std::memory_order_acquire);
        if (read == write) return false;
        const auto offset = static_cast<std::size_t>(read & kRingMask) * 2U;
        left = samples[offset];
        right = samples[offset + 1U];
        readFrame.store(read + 1U, std::memory_order_release);
        return true;
    }
};

struct Sample final {
    explicit Sample(std::vector<float>&& samples) : pcm(std::move(samples)) {}
    std::vector<float> pcm;
    std::atomic<std::uint32_t> activeVoices{0};
    std::atomic<bool> pending{true};
};

enum class CommandType : std::uint8_t { Trigger = 1, StopAll = 2, SetSample = 3 };
struct Command final {
    CommandType type = CommandType::StopAll;
    std::uint8_t pad = 0;
    Sample* sample = nullptr;
};

struct Voice final {
    Sample* sample = nullptr;
    std::size_t cursor = 0;
    std::uint64_t age = 0;
};

class Engine final : public oboe::AudioStreamDataCallback,
                     public oboe::AudioStreamErrorCallback {
public:
    Engine() : dsp_(kSampleRate) {
        for (auto& sample : sampleSlots_) sample.store(nullptr, std::memory_order_relaxed);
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
        lastError_.store(0, std::memory_order_relaxed);
        ring_.reset();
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
        for (auto& voice : voices_) releaseVoice(voice);
        ring_.reset();
        for (auto& field : diagnostics_) field.store(0, std::memory_order_relaxed);
        diagnostics_[9].store(-1, std::memory_order_relaxed);
        diagnostics_[10].store(-1, std::memory_order_relaxed);
    }

    int state() const noexcept { return state_.load(std::memory_order_acquire); }
    int lastError() const noexcept { return lastError_.load(std::memory_order_relaxed); }

    std::array<int, 14> diagnostics() const noexcept {
        std::array<int, 14> result{};
        for (std::size_t index = 0; index < diagnostics_.size(); ++index) {
            result[index] = diagnostics_[index].load(std::memory_order_relaxed);
        }
        result[0] = state();
        result[12] = static_cast<int>(std::min<std::uint32_t>(ringOverruns_.load(std::memory_order_relaxed), 0x7fffffffU));
        result[13] = static_cast<int>(std::min<std::uint32_t>(ringUnderruns_.load(std::memory_order_relaxed), 0x7fffffffU));
        return result;
    }

    std::array<float, 4> meters() const noexcept {
        return {inputPeak_.load(std::memory_order_relaxed),
                inputRms_.load(std::memory_order_relaxed),
                outputPeak_.load(std::memory_order_relaxed),
                outputRms_.load(std::memory_order_relaxed)};
    }

    void setFx(int type, float wet, float cutoffHz, float delayMs, bool bypassed) noexcept {
        const auto safeType = type >= 0 && type <= 2 ? static_cast<djfx::FxType>(type) : djfx::FxType::LowPass;
        dsp_.setParameters(safeType, wet, cutoffHz, delayMs);
        dsp_.setBypass(bypassed);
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

    bool loadSample(int pad, const float* input, std::size_t floatCount) {
        if (pad < 0 || pad >= static_cast<int>(kPadCount) || input == nullptr ||
            floatCount < 2U || (floatCount % 2U) != 0U || floatCount / 2U > kMaxSampleFrames) {
            return false;
        }
        std::vector<float> pcm(floatCount);
        for (std::size_t i = 0; i < floatCount; ++i) pcm[i] = std::isfinite(input[i]) ? input[i] : 0.0f;
        auto owner = std::make_unique<Sample>(std::move(pcm));
        Sample* pointer = owner.get();
        std::lock_guard<std::mutex> guard(sampleMutex_);
        const auto write = commandWrite_.load(std::memory_order_relaxed);
        const auto read = commandRead_.load(std::memory_order_acquire);
        if (write - read >= kCommandCapacity) return false;
        ownedSamples_.push_back(std::move(owner));
        commands_[write % kCommandCapacity] = {CommandType::SetSample, static_cast<std::uint8_t>(pad), pointer};
        commandWrite_.store(write + 1U, std::memory_order_release);
        return true;
    }

    bool trigger(int pad) noexcept {
        if (pad < 0 || pad >= static_cast<int>(kPadCount)) return false;
        return enqueue({CommandType::Trigger, static_cast<std::uint8_t>(pad), nullptr});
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
            inputPeak_.store(peak, std::memory_order_relaxed);
            inputRms_.store(static_cast<float>(std::sqrt(sum / (static_cast<double>(frames) * 2.0))),
                            std::memory_order_relaxed);
            return oboe::DataCallbackResult::Continue;
        }
        if (stream->getDirection() != oboe::Direction::Output) return oboe::DataCallbackResult::Continue;

        drainCommands();
        dsp_.beginBlock();
        auto* output = static_cast<float*>(audioData);
        double sum = 0.0;
        float peak = 0.0f;
        const float targetGain = outputGainTarget_.load(std::memory_order_relaxed);
        for (int32_t frame = 0; frame < frames; ++frame) {
            float inputLeft = 0.0f;
            float inputRight = 0.0f;
            if (inputEnabled_.load(std::memory_order_relaxed) && !ring_.pop(inputLeft, inputRight)) {
                ringUnderruns_.fetch_add(1, std::memory_order_relaxed);
            }
            const auto effected = dsp_.process(inputLeft, inputRight);
            float sampleLeft = 0.0f;
            float sampleRight = 0.0f;
            renderSamples(sampleLeft, sampleRight);
            outputGainCurrent_ += (targetGain - outputGainCurrent_) * 0.0015f;
            const float panic = muted_.load(std::memory_order_relaxed) ? 0.0f : 1.0f;
            const float left = djfx::DspCore::limit((effected.left + sampleLeft *
                sampleGain_.load(std::memory_order_relaxed)) * outputGainCurrent_ * panic);
            const float right = djfx::DspCore::limit((effected.right + sampleRight *
                sampleGain_.load(std::memory_order_relaxed)) * outputGainCurrent_ * panic);
            output[frame * 2] = left;
            output[frame * 2 + 1] = right;
            peak = std::max(peak, std::max(std::abs(left), std::abs(right)));
            sum += static_cast<double>(left) * left + static_cast<double>(right) * right;
        }
        outputPeak_.store(peak, std::memory_order_relaxed);
        outputRms_.store(static_cast<float>(std::sqrt(sum / (static_cast<double>(frames) * 2.0))),
                         std::memory_order_relaxed);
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
                for (auto& voice : voices_) releaseVoice(voice);
            } else if (command.type == CommandType::SetSample) {
                for (auto& voice : voices_) {
                    if (voice.sample != nullptr && voice.sample == sampleSlots_[command.pad].load(std::memory_order_relaxed)) {
                        releaseVoice(voice);
                    }
                }
                sampleSlots_[command.pad].store(command.sample, std::memory_order_release);
                if (command.sample != nullptr) command.sample->pending.store(false, std::memory_order_release);
            } else {
                startVoice(command.pad);
            }
            ++read;
        }
        commandRead_.store(read, std::memory_order_release);
    }

    void startVoice(std::uint8_t pad) noexcept {
        Sample* sample = sampleSlots_[pad].load(std::memory_order_acquire);
        if (sample == nullptr || sample->pcm.empty()) return;
        Voice* target = nullptr;
        for (auto& voice : voices_) {
            if (voice.sample == nullptr) {
                target = &voice;
                break;
            }
            if (target == nullptr || voice.age < target->age) target = &voice;
        }
        if (target == nullptr) return;
        releaseVoice(*target);
        target->sample = sample;
        target->cursor = 0;
        target->age = ++voiceAge_;
        sample->activeVoices.fetch_add(1, std::memory_order_relaxed);
    }

    static void releaseVoice(Voice& voice) noexcept {
        if (voice.sample != nullptr) {
            voice.sample->activeVoices.fetch_sub(1, std::memory_order_relaxed);
            voice.sample = nullptr;
            voice.cursor = 0;
        }
    }

    void renderSamples(float& left, float& right) noexcept {
        left = 0.0f;
        right = 0.0f;
        for (auto& voice : voices_) {
            if (voice.sample == nullptr) continue;
            const auto& pcm = voice.sample->pcm;
            if (voice.cursor + 1U >= pcm.size()) {
                releaseVoice(voice);
                continue;
            }
            left += pcm[voice.cursor];
            right += pcm[voice.cursor + 1U];
            voice.cursor += 2U;
        }
        left = std::clamp(left, -2.0f, 2.0f);
        right = std::clamp(right, -2.0f, 2.0f);
    }

    void cleanupSamples() {
        while (!cleanupStop_.load(std::memory_order_acquire)) {
            {
                std::lock_guard<std::mutex> guard(sampleMutex_);
                auto isCurrent = [this](const Sample* candidate) {
                    for (const auto& slot : sampleSlots_) {
                        if (slot.load(std::memory_order_acquire) == candidate) return true;
                    }
                    return false;
                };
                ownedSamples_.erase(std::remove_if(ownedSamples_.begin(), ownedSamples_.end(),
                    [&isCurrent](const std::unique_ptr<Sample>& sample) {
                        return !sample->pending.load(std::memory_order_acquire) &&
                               sample->activeVoices.load(std::memory_order_acquire) == 0U &&
                               !isCurrent(sample.get());
                    }), ownedSamples_.end());
            }
            std::this_thread::sleep_for(std::chrono::milliseconds(25));
        }
    }

    std::shared_ptr<oboe::AudioStream> input_;
    std::shared_ptr<oboe::AudioStream> output_;
    StereoRing ring_;
    djfx::DspCore dsp_;
    std::atomic<int> state_{0};
    std::atomic<int> lastError_{0};
    std::atomic<bool> muted_{true};
    std::atomic<bool> inputEnabled_{false};
    std::atomic<float> sampleGain_{0.7f};
    std::atomic<float> outputGainTarget_{0.25f};
    float outputGainCurrent_ = 0.0f;
    std::atomic<float> inputPeak_{0.0f};
    std::atomic<float> inputRms_{0.0f};
    std::atomic<float> outputPeak_{0.0f};
    std::atomic<float> outputRms_{0.0f};
    std::array<std::atomic<int>, 12> diagnostics_{};
    std::atomic<std::uint32_t> ringOverruns_{0};
    std::atomic<std::uint32_t> ringUnderruns_{0};
    std::array<std::atomic<Sample*>, kPadCount> sampleSlots_{};
    std::array<Command, kCommandCapacity> commands_{};
    std::atomic<std::uint64_t> commandWrite_{0};
    std::atomic<std::uint64_t> commandRead_{0};
    std::array<Voice, kVoiceCount> voices_{};
    std::uint64_t voiceAge_ = 0;
    std::mutex sampleMutex_;
    std::vector<std::unique_ptr<Sample>> ownedSamples_;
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
    const auto values = getEngine(handle) == nullptr ? std::array<int, 14>{} : getEngine(handle)->diagnostics();
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetIntArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeMeters(JNIEnv* env, jobject, jlong handle) {
    const auto values = getEngine(handle) == nullptr ? std::array<float, 4>{} : getEngine(handle)->meters();
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(values.size()));
    if (result != nullptr) env->SetFloatArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeSetFx(JNIEnv*, jobject, jlong handle, jint type, jfloat wet,
                                                  jfloat cutoffHz, jfloat delayMs, jboolean bypassed) {
    if (auto* engine = getEngine(handle)) engine->setFx(type, wet, cutoffHz, delayMs, bypassed == JNI_TRUE);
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
Java_cloud_gettothe_djfx_NativeAudio_nativeTrigger(JNIEnv*, jobject, jlong handle, jint pad) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->trigger(pad) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_cloud_gettothe_djfx_NativeAudio_nativeStopSamples(JNIEnv*, jobject, jlong handle) {
    auto* engine = getEngine(handle);
    return engine != nullptr && engine->stopSamples() ? JNI_TRUE : JNI_FALSE;
}
