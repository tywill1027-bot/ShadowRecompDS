@echo off
rem Stage 1 of the DXC Android cross-build: build llvm-tblgen and clang-tblgen
rem for the Windows host. Usage: build_dxc_host_tblgen.bat <dxc-source-dir> <build-dir>
setlocal
set DXC_SRC=%~1
set BUILD_DIR=%~2
if "%DXC_SRC%"=="" goto usage
if "%BUILD_DIR%"=="" goto usage

call "C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\VC\Auxiliary\Build\vcvars64.bat" >nul || exit /b 1

cmake -S "%DXC_SRC%" -B "%BUILD_DIR%" -G Ninja ^
  -C "%DXC_SRC%\cmake\caches\PredefinedParams.cmake" ^
  -DCMAKE_BUILD_TYPE=Release ^
  -DCMAKE_C_COMPILER="C:/Program Files/LLVM/bin/clang-cl.exe" -DCMAKE_CXX_COMPILER="C:/Program Files/LLVM/bin/clang-cl.exe" ^
  -DHLSL_INCLUDE_TESTS=OFF -DSPIRV_BUILD_TESTS=OFF -DLLVM_INCLUDE_TESTS=OFF ^
  -DCLANG_INCLUDE_TESTS=OFF -DLLVM_APPEND_VC_REV=OFF || exit /b 1

cmake --build "%BUILD_DIR%" --target llvm-tblgen clang-tblgen || exit /b 1
echo HOST_TBLGEN_OK
exit /b 0

:usage
echo usage: build_dxc_host_tblgen.bat ^<dxc-source-dir^> ^<build-dir^>
exit /b 2
