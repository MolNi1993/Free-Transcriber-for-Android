cmake_minimum_required(VERSION 3.18.1)
project(whisper_android)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 11)

set(W ${CMAKE_SOURCE_DIR}/whisper)

add_library(
        whisper_android
        SHARED
        ${W}/ggml.c
        ${W}/ggml-alloc.c
        ${W}/ggml-backend.c
        ${W}/ggml-quants.c
        ${W}/whisper.cpp
        ${CMAKE_SOURCE_DIR}/jni.c
)

find_library(LOG_LIB log)
target_link_libraries(whisper_android ${LOG_LIB} android)

target_include_directories(whisper_android PRIVATE ${W})

# Baseline flags for broad device compatibility. arm64-v8a has NEON by default.
target_compile_options(whisper_android PRIVATE -O3 -DNDEBUG -pthread)
target_compile_options(whisper_android PRIVATE -fvisibility=hidden -fvisibility-inlines-hidden)
target_compile_options(whisper_android PRIVATE -ffunction-sections -fdata-sections)
# Keep absolute build paths out of the library (assert messages use __FILE__).
target_compile_options(whisper_android PRIVATE -ffile-prefix-map=${CMAKE_SOURCE_DIR}=.)
target_link_options(whisper_android PRIVATE -Wl,--gc-sections)
# 16 KB page size support (Android 15+ devices).
target_link_options(whisper_android PRIVATE -Wl,-z,max-page-size=16384)
