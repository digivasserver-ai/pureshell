#!/bin/bash
# Build the JNI PTY library WITHOUT the Android NDK.
#
# Why this exists: Gradle's externalNativeBuild requires the full NDK (~1GB+ download,
# hundreds of sequential processes - hostile in this environment). But Termux already
# ships clang targeting aarch64-linux-android, i.e. the SAME bionic ABI an APK targets.
# A .so built with it loads normally from an APK's jniLibs.
#
# Output: pureshell-sdk/src/main/prebuilt/arm64-v8a/libptyjni.so
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -d "$ROOT/app/src/main/c" ] || ROOT=/root/pureshell
OUT="$ROOT/pureshell-sdk/src/main/prebuilt/arm64-v8a"
mkdir -p "$OUT"
export ANDROID_HOME="${ANDROID_HOME:-/root/android-sdk}"
# NDK clang (portable lab + CI): same pattern as build_abi_variants.sh.
NDKDIR="$ANDROID_HOME/ndk/29.0.14206865"
CLANG="$NDKDIR/toolchains/llvm/prebuilt/linux-x86_64/bin/clang"
SYSROOT="$NDKDIR/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
if [ ! -x "$CLANG" ]; then
  echo "NDK clang not found at $CLANG (set ANDROID_HOME or CLANG override)" >&2
  exit 1
fi

# JNI headers: the JDK is Termux's, so its include/ has both jni.h and linux/ types.
JAVA_HOME="${JAVA_HOME:-/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk}"
if [ ! -d "$JAVA_HOME/include" ]; then
  JAVA_HOME=$(dirname "$(dirname "$(command -v javac)")")
fi
echo "JAVA_HOME=$JAVA_HOME"

# Strip these: the device provides them, and shipping them would fail to load.
#   __ANDROID_API__ is what clang targets; 26 matches minSdk in build.gradle.kts.
"$CLANG" \
  --target=aarch64-linux-android23 --sysroot="$SYSROOT" \
  -fPIC -shared -O2 \
  -fvisibility=hidden \
  -I"$ROOT/app/src/main/c" \
  -I"$JAVA_HOME/include" \
  -I"$SYSROOT/usr/include" \
  -I"$JAVA_HOME/include/linux" \
  -Wl,--no-undefined \
  -Wl,-z,max-page-size=16384 \
  -Wl,--gc-sections -Wl,--build-id=none \
  -ffile-prefix-map="$ROOT=." -fmacro-prefix-map="$ROOT=." \
  -ffunction-sections -fdata-sections \
  -o "$OUT/libptyjni.so" \
  "$ROOT/app/src/main/c/ptyjni.c"

echo "built: $(ls -la "$OUT/libptyjni.so")"

# Sanity: must be a 64-bit shared object with PT_GNU_STACK non-exec.
readelf -h "$OUT/libptyjni.so" | grep -E 'Class|Machine|Type'
echo "--- undefined syms (forkpty etc. must resolve at runtime on device) ---"
readelf -sW "$OUT/libptyjni.so" | grep -E 'UND.*(forkpty|execve|ioctl)' | head