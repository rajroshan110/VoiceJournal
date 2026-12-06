cmake_minimum_required(VERSION 3.22.1)

project("whisper_jni" C CXX ASM)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# Enable dynamic ggml backend dispatch and disable OpenMP / host-native tuning for Android portability
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(GGML_CPU_ALL_VARIANTS ON CACHE BOOL "" FORCE)
    set(GGML_LLAMAFILE ON CACHE BOOL "" FORCE)
else()
    set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "" FORCE)
    set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
endif()
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)

# Ensure ggml_add_backend_library (MODULE targets) outputs .so files into AGP's jniLibs directory
if(CMAKE_LIBRARY_OUTPUT_DIRECTORY AND NOT CMAKE_RUNTIME_OUTPUT_DIRECTORY)
    set(CMAKE_RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}")
endif()

# Global optimization flags (avoid -ffast-math so ggml isnan/isinf remain exact)
add_compile_options(-O3 -DNDEBUG)

# Keep NEON enabled on 32-bit armeabi-v7a; arm64-v8a uses per-variant -march flags in ggml-cpu
if(ANDROID_ABI STREQUAL "armeabi-v7a")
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
