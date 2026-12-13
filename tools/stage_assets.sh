#!/bin/bash
# DEPRECATED — do not run. Stages Termux's GPLv3 BusyBox into app/src/main/assets.
#
# PureShell's current build is GPL-free: the bundled userland is app/src/main/c/shell.c
# (Apache-2.0) compiled to assets/bin/sh, and the APK inventory check in
# tools/verify_measurements.sh fails if a BusyBox binary or library reappears.
#
# This script is kept only as provenance for the pre-rewrite DeepSync build. Running it
# would violate the project's licensing invariant and break the measurement gate.
set -eu
echo "REFUSED: stage_assets.sh stages GPLv3 BusyBox and contradicts the no-GPL build." >&2
echo "The bundled shell is built from app/src/main/c/shell.c (Apache-2.0) instead." >&2
echo "If you truly need the historic GPL build, check out tag v1.2.0-rc3 or earlier." >&2
exit 1

# --- historic body below, never executed ---
# Sources (already downloaded to /tmp/opencode):
#   bin/busybox                        - 4.3KB stub, RUNPATH=com.termux, NEEDED libbusybox.so.1.38.0
#   lib/libbusybox.so.1.38.0           - 876KB, the real code
#
# Both go in as assets (not jniLibs) because we exec them; assets give us control over
# permissions and let Bootstrap pass an explicit --library-path to linker64.
A=/root/pureshell/app/src/main/assets
SRC=/tmp/opencode/bbx/data/data/com.termux/files/usr
mkdir -p "$A/bin" "$A/lib"
cp "$SRC/bin/busybox" "$A/bin/busybox"
cp "$SRC/lib/libbusybox.so.1.38.0" "$A/lib/libbusybox.so.1.38.0"
# busybox delegates a few applets to libexec binaries; ship the useful ones so
# vi/less work instead of erroring out.
mkdir -p "$A/libexec"
for a in less nc vi; do
  [ -f "$SRC/libexec/busybox/$a" ] && cp "$SRC/libexec/busybox/$a" "$A/libexec/$a"
done
chmod 755 "$A/bin/busybox" "$A"/libexec/* 2>/dev/null || true
chmod 644 "$A/lib/libbusybox.so.1.38.0"
ls -la "$A/bin" "$A/lib"
echo "--- interpreter check (must be /system/bin/linker64) ---"
readelf -lW "$A/bin/busybox" | grep -A1 INTERP | tail -1
