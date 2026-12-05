if (ANDROID)
    # Cross-compiling: build-time shaders are compiled with the host's dxc, while the
    # game links the Android build of libdxcompiler.so (see android/scripts/build_dxc_android.sh).
    set(_dxc_bin "${SHADOW_RECOMP_TOOLS_ROOT}/XShaderRecomp/thirdparty/dxc-bin")
    if (CMAKE_HOST_WIN32)
        set(DIRECTX_DXC_TOOL "${_dxc_bin}/bin/x64/dxc.exe" CACHE INTERNAL "")
    else()
        set(DIRECTX_DXC_TOOL "LD_LIBRARY_PATH=${_dxc_bin}/lib/x64" "${_dxc_bin}/bin/x64/dxc-linux" CACHE INTERNAL "")
    endif()

    if (NOT EXISTS "${SHADOW_RECOMP_ANDROID_DXCOMPILER}")
        message(FATAL_ERROR "Set SHADOW_RECOMP_ANDROID_DXCOMPILER to the Android libdxcompiler.so")
    endif()
    add_library(Microsoft::DirectXShaderCompiler SHARED IMPORTED GLOBAL)
    target_include_directories(Microsoft::DirectXShaderCompiler INTERFACE "${_dxc_bin}/inc")
    set_property(TARGET Microsoft::DirectXShaderCompiler PROPERTY IMPORTED_LOCATION "${SHADOW_RECOMP_ANDROID_DXCOMPILER}")
    set_property(TARGET Microsoft::DirectXShaderCompiler PROPERTY IMPORTED_NO_SONAME TRUE)
endif()

if (NOT CMAKE_CROSSCOMPILING)
    add_subdirectory(${SHADOW_RECOMP_TOOLS_ROOT}/bc_diff)
endif()
# Retain XboxUtils for the runtime, without building the legacy CLI/analyzer.
add_subdirectory(${SHADOW_RECOMP_TOOLS_ROOT}/XboxRecomp EXCLUDE_FROM_ALL)
if (ANDROID)
    # Only XShaderRecompLib is needed on device; skip building the standalone tool.
    add_subdirectory(${SHADOW_RECOMP_TOOLS_ROOT}/XShaderRecomp EXCLUDE_FROM_ALL)
else()
    add_subdirectory(${SHADOW_RECOMP_TOOLS_ROOT}/XShaderRecomp)
endif()

if (NOT CMAKE_CROSSCOMPILING)
    add_subdirectory(${SHADOW_RECOMP_TOOLS_ROOT}/file_to_c)
endif()
