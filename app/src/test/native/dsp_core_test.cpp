#include "../../main/cpp/dsp_core.h"

#include <algorithm>
#include <cmath>
#include <cstdlib>
#include <iostream>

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
}

int main() {
    testSilenceAndFiniteOutput();
    testDryEndpoint();
    testLimiterAndNonFiniteInput();
    testFilterParametersStayFinite();
    testEchoFeedbackIsBounded();
    std::cout << "5 native DSP checks passed\n";
    return 0;
}
