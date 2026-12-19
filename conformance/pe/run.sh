#!/bin/bash
# Native ARM64 PE loader test (host: aarch64 Linux). Needs clang+lld-link with
# aarch64-windows-msvc target. Skips (rc 2) when the toolchain is absent.
trap '' 36
set -eu
HERE="$(cd "$(dirname "$0")" && pwd)"; ROOT="$(cd "$HERE/../.." && pwd)"
NDK="${NDK:-/root/android-sdk/ndk/29.0.14206865/toolchains/llvm/prebuilt/linux-x86_64/bin}"
CLANG="${CLANG:-$(command -v clang || echo "$NDK/clang")}"
LLD="${LLD_LINK:-$(command -v lld-link || echo "$NDK/lld-link")}"
[ -x "$CLANG" ] && [ -x "$LLD" ] || { echo "SKIP: no clang/lld-link"; exit 2; }
T="$(mktemp -d)"
"$CLANG" --target=aarch64-windows-msvc -ffreestanding -c "$HERE/hello.c" -o "$T/hello.obj"
"$LLD" /entry:entry /subsystem:console /nodefaultlib /out:"$T/hello.exe" "$T/hello.obj"
cc -O1 -o "$T/host_test" "$HERE/host_test.c" "$ROOT/app/src/main/c/pe_loader.c"
"$T/host_test" "$T/hello.exe"
