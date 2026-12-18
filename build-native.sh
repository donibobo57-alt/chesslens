#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK 27.2.12479018}"
for abi in arm64-v8a x86_64; do
  case "$abi" in
    arm64-v8a) compiler=aarch64-linux-android29-clang++ ;;
    x86_64) compiler=x86_64-linux-android29-clang++ ;;
  esac
  mkdir -p "app/src/main/jniLibs/$abi"
  "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/$compiler" -std=c++11 -O3 -DNDEBUG -DIS_64BIT -DUSE_POPCNT -fPIE -pie -static-libstdc++ -pthread -Wl,-z,max-page-size=16384 Stockfish-sf_11/src/*.cpp Stockfish-sf_11/src/syzygy/tbprobe.cpp -o "app/src/main/jniLibs/$abi/libstockfish.so"
  "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" "app/src/main/jniLibs/$abi/libstockfish.so"
done
