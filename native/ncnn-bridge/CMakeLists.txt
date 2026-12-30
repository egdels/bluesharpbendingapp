# Copyright (c) 2026 Christian Kierdorf
# SPDX-License-Identifier: MIT

# libbluesharp_ncnn.so for Android: the reduced NCNN (statically linked) plus the JNI bridge the
# app talks to. Built by android/app/ncnn.gradle, one library per ABI. The desktop library is
# built from native/ncnn-host.

cmake_minimum_required(VERSION 3.22)
project(bluesharp_ncnn CXX)

if(NOT DEFINED NCNN_SOURCE_DIR)
    set(NCNN_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../external/ncnn")
endif()
include("${CMAKE_CURRENT_SOURCE_DIR}/ncnn_config.cmake")
add_subdirectory("${NCNN_SOURCE_DIR}" ncnn EXCLUDE_FROM_ALL)

add_library(bluesharp_ncnn SHARED ncnn_jni.cpp)
target_compile_options(bluesharp_ncnn PRIVATE -fno-rtti -fno-exceptions -fvisibility=hidden
                                              -ffunction-sections -fdata-sections)
# The bridge has a parallel loop of its own (band_convolution.h); NCNN brings the OpenMP runtime.
target_compile_options(bluesharp_ncnn PRIVATE -fopenmp)
target_link_libraries(bluesharp_ncnn PRIVATE ncnn android log)
target_link_options(bluesharp_ncnn PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL
                                           -Wl,--build-id=none -Wl,-z,max-page-size=16384)
