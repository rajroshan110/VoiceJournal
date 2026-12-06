cmake_minimum_required(VERSION 3.22.1)

project("whisper_jni" C CXX ASM)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# Force static ggml build and disable OpenMP / host-native tuning for Android portability
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)

# Global optimization flags (avoid -ffast-math so ggml isnan/isinf remain exact)
add_compile_options(-O3 -DNDEBUG)

# Safe Android 10+ (minSdk 29) CPU baseline flags; avoid forcing armv8.2-a+fp16 to prevent SIGILL on ARMv8.0 devices
if(ANDROID_ABI STREQUAL "arm64-v8a")
    add_compile_options(-march=armv8-a)
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    add_compile_options(-mfpu=neon)
endif()

add_subdirectory(whisper/ggml)

# Generate a no-op aneforge stub header in the build directory for vendored whisper.cpp v1.9.6
set(WHISPER_STUB_DIR "${CMAKE_CURRENT_BINARY_DIR}/generated_stubs")
file(MAKE_DIRECTORY "${WHISPER_STUB_DIR}/aneforge")
file(WRITE "${WHISPER_STUB_DIR}/aneforge/whisper-aneforge.h"
"#pragma once\n"
"struct whisper_aneforge_context {};\n"
"static inline struct whisper_aneforge_context * whisper_aneforge_init(const char *) { return nullptr; }\n"
"static inline void whisper_aneforge_free(struct whisper_aneforge_context *) {}\n"
"static inline void whisper_aneforge_encode(const struct whisper_aneforge_context *, int, int, float *, float *) {}\n"
)

add_library(
    whisper_jni
    SHARED
    whisper-jni.cpp
    whisper/src/whisper.cpp
)

target_compile_definitions(
    whisper_jni
    PRIVATE
    WHISPER_VERSION="1.9.6"
)

target_include_directories(
    whisper_jni
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/whisper/include
    ${CMAKE_CURRENT_SOURCE_DIR}/whisper/src
    ${CMAKE_CURRENT_SOURCE_DIR}/whisper/ggml/include
    ${CMAKE_CURRENT_SOURCE_DIR}/whisper/ggml/src
    ${WHISPER_STUB_DIR}
)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(
    whisper_jni
    PRIVATE
    ggml
    ${log-lib}
    ${android-lib}
)
