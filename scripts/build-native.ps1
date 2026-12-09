# Builds the C++ engine on Windows and stages it for the Kotlin app.
# Requires CMake 3.20+, the .NET-free Visual Studio "Desktop development with
# C++" workload (or LLVM/clang), and a JDK on JAVA_HOME.
param(
    [string]$Config = "Release"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root "engine\build"

cmake -S (Join-Path $root "engine") -B $build -DCMAKE_BUILD_TYPE=$Config
if ($LASTEXITCODE -ne 0) { throw "cmake configure failed" }

cmake --build $build --config $Config --parallel
if ($LASTEXITCODE -ne 0) { throw "cmake build failed" }

$dest = Join-Path $root "app\src\main\resources\native\windows-x64"
New-Item -ItemType Directory -Force -Path $dest | Out-Null

$candidates = @(
    (Join-Path $build "$Config\scorp_engine.dll"),
    (Join-Path $build "scorp_engine.dll")
)
$dll = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $dll) { throw "scorp_engine.dll not found under $build" }

Copy-Item $dll $dest -Force
Write-Host "staged $dest\scorp_engine.dll"
