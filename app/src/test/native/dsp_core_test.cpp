#include "../../main/cpp/audio_ring.h"
#include "../../main/cpp/dsp_core.h"
#include "../../main/cpp/three_band_isolator.h"
#include "../../main/cpp/beat_repeat_core.h"
#include "../../main/cpp/buildup_core.h"
#include "../../main/cpp/break_release_core.h"
#include "../../main/cpp/sampler_core.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdlib>
#include <iostream>
#include <vector>

namespace {
void require(bool condition, const char* message) {
    if (!condition) {
        std::cerr << "FAIL: " << message << '\n';
        std::exit(1);
    }
}

void testSilenceAndFiniteOutput() {
    djfx::DspCore dsp(48000);
    dsp.setBypass(false);
    dsp.setParameters(djfx::FxType::Echo, 1.0f, 900.0f, 2.0f);
    dsp.beginBlock();
    for (int i = 0; i < 2048; ++i) {
        const auto output = dsp.process(0.0f, 0.0f);
        require(std::isfinite(output.left) && std::isfinite(output.right), "silence remains finite");
        require(output.left == 0.0f && output.right == 0.0f, "silence remains silent");
    }
}

void testDryEndpoint() {
    djfx::DspCore dsp(48000);
    dsp.setBypass(false);
    dsp.setParameters(djfx::FxType::LowPass, 0.0f, 800.0f, 250.0f);
    dsp.beginBlock();
    for (int i = 0; i < 256; ++i) {
        const auto output = dsp.process(0.25f, -0.5f);
        require(std::abs(output.left - 0.25f) < 1e-5f, "wet zero preserves left dry signal");
        require(std::abs(output.right + 0.5f) < 1e-5f, "wet zero preserves right dry signal");
    }
}

void testLimiterAndNonFiniteInput() {
    require(std::abs(djfx::DspCore::limit(3.0f)) <= 1.0f, "limiter bounds positive peaks");
    require(std::abs(djfx::DspCore::limit(-3.0f)) <= 1.0f, "limiter bounds negative peaks");
    require(djfx::DspCore::limit(NAN) == 0.0f, "limiter removes NaN");
    require(djfx::DspCore::limit(INFINITY) == 0.0f, "limiter removes infinity");
}

void testFilterParametersStayFinite() {
    djfx::DspCore dsp(48000);
    dsp.setBypass(false);
    dsp.setParameters(djfx::FxType::HighPass, NAN, NAN, NAN);
    dsp.beginBlock();
    for (int i = 0; i < 2048; ++i) {
        const auto output = dsp.process(i == 0 ? 1.0f : 0.0f, i == 0 ? -1.0f : 0.0f);
        require(std::isfinite(output.left) && std::isfinite(output.right), "invalid filter parameters fall back to finite values");
        require(std::abs(output.left) <= 1.0f && std::abs(output.right) <= 1.0f, "filter output remains peak bounded");
    }
}

void testEchoFeedbackIsBounded() {
    djfx::DspCore dsp(8000);
    dsp.setBypass(false);
    dsp.setParameters(djfx::FxType::Echo, 1.0f, 1000.0f, 5.0f);
    dsp.beginBlock();
    float peak = 0.0f;
    for (int i = 0; i < 24000; ++i) {
        const auto output = dsp.process(i == 0 ? 8.0f : 0.0f, i == 0 ? -8.0f : 0.0f);
        require(std::isfinite(output.left) && std::isfinite(output.right), "echo remains finite");
        peak = std::max(peak, std::max(std::abs(output.left), std::abs(output.right)));
    }
    require(peak <= 1.0f, "echo and limiter keep output peaks bounded");
}

void testPadConfigRoundTrip() {
    djfx::PadConfig source;
    source.gain = 1.25f;
    source.trimStart = 0.2f;
    source.trimEnd = 0.9f;
    source.fadeInMs = 130;
    source.fadeOutMs = 270;
    source.mode = djfx::PlaybackMode::ToggleLoop;
    source.retrigger = djfx::RetriggerPolicy::Ignore;
    source.chokeGroup = 7;
    source.quantizeDivision = 3;
    source.routeThroughFx = true;
    source.pitchSemitones = -7;
    source.reverse = true;
    const auto copy = djfx::SamplerCore::unpackConfig(djfx::SamplerCore::packConfig(source));
    require(std::abs(copy.gain - source.gain) < 0.003f, "packed pad gain preserves its value");
    require(std::abs(copy.trimStart - source.trimStart) < 0.001f, "packed trim start preserves its value");
    require(std::abs(copy.trimEnd - source.trimEnd) < 0.001f, "packed trim end preserves its value");
    require(copy.fadeInMs == source.fadeInMs || std::abs(copy.fadeInMs - source.fadeInMs) <= 2,
            "packed fade-in preserves its value");
    require(copy.fadeOutMs == source.fadeOutMs || std::abs(copy.fadeOutMs - source.fadeOutMs) <= 2,
            "packed fade-out preserves its value");
    require(copy.mode == source.mode && copy.retrigger == source.retrigger, "packed playback policies preserve their values");
    require(copy.chokeGroup == source.chokeGroup && copy.quantizeDivision == source.quantizeDivision,
            "packed choke and quantize settings preserve their values");
    require(copy.routeThroughFx, "packed FX routing is retained");
    require(copy.pitchSemitones == source.pitchSemitones && copy.reverse,
            "packed sampler pitch and reverse settings are retained");
}

void testReverseAndPitchPlayback() {
    std::array<float, 200U> pcm{};
    for (std::size_t frame = 0; frame < 100U; ++frame) {
        pcm[frame * 2U] = static_cast<float>(frame) / 100.0f;
        pcm[frame * 2U + 1U] = pcm[frame * 2U];
    }
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    djfx::PadConfig config;
    config.reverse = true;
    config.pitchSemitones = 12;
    sampler.configure(0, config);
    require(sampler.trigger(0, 120), "reverse pitch sample trigger is accepted");
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(std::abs(left - 0.99f) < 1e-5f, "reverse starts at the end of the selected trim range");
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(std::abs(left - 0.97f) < 1e-5f, "one octave pitch advances two source frames in reverse");
    require(sampler.progress(0) > 0.01f, "reverse playback progress advances from zero");
}

void testBreakReleaseCore() {
    djfx::BreakReleaseCore gate(8000);
    gate.configure(djfx::BreakMode::Gate, 1.0f, 0, 120);
    int openFrames = 0;
    int mutedFrames = 0;
    for (int frame = 0; frame < 1000; ++frame) {
        const auto output = gate.process(0.5f, 0.5f);
        if (output.left > 0.1f) ++openFrames;
        if (output.left < 0.01f) ++mutedFrames;
    }
    require(openFrames > 100 && mutedFrames > 100, "tempo gate opens and closes with a smoothed envelope");

    djfx::BreakReleaseCore stutter(8000);
    stutter.configure(djfx::BreakMode::Stutter, 1.0f, 0, 240);
    for (int frame = 0; frame < 1000; ++frame) {
        const float input = static_cast<float>(frame) / 1000.0f;
        stutter.process(input, input);
    }
    const auto repeatedStart = stutter.process(0.0f, 0.0f);
    const auto repeatedMid = [&stutter] {
        djfx::StereoFrame value{};
        for (int frame = 0; frame < 500; ++frame) value = stutter.process(0.0f, 0.0f);
        return value;
    }();
    require(std::abs(repeatedStart.left) < 1e-5f && std::abs(repeatedMid.left - 0.500f) < 0.002f,
            "stutter repeats a fixed captured sample window");

    djfx::BreakReleaseCore release(8000);
    release.configure(djfx::BreakMode::Off, 0.5f, 0, 120);
    for (int frame = 0; frame < 2000; ++frame) release.process(0.25f, -0.25f);
    release.triggerRelease(djfx::ReleaseFx::Backspin);
    bool finite = true;
    bool heardTail = false;
    for (int frame = 0; frame < 4000; ++frame) {
        const auto output = release.process(0.0f, 0.0f);
        finite = finite && std::isfinite(output.left) && std::isfinite(output.right);
        heardTail = heardTail || std::abs(output.left) > 0.01f;
    }
    require(finite && heardTail, "backspin release plays a bounded finite history tail");
}

void testSliceAssignmentsShareOneSample() {
    std::array<float, 16U> pcm{};
    for (std::size_t frame = 0; frame < 8U; ++frame) {
        pcm[frame * 2U] = static_cast<float>(frame + 1U) * 0.1f;
        pcm[frame * 2U + 1U] = pcm[frame * 2U];
    }
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    sampler.setSample(1, &sample);
    djfx::PadConfig first;
    first.trimEnd = 0.5f;
    djfx::PadConfig second;
    second.trimStart = 0.5f;
    sampler.configure(0, first);
    sampler.configure(1, second);
    require(sampler.trigger(0, 120) && sampler.trigger(1, 120), "two slice pads can use one shared sample buffer");
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(std::abs(left - 0.6f) < 1e-5f && sample.activeVoices.load() == 2U,
            "separate trim slices render independently while sharing buffer ownership");
    sampler.stopAll();
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sample.activeVoices.load() == 0U, "shared slice voices release ownership cleanly");
}

