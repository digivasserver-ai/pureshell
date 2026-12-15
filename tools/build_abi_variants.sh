#!/bin/bash
# Build x86_64, x86 (32-bit) and armeabi-v7a (32-bit ARM) variants
# for Android emulators and older/32-bit devices.
# Uses the NDK wrapper clang (execs Termux clang with the NDK resource dir):
# Termux clang alone lacks x86/x86_64 Android runtime libs
# (libclang_rt.builtins.a) — verified 2026-12-13.
# Outputs (gitignored binaries, built at APK build time):
#   pureshell-sdk/src/main/prebuilt/x86_64/libptyjni.so
#   pureshell-sdk/src/main/prebuilt/x86/libptyjni.so
#   pureshell-sdk/src/main/assets/bin/x86_64/sh
#   pureshell-sdk/src/main/assets/bin/x86/sh
#   pureshell-sdk/src/main/prebuilt/armeabi-v7a/libptyjni.so
#   pureshell-sdk/src/main/assets/bin/armeabi-v7a/sh
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -d "$ROOT/app/src/main/c" ] || ROOT=/root/pureshell
export ANDROID_HOME="${ANDROID_HOME:-/root/android-sdk}"
NDK="${NDK:-$ANDROID_HOME/ndk/29.0.14206865/toolchains/llvm/prebuilt/linux-x86_64}"
CLANG="$NDK/bin/clang"
SYSROOT="$NDK/sysroot"
JAVA_HOME="${JAVA_HOME:-/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk}"
[ -d "$JAVA_HOME/include" ] || JAVA_HOME=$(dirname "$(dirname "$(command -v javac)")")

build_variant() {
  local target="$1" abi="$2"
  mkdir -p "$ROOT/pureshell-sdk/src/main/prebuilt/$abi" "$ROOT/pureshell-sdk/src/main/assets/bin/$abi"
  "$CLANG" --target="$target" --sysroot="$SYSROOT" -O2 \
    -ffile-prefix-map="$ROOT=." -fmacro-prefix-map="$ROOT=." -Wl,--build-id=none \
    -o "$ROOT/pureshell-sdk/src/main/assets/bin/$abi/sh" \
    "$ROOT/app/src/main/c/shell.c"
  chmod 755 "$ROOT/pureshell-sdk/src/main/assets/bin/$abi/sh"
  "$CLANG" --target="$target" --sysroot="$SYSROOT" \
    -fPIC -shared -O2 -fvisibility=hidden \
    -ffile-prefix-map="$ROOT=." -fmacro-prefix-map="$ROOT=." -Wl,--build-id=none \
    -I"$ROOT/app/src/main/c" \
    -I"$JAVA_HOME/include" \
    -I"$SYSROOT/usr/include" \
    -I"$JAVA_HOME/include/linux" \
    -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,--gc-sections \
    -ffunction-sections -fdata-sections \
    -o "$ROOT/pureshell-sdk/src/main/prebuilt/$abi/libptyjni.so" \
    "$ROOT/app/src/main/c/ptyjni.c"
  echo "built $abi:"
  wc -c "$ROOT/pureshell-sdk/src/main/assets/bin/$abi/sh" "$ROOT/pureshell-sdk/src/main/prebuilt/$abi/libptyjni.so"
  readelf -h "$ROOT/pureshell-sdk/src/main/assets/bin/$abi/sh" | grep -E 'Class|Machine|Type|Entry'
}

build_variant x86_64-linux-android23 x86_64
build_variant i686-linux-android23 x86

build_variant armv7a-linux-androideabi23 armeabi-v7a
