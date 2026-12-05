@echo off
rem Builds the host-side tools (file_to_c) used while cross-compiling for Android.
rem Usage: build_host_tools.bat <build-dir>
setlocal
set BUILD_DIR=%~1
if "%BUILD_DIR%"=="" set BUILD_DIR=%~dp0..\..\out\host-tools

call "C:\Program Files (x86)\Microsoft Visual Studio\2022\BuildTools\VC\Auxiliary\Build\vcvars64.bat" >nul || exit /b 1

cmake -S "%~dp0..\host-tools" -B "%BUILD_DIR%" -G Ninja -DCMAKE_BUILD_TYPE=Release ^
  -DCMAKE_C_COMPILER="C:/Program Files/LLVM/bin/clang-cl.exe" ^
  -DCMAKE_CXX_COMPILER="C:/Program Files/LLVM/bin/clang-cl.exe" || exit /b 1
cmake --build "%BUILD_DIR%" || exit /b 1
echo HOST_TOOLS_OK