void testRapidRestartDoesNotStack() {
    const std::array<float, 400U> pcm = [] {
        std::array<float, 400U> data{};
        for (std::size_t frame = 0; frame < 200U; ++frame) {
            data[frame * 2U] = frame == 0U ? 1.0f : 0.25f;
            data[frame * 2U + 1U] = data[frame * 2U];
        }
        return data;
    }();
    for (const int intervalMs : {20, 50, 100}) {
        djfx::SampleBuffer sample;
        sample.samples = pcm.data();
        sample.frameCount = pcm.size() / 2U;
        djfx::SamplerCore sampler;
        sampler.setSample(0, &sample);
        sampler.configure(0, djfx::PadConfig{});
        for (int tap = 0; tap < 5; ++tap) {
            require(sampler.trigger(0, 120), "rapid one-shot retrigger is accepted");
            require(sample.activeVoices.load() == 1U, "each restart owns exactly one active sample voice");
            float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
            sampler.renderFrame(left, right, fxLeft, fxRight);
            require(std::abs(left - 1.0f) < 1e-5f, "every restart begins at the configured sample start");
            require(sampler.activeVoiceCount() == 1U, "restart never stacks voices for the same pad");
            for (int frame = 1; frame < intervalMs * 48; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
        }
        sampler.stopAll();
        float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
        for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
        require(sample.activeVoices.load() == 0U, "stop-all releases restarted voice ownership");
    }
}

void testTrimAndFade() {
    const std::array<float, 800U> pcm = [] {
        std::array<float, 800U> data{};
        data.fill(1.0f);
        return data;
    }();
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    djfx::PadConfig config;
    config.trimStart = 0.25f;
    config.trimEnd = 0.75f;
    config.fadeInMs = 1;
    config.fadeOutMs = 1;
    sampler.configure(0, config);
    sampler.trigger(0, 120);
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(left > 0.0f && left < 0.03f, "fade-in begins from a low level at the trimmed start");
    for (int frame = 1; frame < 48; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(std::abs(left - 1.0f) < 1e-5f, "fade-in reaches full pad gain");
    for (int frame = 0; frame < 152; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(left > 0.0f && left < 0.03f, "fade-out reaches a low level at the trimmed end");
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(left == 0.0f && sampler.activeVoiceCount() == 0U, "trim end stops playback and releases the sample");
}

void testHoldLoopAndStopAll() {
    const std::array<float, 8U> pcm{1.0f, 1.0f, 0.5f, 0.5f, -0.5f, -0.5f, -1.0f, -1.0f};
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    djfx::PadConfig config;
    config.mode = djfx::PlaybackMode::ToggleLoop;
    sampler.configure(0, config);
    require(sampler.trigger(0, 120), "toggle loop starts");
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    std::array<float, 8U> captured{};
    for (auto& value : captured) {
        sampler.renderFrame(left, right, fxLeft, fxRight);
        value = left;
    }
    require(std::abs(captured[0] - captured[4]) < 1e-5f && std::abs(captured[3] - captured[7]) < 1e-5f,
            "toggle loop wraps at the trimmed end");
    require(sampler.trigger(0, 120), "second toggle tap requests loop stop");
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sampler.activeVoiceCount() == 0U, "toggle loop fades out and stops");

    config.mode = djfx::PlaybackMode::Hold;
    sampler.configure(0, config);
    sampler.trigger(0, 120);
    for (int frame = 0; frame < 4; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    sampler.release(0);
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sampler.activeVoiceCount() == 0U, "hold gate releases with a short ramp on pointer-up");

    config.mode = djfx::PlaybackMode::ToggleLoop;
    sampler.configure(0, config);
    sampler.trigger(0, 120);
    sampler.stopAll();
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sampler.activeVoiceCount() == 0U, "stop-all releases a looping voice");
}

void testRetriggerPoliciesAndChoke() {
    const std::array<float, 400U> pcm = [] {
        std::array<float, 400U> data{};
        data.fill(0.5f);
        return data;
    }();
    djfx::SampleBuffer first;
    first.samples = pcm.data();
    first.frameCount = pcm.size() / 2U;
    djfx::SampleBuffer second;
    second.samples = pcm.data();
    second.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &first);
    sampler.setSample(1, &second);
    djfx::PadConfig config;
    config.retrigger = djfx::RetriggerPolicy::Ignore;
    sampler.configure(0, config);
    sampler.configure(1, config);
    sampler.trigger(0, 120);
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    sampler.renderFrame(left, right, fxLeft, fxRight);
    sampler.trigger(0, 120);
    require(sampler.activeVoiceCount() == 1U, "ignore policy does not create a second same-pad voice");
    config.retrigger = djfx::RetriggerPolicy::Overlap;
    sampler.configure(0, config);
    sampler.trigger(0, 120);
    require(sampler.activeVoiceCount() == 2U, "overlap policy creates a second same-pad voice");
    sampler.stopAll();
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    config.retrigger = djfx::RetriggerPolicy::Restart;
    config.chokeGroup = 1;
    sampler.configure(0, config);
    sampler.configure(1, config);
    sampler.trigger(0, 120);
    sampler.trigger(1, 120);
    require(sampler.activeVoiceCount() == 2U, "choke transitions keep a short release tail");
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(first.activeVoices.load() == 0U && second.activeVoices.load() == 1U,
            "a choke group fades the prior pad and leaves the new pad active");
    sampler.stopAll();
    for (int frame = 0; frame < 64; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
}

void testQuantizeAndFxBus() {
    const std::array<float, 80U> pcm = [] {
        std::array<float, 80U> data{};
        data.fill(0.5f);
        return data;
    }();
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    djfx::PadConfig config;
    config.routeThroughFx = true;
    config.quantizeDivision = 1;
    sampler.configure(0, config);
    sampler.trigger(0, 120);
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    for (int frame = 0; frame < 24000; ++frame) {
        sampler.renderFrame(left, right, fxLeft, fxRight);
        require(fxLeft == 0.0f && left == 0.0f, "beat-quantized pad waits for the next grid");
    }
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(std::abs(fxLeft - 0.5f) < 1e-5f && left == 0.0f, "quantized sample enters only the selected FX bus");
}

void testPadProgressTracksTheNewestVoice() {
    const std::array<float, 400U> pcm = [] {
        std::array<float, 400U> data{};
        data.fill(0.25f);
        return data;
    }();
    djfx::SampleBuffer sample;
    sample.samples = pcm.data();
    sample.frameCount = pcm.size() / 2U;
    djfx::SamplerCore sampler;
    sampler.setSample(0, &sample);
    require(sampler.progress(0) < 0.0f, "idle pad has no progress value");
    sampler.trigger(0, 120);
    require(sampler.progress(0) == 0.0f, "newly triggered pad reports its start");
    float left = 0.0f, right = 0.0f, fxLeft = 0.0f, fxRight = 0.0f;
    for (int frame = 0; frame < 100; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sampler.progress(0) > 0.49f && sampler.progress(0) < 0.51f,
            "progress follows the current sample cursor");
    for (int frame = 0; frame < 100; ++frame) sampler.renderFrame(left, right, fxLeft, fxRight);
    sampler.renderFrame(left, right, fxLeft, fxRight);
    require(sampler.progress(0) < 0.0f, "finished one-shot clears its progress state");
}
void testIsolatorNeutralReconstructionAndCut() {
    djfx::ThreeBandIsolator isolator(48000);
    const std::array<float, 5> frequencies{80.0f, 250.0f, 1000.0f, 2500.0f, 10000.0f};
    for (const float frequency : frequencies) {
        isolator.reset();
        isolator.setParameters(false, 1.0f, 1.0f, 1.0f);
        isolator.beginBlock();
        double inputEnergy = 0.0;
        double outputEnergy = 0.0;
        for (int frame = 0; frame < 12000; ++frame) {
            const float input = 0.2f * std::sin(2.0f * 3.14159265f * frequency * frame / 48000.0f);
            const auto output = isolator.process(input, input);
            if (frame >= 4000) {
                inputEnergy += static_cast<double>(input) * input;
                outputEnergy += static_cast<double>(output.left) * output.left;
            }
        }
        const float inputRms = static_cast<float>(std::sqrt(inputEnergy / 8000.0));
        const float outputRms = static_cast<float>(std::sqrt(outputEnergy / 8000.0));
        require(std::abs(outputRms - inputRms) / inputRms < 0.025f,
                "neutral isolator preserves magnitude across crossover bands");
    }

    isolator.reset();
    isolator.setParameters(true, 0.0f, 1.0f, 1.0f);
    isolator.beginBlock();
    float peak = 0.0f;
    for (int frame = 0; frame < 12000; ++frame) {
        const float low = 0.2f * std::sin(2.0f * 3.14159265f * 100.0f * frame / 48000.0f);
        const auto output = isolator.process(low, low);
        if (frame > 3000) peak = std::max(peak, std::abs(output.left));
        require(std::isfinite(output.left), "isolator output stays finite");
    }
    require(peak < 0.01f, "low-band cut suppresses a low-frequency tone");
}

void testBeatRepeatCapturesAndLoopsMusicalWindow() {
    constexpr int sampleRate = 8000;
    djfx::BeatRepeatCore repeat(sampleRate);
    for (int frame = 0; frame < 1000; ++frame) {
        const float input = static_cast<float>(frame % 251) * 0.0005f;
        repeat.process(input, -input);
    }
    repeat.setParameters(true, 4);
    repeat.beginBlock(120);
    std::array<float, 1000> captured{};
    for (auto& sample : captured) sample = repeat.process(0.0f, 0.0f).left;
    for (int frame = 600; frame < 1000 - 250; ++frame) {
        require(std::abs(captured[static_cast<std::size_t>(frame)] -
                         captured[static_cast<std::size_t>(frame + 250)]) < 1e-5f,
                "1/16 beat repeat loops its captured musical window");
    }
    repeat.setParameters(false, 4);
    repeat.beginBlock(120);
    float dry = 0.0f;
    for (int frame = 0; frame < 1024; ++frame) dry = repeat.process(0.1f, -0.1f).left;
    require(std::abs(dry - 0.1f) < 1e-4f, "disabling repeat returns smoothly to live input");
}

void testBuildupGeneratesBoundedOriginalEffects() {
    djfx::BuildupCore buildup(48000);
    buildup.setParameters(false, 1.0f, 0.75f);
    buildup.beginBlock(120);
    const auto dry = buildup.process(0.1f, -0.1f);
    require(std::abs(dry.left - 0.1f) < 1e-5f, "inactive buildup stays dry");

    buildup.setParameters(true, 1.0f, 0.75f);
    buildup.beginBlock(120);
    float peak = 0.0f;
    float energy = 0.0f;
    for (int frame = 0; frame < 12000; ++frame) {
        const auto output = buildup.process(0.0f, 0.0f);
        require(std::isfinite(output.left) && std::isfinite(output.right), "buildup output remains finite");
        peak = std::max(peak, std::max(std::abs(output.left), std::abs(output.right)));
        energy += output.left * output.left + output.right * output.right;
    }
    require(energy > 0.1f, "buildup synthesizes noise, riser and roll energy");
    require(peak <= 0.999f, "buildup output stays under the limiter ceiling");
}


void testStereoRingInterpolatesFractionalFrames() {
    djfx::StereoRing ring;
    const std::array<float, 12> source{
        0.0f, 0.0f, 1.0f, 1.0f, 2.0f, 2.0f, 3.0f, 3.0f, 4.0f, 4.0f, 5.0f, 5.0f
    };
    require(ring.push(source.data(), 6) == 0, "ring accepts a complete input block");
    float left = 0.0f;
    float right = 0.0f;
    const std::array<float, 4> expected{0.0f, 0.5f, 1.0f, 1.5f};
    for (const float sample : expected) {
        require(ring.popResampled(left, right, 0.5f), "fractional ring read has two source frames");
        require(std::abs(left - sample) < 1e-5f && std::abs(right - sample) < 1e-5f,
                "ring linearly interpolates stereo samples at the requested phase");
    }
    djfx::StereoRing empty;
    require(!empty.popResampled(left, right, 1.0f), "empty ring reports an underflow without advancing");
}

void testAdaptiveDriftCorrectorTracksClockOffsetWithinBounds() {
    for (const float sourceDriftPpm : {1500.0f, -1500.0f}) {
        djfx::AdaptiveDriftCorrector corrector;
        double queuedFrames = static_cast<double>(djfx::AdaptiveDriftCorrector::kTargetFrames);
        double minimumFrames = queuedFrames;
        double maximumFrames = queuedFrames;
        float ratio = 1.0f;
        for (int block = 0; block < 9000; ++block) {
            ratio = corrector.update(static_cast<std::size_t>(queuedFrames), 480, 48000);
            require(ratio >= 0.995f && ratio <= 1.005f, "drift correction stays within the 0.5 percent safety bound");
            queuedFrames += (sourceDriftPpm / 1'000'000.0 + 1.0 - ratio) * 480.0;
            minimumFrames = std::min(minimumFrames, queuedFrames);
            maximumFrames = std::max(maximumFrames, queuedFrames);
        }
        require(minimumFrames > 128.0 && maximumFrames < 2048.0,
                "synthetic independent clocks stay inside a safe ring occupancy window");
        require(std::abs((ratio - 1.0f) * 1'000'000.0f - sourceDriftPpm) < 250.0f,
                "adaptive ratio converges toward both positive and negative clock offsets");
    }

    djfx::AdaptiveDriftCorrector bounded;
    float high = 1.0f;
    float low = 1.0f;
    for (int block = 0; block < 400; ++block) {
        high = bounded.update(djfx::StereoRing::kCapacity, 480, 48000);
    }
    require(high <= 1.005f && high > 1.0f, "high ring fill increases the consumption ratio");
    bounded.reset();
    for (int block = 0; block < 400; ++block) low = bounded.update(0, 480, 48000);
    require(low >= 0.995f && low < 1.0f, "low ring fill decreases the consumption ratio");
}

}

int main() {
    testSilenceAndFiniteOutput();
    testDryEndpoint();
    testLimiterAndNonFiniteInput();
    testFilterParametersStayFinite();
    testEchoFeedbackIsBounded();
    testPadConfigRoundTrip();
    testReverseAndPitchPlayback();
    testBreakReleaseCore();
    testSliceAssignmentsShareOneSample();
    testRapidRestartDoesNotStack();
    testTrimAndFade();
    testHoldLoopAndStopAll();
    testRetriggerPoliciesAndChoke();
    testQuantizeAndFxBus();
    testPadProgressTracksTheNewestVoice();
    testIsolatorNeutralReconstructionAndCut();
    testBeatRepeatCapturesAndLoopsMusicalWindow();
    testBuildupGeneratesBoundedOriginalEffects();
    testStereoRingInterpolatesFractionalFrames();
    testAdaptiveDriftCorrectorTracksClockOffsetWithinBounds();
    std::cout << "20 native DSP, ring and sampler checks passed\n";
    return 0;
}

