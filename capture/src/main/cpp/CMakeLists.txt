cmake_minimum_required(VERSION 3.22)
project(denoise C)

set(R ${CMAKE_CURRENT_SOURCE_DIR}/rnnoise/src)
add_library(denoise SHARED denoise_jni.c
    ${R}/denoise.c ${R}/rnn.c ${R}/pitch.c ${R}/kiss_fft.c ${R}/celt_lpc.c ${R}/nnet.c ${R}/nnet_default.c
    ${R}/parse_lpcnet_weights.c ${R}/rnnoise_data.c ${R}/rnnoise_tables.c)
target_include_directories(denoise PRIVATE rnnoise/include ${R} shim)
# Optimised also in the debug build: it runs on the audio thread.
target_compile_options(denoise PRIVATE -O3)
target_link_libraries(denoise m)
