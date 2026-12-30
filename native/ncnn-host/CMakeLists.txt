# Copyright (c) 2026 Christian Kierdorf
# SPDX-License-Identifier: MIT
#
# The NCNN library of the desktop app and of the tests of :base: NCNN (external/ncnn, the same
# sources the Android app builds) linked statically with the JNI bridge the Android app uses too
# (native/ncnn-bridge/ncnn_jni.cpp). Driven by gradle/ncnn-host.gradle.
#
# Without OpenMP: not every desktop compiler brings it along, and its runtime does not survive
# being shut down and started again (see NcnnNet). NCNN's own threads are used instead.
cmake_minimum_required(VERSION 3.22)
project(bluesharp_ncnn CXX)

set(BRIDGE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../ncnn-bridge")
if(NOT DEFINED NCNN_SOURCE_DIR)
    set(NCNN_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../external/ncnn")
endif()
if(NOT DEFINED JAVA_HOME_DIR)
    message(FATAL_ERROR "JAVA_HOME_DIR is not set; build through gradle/ncnn-host.gradle")
endif()

set(CMAKE_CXX_STANDARD 11)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

# The same reduced NCNN as on Android (CPU only, single precision, the layers of the model), then
# the differences of a desktop build.
include("${BRIDGE_DIR}/ncnn_config.cmake")
bluesharp_ncnn_set(NCNN_OPENMP OFF)
bluesharp_ncnn_set(NCNN_SIMPLEOMP OFF)
bluesharp_ncnn_set(NCNN_THREADS ON)
bluesharp_ncnn_set(NCNN_DISABLE_RTTI ON)
bluesharp_ncnn_set(NCNN_DISABLE_EXCEPTION ON)
add_subdirectory("${NCNN_SOURCE_DIR}" ncnn EXCLUDE_FROM_ALL)

add_library(bluesharp_ncnn SHARED "${BRIDGE_DIR}/ncnn_jni.cpp")
target_include_directories(bluesharp_ncnn PRIVATE "${JAVA_HOME_DIR}/include")
if(WIN32)
    target_include_directories(bluesharp_ncnn PRIVATE "${JAVA_HOME_DIR}/include/win32")
    # No "lib" in front of the name, so that System.mapLibraryName finds it, and nothing of the
    # compiler's own runtime left to look for at load time.
    set_target_properties(bluesharp_ncnn PROPERTIES PREFIX "")
    target_link_options(bluesharp_ncnn PRIVATE -static -static-libgcc -static-libstdc++)
elseif(APPLE)
    target_include_directories(bluesharp_ncnn PRIVATE "${JAVA_HOME_DIR}/include/darwin")
    target_link_options(bluesharp_ncnn PRIVATE -Wl,-dead_strip)
else()
    target_include_directories(bluesharp_ncnn PRIVATE "${JAVA_HOME_DIR}/include/linux")
    # The C++ runtime goes into the library, so that it does not depend on the one of the system
    # it is installed on.
    target_link_options(bluesharp_ncnn PRIVATE -static-libgcc -static-libstdc++ -Wl,--gc-sections
                                               -Wl,--exclude-libs,ALL)
endif()
target_compile_options(bluesharp_ncnn PRIVATE -fno-rtti -fno-exceptions -ffunction-sections -fdata-sections)
target_link_libraries(bluesharp_ncnn PRIVATE ncnn)
