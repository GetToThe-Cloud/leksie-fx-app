cmake_minimum_required(VERSION 3.22)
project(djfx_dsp_tests LANGUAGES CXX)

enable_testing()
add_executable(djfx_dsp_tests
    dsp_core_test.cpp
    ../../main/cpp/dsp_core.cpp
    ../../main/cpp/sampler_core.cpp
    ../../main/cpp/three_band_isolator.cpp
    ../../main/cpp/beat_repeat_core.cpp
    ../../main/cpp/buildup_core.cpp
    ../../main/cpp/break_release_core.cpp
)
target_compile_features(djfx_dsp_tests PRIVATE cxx_std_17)
target_compile_options(djfx_dsp_tests PRIVATE -Wall -Wextra -Wpedantic)
add_test(NAME djfx_dsp_tests COMMAND djfx_dsp_tests)

