cmake_minimum_required(VERSION 3.22.1)
project(djfx_audio LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(djfx_audio SHARED
    native_audio.cpp
    dsp_core.cpp
    three_band_isolator.cpp
    beat_repeat_core.cpp
    buildup_core.cpp
    break_release_core.cpp
    sampler_core.cpp
)
target_compile_features(djfx_audio PRIVATE cxx_std_17)
target_compile_options(djfx_audio PRIVATE -Wall -Wextra -Wpedantic)
target_link_libraries(djfx_audio PRIVATE oboe::oboe log android)

