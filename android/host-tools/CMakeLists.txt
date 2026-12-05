# Host-side build tools needed when cross-compiling ShadowRecomp for Android.
# Build this once for the build machine, then pass the resulting directory to the
# Android configure step as -DSHADOW_RECOMP_HOST_TOOLS_DIR=<build-dir>/bin.
cmake_minimum_required(VERSION 3.20)
project(ShadowRecompHostTools C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY ${CMAKE_BINARY_DIR}/bin)
set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded")

set(REPO_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../..)

set(ZSTD_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_STATIC ON CACHE BOOL "" FORCE)
set(ZSTD_BUILD_TESTS OFF CACHE BOOL "" FORCE)
add_subdirectory(${REPO_ROOT}/tools/XShaderRecomp/thirdparty/zstd/build/cmake zstd)

add_subdirectory(${REPO_ROOT}/tools/file_to_c file_to_c)
