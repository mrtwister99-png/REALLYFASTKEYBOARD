cmake_minimum_required(VERSION 3.22.1)
project(faztwhisper C CXX)

# Offline diktovani: whisper.cpp (MIT, v1.9.6) a nase tenke JNI. Prekladaji se jen potrebne soubory, bez GPU.
set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(W ${CMAKE_CURRENT_SOURCE_DIR}/whisper.cpp)
set(G ${W}/ggml/src)

set(SOURCES
    whisper_jni.cpp
    ${W}/src/whisper.cpp
    ${W}/src/aneforge/whisper-aneforge.cpp
    ${G}/ggml.c
    ${G}/ggml.cpp
    ${G}/ggml-alloc.c
    ${G}/ggml-backend.cpp
    ${G}/ggml-backend-dl.cpp
    ${G}/ggml-backend-meta.cpp
    ${G}/ggml-backend-reg.cpp
    ${G}/ggml-opt.cpp
    ${G}/ggml-quants.c
    ${G}/ggml-threading.cpp
    ${G}/gguf.cpp
    ${G}/ggml-cpu/ggml-cpu.c
    ${G}/ggml-cpu/ggml-cpu.cpp
    ${G}/ggml-cpu/repack.cpp
    ${G}/ggml-cpu/hbm.cpp
    ${G}/ggml-cpu/quants.c
    ${G}/ggml-cpu/traits.cpp
    ${G}/ggml-cpu/binary-ops.cpp
    ${G}/ggml-cpu/unary-ops.cpp
    ${G}/ggml-cpu/vec.cpp
    ${G}/ggml-cpu/ops.cpp
    ${G}/ggml-cpu/tiled/tiled.cpp
    ${G}/ggml-cpu/tiled/tiled-kernel.cpp
    ${G}/ggml-cpu/llamafile/sgemm.cpp
    ${G}/ggml-cpu/arch/arm/quants.c
    ${G}/ggml-cpu/arch/arm/repack.cpp
)

# Jedna samostatna knihovna na kazdou variantu procesoru; aplikace si za behu vybere (WhisperNative).
function(whisper_variant name)
    add_library(${name} SHARED ${SOURCES})
    target_include_directories(${name} PRIVATE ${W}/include ${W}/src ${W}/ggml/include ${G} ${G}/ggml-cpu)
    target_compile_definitions(${name} PRIVATE
        GGML_USE_CPU GGML_USE_LLAMAFILE _GNU_SOURCE NDEBUG
        WHISPER_VERSION="1.9.6")
    # I ladici APK potrebuje optimalizaci, jinak by prepis trval minuty.
    target_compile_options(${name} PRIVATE -O3 -fvisibility=hidden -ffunction-sections -fdata-sections ${ARGN})
    # 16 KB stranky vyzaduje Google Play.
    target_link_options(${name} PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,-z,max-page-size=16384)
    target_link_libraries(${name} log)
endfunction()

if(ANDROID_ABI STREQUAL "arm64-v8a")
    whisper_variant(faztwhisper -march=armv8-a)
    whisper_variant(faztwhisper_dotprod -march=armv8.2-a+fp16+dotprod)
else()
    whisper_variant(faztwhisper -mfpu=neon-vfpv4)
endif()
