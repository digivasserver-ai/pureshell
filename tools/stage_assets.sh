#!/bin/bash
# Stage the Android-native binaries into the APK's assets.
#
# Sources (already downloaded to /tmp/opencode):
#   bin/busybox                        - 4.3KB stub, RUNPATH=com.termux, NEEDED libbusybox.so.1.38.0
#   lib/libbusybox.so.1.38.0           - 876KB, the real code
#
# Both go in as assets (not jniLibs) because we exec them; assets give us control over
# permissions and let Bootstrap pass an explicit --library-path to linker64.
set -eu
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