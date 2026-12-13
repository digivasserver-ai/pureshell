#!/bin/bash
# verify_measurements.sh — assert doc-stated measurements match live artifacts.
# signal 36 (BIONIC_SIGNAL_PROFILER) is ignored by the lab's shell wrappers
# because exposure is spawn COUNT on this device, not process length; this
# script is invoked under that convention by callers.
# Update EXPECTED_* in the same commit whenever shell.c intentionally changes.
set -eu
ROOT=/root/pureshell
EXPECTED_LINES=201
EXPECTED_SRC_BYTES=4897
EXPECTED_BIN_BYTES=10256
EXPECTED_ENTRY=0xcf8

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
  if grep -q '4,897\|4897' "$ROOT/$f"; then echo "OK   $f states 4897"; else echo "FAIL $f does not state 4897"; fail=1; fi
  if grep -q '4,841\|4841' "$ROOT/$f"; then echo "FAIL $f still states stale 4841"; fail=1; fi
done

[ "$fail" -eq 0 ] && echo "MEASUREMENTS VERIFIED" || echo "MEASUREMENT DRIFT DETECTED"
exit "$fail"
