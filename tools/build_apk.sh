#!/bin/bash
# Build the debug APK. Gradle is a JVM tool so it survives signal 36 far better than a
# shell pipeline of hundreds of small processes, but daemon startup and aapt2/d8
# subprocesses still get killed occasionally - hence the retry.
set -u
export ANDROID_HOME=/root/android-sdk
export ANDROID_SDK_ROOT=/root/android-sdk
cd /root/pureshell

LOG=/tmp/opencode/apk_build.log
: > "$LOG"

# Offline-friendly: keep Gradle's own network use minimal and cache in a fixed place.
export GRADLE_USER_HOME=/root/.gradle

for i in 1 2 3; do
  echo "=== gradle attempt $i ===" >> "$LOG"
  if gradle --no-daemon :app:assembleDebug >> "$LOG" 2>&1; then
    echo "BUILD OK on attempt $i" >> "$LOG"
    ls -la app/build/outputs/apk/debug/ >> "$LOG" 2>&1
    exit 0
  fi
  echo "attempt $i failed; see $LOG" >> "$LOG"
  tail -25 "$LOG" >> "$LOG"
  sleep 10
done
echo "BUILD FAILED after 3 attempts" >> "$LOG"
exit 1