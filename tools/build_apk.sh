#!/bin/bash
# Build the debug APK. Gradle is a JVM tool so it survives signal 36 far better than a
# shell pipeline of hundreds of small processes, but daemon startup and aapt2/d8
# subprocesses still get killed occasionally - hence the retry.
set -u
# Default to the lab paths, but respect CI-provided env (GitHub runner has no /root SDK).
export ANDROID_HOME="${ANDROID_HOME:-/root/android-sdk}"
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
cd "$(dirname "$0")/.." 2>/dev/null || cd /root/pureshell

LOG=/tmp/opencode/apk_build.log
mkdir -p "$(dirname "$LOG")"
: > "$LOG"

# Offline-friendly: keep Gradle's own network use minimal and cache in a fixed place.
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"

# Lab-only aapt2 override (Termux aarch64); absent on x86_64 CI runners, where
# AGP downloads aapt2 from Maven instead.
AAPT2OVERRIDE=""
if [ -x /data/data/com.termux/files/usr/bin/aapt2 ]; then
  AAPT2OVERRIDE="-Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2"
fi

for i in 1 2 3; do
  echo "=== gradle attempt $i ===" >> "$LOG"
  if gradle --no-daemon $AAPT2OVERRIDE :app:assembleDebug >> "$LOG" 2>&1; then
    echo "BUILD OK on attempt $i" >> "$LOG"
    ls -la app/build/outputs/apk/debug/ >> "$LOG" 2>&1
    # Measurement gate: doc-stated numbers (shell.c bytes, binary sizes,
    # ELF entry, APK inventory) must match live artifacts, or the build
    # that changed them fails here instead of drifting silently.
    if ! bash tools/verify_measurements.sh >> "$LOG" 2>&1; then
      echo "MEASUREMENT VERIFY FAILED (see $LOG)" >> "$LOG"
      exit 1
    fi
    echo "MEASUREMENTS VERIFIED" >> "$LOG"
    exit 0
  fi
  echo "attempt $i failed; see $LOG" >> "$LOG"
  tail -25 "$LOG" >> "$LOG"
  sleep 10
done
echo "BUILD FAILED after 3 attempts" >> "$LOG"
exit 1