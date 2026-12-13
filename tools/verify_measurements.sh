#!/bin/bash
# verify_measurements.sh — assert doc-stated measurements match live artifacts.
# signal 36 (BIONIC_SIGNAL_PROFILER) is ignored by the lab's shell wrappers
# because exposure is spawn COUNT on this device, not process length; this
# script is invoked under that convention by callers.
# Update EXPECTED_* in the same commit whenever shell.c intentionally changes.
set -eu
ROOT=/root/pureshell
EXPECTED_LINES=263
EXPECTED_SRC_BYTES=8034
EXPECTED_BIN_BYTES=11144
EXPECTED_ENTRY=0xda8

fail=0
check() { # name actual expected
  if [ "$2" = "$3" ]; then echo "OK   $1 = $2"; else echo "FAIL $1: got $2 expected $3"; fail=1; fi
}

read LC SB < <(wc -l -c "$ROOT/app/src/main/c/shell.c" | awk '{print $1, $2}')
check "shell.c lines" "$LC" "$EXPECTED_LINES"
check "shell.c bytes" "$SB" "$EXPECTED_SRC_BYTES"

BIN_BYTES=$(wc -c < "$ROOT/app/src/main/assets/bin/sh")
check "assets/bin/sh bytes" "$BIN_BYTES" "$EXPECTED_BIN_BYTES"

ENTRY=$(readelf -h "$ROOT/app/src/main/assets/bin/sh" | awk '/Entry point/{print $4}')
check "entry point" "$ENTRY" "$EXPECTED_ENTRY"

# Docs must state the same source byte count (comma or plain form).
for f in README.md provenance/PROVENANCE-SHELL.md docs/index.md docs/compliance.md docs/getting-started.md docs/architecture.md; do
  if grep -q '8,034\|8034' "$ROOT/$f"; then echo "OK   $f states 8034"; else echo "FAIL $f does not state 8034"; fail=1; fi
  # Historical "4,841 -> 4,897" change notes are exempt; a bare stale
  # measurement statement is not.
  if grep '4,841\|4841\|4,897\|4897' "$ROOT/$f" | grep -qv '4,841 → 4,897\|4841 -> 4897'; then echo "FAIL $f still states stale 4841/4897"; fail=1; fi
done

# Native inventory: every size+name in the APK must match the expected set,
# and no doc may still claim the stale pre-multi-ABI inventory.
EXPECTED_INVENTORY="11144 assets/bin/sh
11512 lib/x86_64/libptyjni.so
11832 lib/arm64-v8a/libptyjni.so
8248 assets/bin/x86/sh
9588 assets/bin/armeabi-v7a/sh
9500 lib/x86/libptyjni.so
10568 assets/bin/x86_64/sh
10456 lib/armeabi-v7a/libptyjni.so"
ACTUAL_INVENTORY=$(unzip -l "$ROOT/app/build/outputs/apk/debug/app-debug.apk" | awk '/libptyjni|\/sh$/ {print $1, $4}' | sort)
EXPECTED_SORTED=$(printf '%s\n' "$EXPECTED_INVENTORY" | sort)
if [ "$ACTUAL_INVENTORY" = "$EXPECTED_SORTED" ]; then
  echo "OK   APK native inventory (8 artifacts, sizes+names)"
else
  echo "FAIL APK native inventory mismatch:"; diff <(printf '%s\n' "$EXPECTED_SORTED") <(printf '%s\n' "$ACTUAL_INVENTORY") || true
  fail=1
fi
for f in README.md docs/architecture.md docs/compliance.md; do
  if grep -q '2 native libs' "$ROOT/$f"; then echo "FAIL $f still claims '2 native libs' (stale pre-multi-ABI)"; fail=1; fi
done
echo "OK   no stale '2 native libs' claim (checked above)"

# Status claims guard — prevent reintroduction of false patent status
# (manual sweep converted to permanent gate; this catches what grep caught this turn)
if grep -rn 'filed 2026\|Provisionals filed\|priority date set\|PATENT PENDING' \
     "$ROOT/README.md" "$ROOT/docs/" "$ROOT/provenance/" "$ROOT/app/src/main/c/" 2>/dev/null | grep -v 'not yet filed' | grep -v 'in preparation'; then
  echo "DRIFT: false patent status claim reintroduced"; fail=1
fi

# Config drift guard — docs must match build.gradle.kts
# minSdk: docs/getting-started.md says "API 26+", build must have minSdk = 26
DOC_MINSDK=$(grep -oP 'API \K[0-9]+' "$ROOT/docs/getting-started.md" | head -1)
APP_MINSDK=$(grep -oP 'minSdk\s*=\s*\K[0-9]+' "$ROOT/app/build.gradle.kts" | head -1)
SDK_MINSDK=$(grep -oP 'minSdk\s*=\s*\K[0-9]+' "$ROOT/pureshell-sdk/build.gradle.kts" | head -1)
check "docs minSdk" "$DOC_MINSDK" "26"
check "app minSdk" "$APP_MINSDK" "26"
check "sdk minSdk" "$SDK_MINSDK" "26"

# targetSdk must be 36 in both
APP_TARGETSDK=$(grep -oP 'targetSdk\s*=\s*\K[0-9]+' "$ROOT/app/build.gradle.kts" | head -1)
SDK_TARGETSDK=$(grep -oP 'targetSdk\s*=\s*\K[0-9]+' "$ROOT/pureshell-sdk/build.gradle.kts" | head -1)
check "app targetSdk" "$APP_TARGETSDK" "36"
check "sdk targetSdk" "$SDK_TARGETSDK" "36"

# compileSdk must be 36 in both
APP_COMPILESDK=$(grep -oP 'compileSdk\s*=\s*\K[0-9]+' "$ROOT/app/build.gradle.kts" | head -1)
SDK_COMPILESDK=$(grep -oP 'compileSdk\s*=\s*\K[0-9]+' "$ROOT/pureshell-sdk/build.gradle.kts" | head -1)
check "app compileSdk" "$APP_COMPILESDK" "36"
check "sdk compileSdk" "$SDK_COMPILESDK" "36"

# targetSdk must NOT be nested in testOptions (would be silently ignored)
if grep -q 'testOptions' "$ROOT/app/build.gradle.kts" && grep -A2 'testOptions' "$ROOT/app/build.gradle.kts" | grep -q 'targetSdk'; then
  echo "FAIL app/build.gradle.kts: targetSdk nested in testOptions (silently ignored)"; fail=1
fi
if grep -q 'testOptions' "$ROOT/pureshell-sdk/build.gradle.kts" && grep -A2 'testOptions' "$ROOT/pureshell-sdk/build.gradle.kts" | grep -q 'targetSdk'; then
  echo "FAIL pureshell-sdk/build.gradle.kts: targetSdk nested in testOptions (silently ignored)"; fail=1
fi

[ "$fail" -eq 0 ] && echo "MEASUREMENTS VERIFIED" || echo "MEASUREMENT DRIFT DETECTED"
exit "$fail"
