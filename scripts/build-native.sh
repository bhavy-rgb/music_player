#!/usr/bin/env bash
# Builds the C++ engine for the host platform and stages it where the Kotlin
# app expects to find it: app/src/main/resources/native/<os>-<arch>/.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
build_dir="$root/engine/build"
config="${1:-Release}"

cmake -S "$root/engine" -B "$build_dir" -DCMAKE_BUILD_TYPE="$config"
cmake --build "$build_dir" --config "$config" --parallel

case "$(uname -s)" in
  Darwin) os="macos"; lib="libscorp_engine.dylib" ;;
  Linux)  os="linux"; lib="libscorp_engine.so" ;;
  *)      echo "unsupported host: $(uname -s)" >&2; exit 1 ;;
esac

case "$(uname -m)" in
  arm64|aarch64) arch="arm64" ;;
  x86_64|amd64)  arch="x64" ;;
  *)             arch="$(uname -m)" ;;
esac

dest="$root/app/src/main/resources/native/$os-$arch"
mkdir -p "$dest"
cp "$build_dir/$lib" "$dest/"
echo "staged $dest/$lib"
