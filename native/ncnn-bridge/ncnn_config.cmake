# Copyright (c) 2026 Christian Kierdorf
# SPDX-License-Identifier: MIT

# Build configuration of the bundled NCNN: CPU only, and only the layers the Basic Pitch model uses.
# Include this file before add_subdirectory(<ncnn>).
#
# NCNN_SOURCE_DIR must point to the NCNN checkout.

function(bluesharp_ncnn_set name value)
    set(${name} ${value} CACHE BOOL "" FORCE)
endfunction()

bluesharp_ncnn_set(NCNN_SHARED_LIB OFF)
bluesharp_ncnn_set(NCNN_INSTALL_SDK OFF)
bluesharp_ncnn_set(NCNN_BUILD_TOOLS OFF)
bluesharp_ncnn_set(NCNN_BUILD_EXAMPLES OFF)
bluesharp_ncnn_set(NCNN_BUILD_BENCHMARK OFF)
bluesharp_ncnn_set(NCNN_BUILD_TESTS OFF)
bluesharp_ncnn_set(NCNN_PYTHON OFF)
bluesharp_ncnn_set(NCNN_C_API OFF)
bluesharp_ncnn_set(NCNN_VULKAN OFF)
bluesharp_ncnn_set(NCNN_BENCHMARK OFF)

# The app hands over audio samples and never asks NCNN to touch pixels.
bluesharp_ncnn_set(NCNN_PIXEL OFF)
bluesharp_ncnn_set(NCNN_PIXEL_ROTATE OFF)
bluesharp_ncnn_set(NCNN_PIXEL_AFFINE OFF)
bluesharp_ncnn_set(NCNN_PIXEL_DRAWING OFF)
bluesharp_ncnn_set(NCNN_SIMPLEOCV OFF)

# The network computes in single precision throughout, so that the same audio gives the same
# result on every device. The reduced-precision code paths are left out, which also keeps the
# library small.
bluesharp_ncnn_set(NCNN_INT8 OFF)
bluesharp_ncnn_set(NCNN_BF16 OFF)
bluesharp_ncnn_set(NCNN_WEIGHT_QUANT OFF)
bluesharp_ncnn_set(NCNN_ARM82 OFF)
bluesharp_ncnn_set(NCNN_ARM82DOT OFF)
bluesharp_ncnn_set(NCNN_ARM82FP16FML OFF)
bluesharp_ncnn_set(NCNN_ARM84BF16 OFF)
bluesharp_ncnn_set(NCNN_ARM84I8MM OFF)
bluesharp_ncnn_set(NCNN_ARM86SVE OFF)
bluesharp_ncnn_set(NCNN_ARM86SVE2 OFF)
bluesharp_ncnn_set(NCNN_ARM86SVEBF16 OFF)
bluesharp_ncnn_set(NCNN_ARM86SVEI8MM OFF)
bluesharp_ncnn_set(NCNN_ARM86SVEF32MM OFF)

# x86_64 only runs on emulators: keep the common instruction sets, drop the rare and large ones.
bluesharp_ncnn_set(NCNN_AVX512 OFF)
bluesharp_ncnn_set(NCNN_AVXVNNI OFF)
bluesharp_ncnn_set(NCNN_AVXVNNIINT8 OFF)
bluesharp_ncnn_set(NCNN_AVXVNNIINT16 OFF)
bluesharp_ncnn_set(NCNN_AVXNECONVERT OFF)
bluesharp_ncnn_set(NCNN_XOP OFF)
bluesharp_ncnn_set(NCNN_FMA4 OFF)

# Layers of the shipped model (see base/src/main/resources/basic_pitch/nmp.ncnn.param) ...
set(BLUESHARP_NCNN_MODEL_LAYERS
    Input BinaryOp Concat Convolution Crop Padding Permute Reduction Slice Split UnaryOp)
# ... and the layers NCNN creates on its own behalf for it: borders, layout changes, fused
# activations.
set(BLUESHARP_NCNN_HELPER_LAYERS Packing Cast Flatten ReLU Sigmoid)

# Every other layer NCNN knows is switched off. The list is read from NCNN itself, so a newer NCNN
# with more layers stays reduced without touching this file.
file(STRINGS "${NCNN_SOURCE_DIR}/src/CMakeLists.txt" _ncnn_layer_lines REGEX "^ncnn_add_layer\\(")
set(_kept "")
foreach(_line IN LISTS _ncnn_layer_lines)
    string(REGEX REPLACE "^ncnn_add_layer\\(([A-Za-z0-9_]+).*" "\\1" _layer "${_line}")
    string(TOLOWER "${_layer}" _lower)
    if(_layer IN_LIST BLUESHARP_NCNN_MODEL_LAYERS OR _layer IN_LIST BLUESHARP_NCNN_HELPER_LAYERS)
        bluesharp_ncnn_set(WITH_LAYER_${_lower} ON)
        list(APPEND _kept ${_layer})
    else()
        bluesharp_ncnn_set(WITH_LAYER_${_lower} OFF)
    endif()
endforeach()
foreach(_layer IN LISTS BLUESHARP_NCNN_MODEL_LAYERS BLUESHARP_NCNN_HELPER_LAYERS)
    if(NOT _layer IN_LIST _kept)
        message(FATAL_ERROR "NCNN has no layer named ${_layer}; check ncnn_config.cmake")
    endif()
endforeach()
