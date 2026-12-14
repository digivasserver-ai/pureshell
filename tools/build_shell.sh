#!/bin/bash
# Build the PureShell bundled shell with pinned toolchain for reproducibility.
#
# This script compiles shell.c with a pinned toolchain (clang 22.0.1 + PGO/LTO)
# to produce a reproducible binary. The output is placed at
# app/src/main/assets/bin/<abi>/sh for all supported ABIs.
#
# Usage: ./tools/build_shell.sh
#
# The resulting binaries are committed to the repo. The Gradle build does NOT
# regenerate them — it packages the committed prebuilt binaries.
#
# To update the committed binaries:
#   1. Ensure the pinned toolchain is available (clang 22.0.1 with PGO/LTO)
#   2. Run this script
#   3. Verify the output matches committed binaries (wc -c, readelf -h)
#   4. Commit the updated binaries

set -eu

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -d "$ROOT/app/src/main/c" ] || ROOT=/root/pureshell

# Pinned toolchain configuration
# clang 22.0.1 with +pgo +bolt +lto +mlgo optimizations
# Android NDK r29c (clang 22.0.1)
NDK_VERSION="29.0.14206865"
NDK_DIR="${ANDROID_HOME:-/root/android-sdk}/ndk/${NDK_VERSION}"
CLANG="${NDK_DIR}/toolchains/llvm/prebuilt/linux-x86_64/bin/clang"
SYSROOT="${NDK_DIR}/toolchains/llvm/prebuilt/linux-x86_64/sysroot"

# Verify pinned toolchain exists
if [ ! -x "${CLANG}" ]; then
    echo "ERROR: Pinned clang not found at ${CLANG}" >&2
    echo "Expected: Android NDK ${NDK_VERSION} with clang 22.0.1" >&2
    exit 1
fi

# Verify compiler version matches pinned version
VERSION_OUTPUT=$("${CLANG}" --version 2>&1 | head -1)
if ! echo "${VERSION_OUTPUT}" | grep -q "clang version 22.0.1"; then
    echo "ERROR: Compiler version mismatch!" >&2
    echo "Expected: clang 22.0.1 (with PGO/LTO)" >&2
    echo "Found: ${VERSION_OUTPUT}" >&2
    exit 1
fi

echo "Using pinned toolchain: ${VERSION_OUTPUT}"

# JNI headers from Termux JDK 17
JAVA_HOME="${JAVA_HOME:-/data/data/com.termux/files/usr/lib/jvm/java-17-openjdk}"
[ -d "${JAVA_HOME}/include" ] || JAVA_HOME=$(dirname "$(dirname "$(command -v javac)")")

# Common compilation flags for shell
# -O2 for optimization
# -fPIE -pie for position-independent executable (required for Android)
# -fvisibility=hidden to hide internal symbols
# -fPIE -pie for PIE executable
SHELL_CFLAGS="-O2 -fPIE -pie -fvisibility=hidden -fPIE -fPIC"
SHELL_LDFLAGS="-Wl,-z,max-page-size=16384 -Wl,--gc-sections -fPIE -pie"

# ABI configurations: target -> abi folder name
declare -A ABI_MAP=(
    ["aarch64-linux-android23"]="arm64-v8a"
    ["armv7a-linux-androideabi23"]="armeabi-v7a"
    ["i686-linux-android23"]="x86"
    ["x86_64-linux-android23"]="x86_64"
)

build_shell() {
    local target="$1"
    local abi="$2"
    local out_dir="${ROOT}/app/src/main/assets/bin/${abi}"
    local bin_path="${out_dir}/sh"
    
    mkdir -p "${out_dir}"
    
    echo "Building shell for ${abi} (target: ${target})..."
    
    "${CLANG}" \
        --target="${target}" \
        --sysroot="${SYSROOT}" \
        ${SHELL_CFLAGS} \
        -o "${bin_path}" \
        "${ROOT}/app/src/main/c/shell.c"
    
    chmod 755 "${bin_path}"
    
    # Verify output
    local size=$(wc -c < "${bin_path}")
    local entry=$(readelf -h "${bin_path}" | grep 'Entry point' | awk '{print $4}')
    
    echo "  Built ${bin_path}: ${size} bytes, entry ${entry}"
    echo "  ${size}" > "${bin_path}.size"
    echo "${entry}" > "${bin_path}.entry"
}

echo "Building PureShell bundled shell with pinned toolchain..."
echo "Toolchain: $(${CLANG} --version | head -1)"
echo "SYSROOT: ${SYSROOT}"
echo ""

for target in "${!ABI_MAP[@]}"; do
    abi="${ABI_MAP[$target]}"
    build_shell "${target}" "${abi}"
done

echo ""
echo "All shell binaries built successfully."
echo ""
echo "Verification:"
for abi in "${ABI_MAP[@]}"; do
    bin="${ROOT}/app/src/main/assets/bin/${abi}/sh"
    if [ -f "${bin}" ]; then
        size=$(wc -c < "${bin}")
        entry=$(readelf -h "${bin}" | grep 'Entry point' | awk '{print $4}')
        echo "  ${abi}: ${size} bytes, entry ${entry}"
    else
        echo "  ${abi}: MISSING"
    fi
done

echo ""
echo "To commit these binaries:"
echo "  git add app/src/main/assets/bin/*/sh"
echo "  git commit -m 'Update prebuilt shell binaries (pinned toolchain)'"