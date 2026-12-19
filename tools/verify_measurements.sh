#!/bin/bash
# verify_measurements.sh — assert doc-stated measurements match live artifacts.
# signal 36 (BIONIC_SIGNAL_PROFILER) is ignored by the lab's shell wrappers
# because exposure is spawn COUNT on this device, not process length; this
# script is invoked under that convention by callers.
# Update EXPECTED_* in the same commit whenever shell.c intentionally changes.
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -d "$ROOT/app/src/main/c" ] || ROOT=/root/pureshell
EXPECTED_LINES=2541
EXPECTED_SRC_BYTES=91187
EXPECTED_BIN_BYTES=61920
EXPECTED_ENTRY=0x3198

fail=0
check() { # name actual expected
  if [ "$2" = "$3" ]; then echo "OK   $1 = $2"; else echo "FAIL $1: got $2 expected $3"; fail=1; fi
}

read LC SB < <(wc -l -c "$ROOT/app/src/main/c/shell.c" | awk '{print $1, $2}')
check "shell.c lines" "$LC" "$EXPECTED_LINES"
check "shell.c bytes" "$SB" "$EXPECTED_SRC_BYTES"

# Check committed SDK binaries (canonical, tracked in git)
SDK_BIN="${ROOT}/pureshell-sdk/src/main/assets/bin/sh"
BIN_BYTES=$(wc -c < "${SDK_BIN}")
check "SDK shell binary bytes" "${BIN_BYTES}" "${EXPECTED_BIN_BYTES}"

ENTRY=$(readelf -h "${SDK_BIN}" | awk '/Entry point/{print $4}')
check "SDK entry point" "${ENTRY}" "${EXPECTED_ENTRY}"

# Docs must state the same source byte count (comma or plain form).
for f in README.md provenance/PROVENANCE-SHELL.md docs/index.md docs/compliance.md docs/getting-started.md docs/architecture.md; do
  SRC_COMMA=$(printf '%s' "$EXPECTED_SRC_BYTES" | sed ':a;s/\B[0-9]\{3\}\b/,&/;ta')
  if grep -q "$SRC_COMMA\|$EXPECTED_SRC_BYTES" "$ROOT/$f"; then echo "OK   $f states $EXPECTED_SRC_BYTES"; else echo "FAIL $f does not state $EXPECTED_SRC_BYTES"; fail=1; fi
  # Historical "4,841 -> 4,897" change notes are exempt; a bare stale
  # measurement statement is not.
  if grep '4,841\|4841\|4,897\|4897' "$ROOT/$f" | grep -qv '4,841 → 4,897\|4841 -> 4897'; then echo "FAIL $f still states stale 4841/4897"; fail=1; fi
done

# Native inventory: every size+name in the APK must match the expected set.
# Note: Shell binaries come from pureshell-sdk module (committed, tracked in git).
# The app module copies these binaries, so APK contains SDK's binaries.
# 10 artifacts: 4x libptyjni.so + 1x libpejni.so (app jniLibs, batch-3 PE
# probe, arm64-only) + 5 sh (arm64-v8a/sh is a duplicate of sh, both in SDK)
EXPECTED_INVENTORY="10456 lib/armeabi-v7a/libptyjni.so
11512 lib/x86_64/libptyjni.so
12208 lib/arm64-v8a/libptyjni.so
8752 lib/arm64-v8a/libpejni.so
60508 assets/bin/x86/sh
61920 assets/bin/arm64-v8a/sh
61920 assets/bin/sh
65308 assets/bin/armeabi-v7a/sh
65344 assets/bin/x86_64/sh
9500 lib/x86/libptyjni.so"
ACTUAL_INVENTORY=$(unzip -l "$ROOT/app/build/outputs/apk/debug/app-debug.apk" | awk '/libptyjni|libpejni|\/sh$/ {print $1, $4}' | sort)
EXPECTED_SORTED=$(printf '%s\n' "$EXPECTED_INVENTORY" | sort)
if [ "$ACTUAL_INVENTORY" = "$EXPECTED_SORTED" ]; then
  echo "OK   APK native inventory (10 artifacts, sizes+names)"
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
if grep -rni 'filed 2026\|provisionals filed\|provisional filed\|priority date set\|patent pending\|patent protected\|patent application filed' \
     "$ROOT/README.md" "$ROOT/docs/" "$ROOT/provenance/" "$ROOT/app/src/main/c/" 2>/dev/null | grep -v 'not' | grep -v 'no application' | grep -v 'on file' | grep -v 'in preparation' | grep -v 'to be filed' | grep -v 'never'; then
  echo "DRIFT: false patent status claim reintroduced"; fail=1
fi

# Config drift guard — docs must match build.gradle.kts
# minSdk: docs/getting-started.md says "API 26+", build must have minSdk = 26
DOC_MINSDK=$(grep -oP 'API \K[0-9]+' "$ROOT/docs/getting-started.md" | head -1)
APP_MINSDK=$(grep -oP 'minSdk\s*=\s*\K[0-9]+' "$ROOT/app/build.gradle.kts" | head -1)
SDK_MINSDK=$(grep -oP 'minSdk\s*=\s*\K[0-9]+' "$ROOT/pureshell-sdk/build.gradle.kts" | head -1) # $ROOT-relative (was /root/pureshell/...)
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

# Public API surface — docs and facade must stay identical.
FACADE="$ROOT/pureshell-sdk/src/main/java/dev/lab/pureshell/PureShell.kt"
for method in init run runStreaming openSession runScript; do
  if grep -qE "^[[:space:]]*fun $method\(" "$FACADE"; then
    echo "OK   facade defines $method"
  else
    echo "FAIL facade lacks documented $method"; fail=1
  fi
done

for field in exitCode stdout stderr durationMs; do
  grep -q "val $field" "$FACADE" || { echo "FAIL ShellResult lacks $field"; fail=1; }
done
echo "OK   ShellResult frozen fields present"
for field in exitCode durationMs stderrTail stderrTruncated; do
  grep -q "val $field" "$FACADE" || { echo "FAIL StreamingResult lacks $field"; fail=1; }
done
echo "OK   StreamingResult frozen fields present"

grep -q 'const val EXIT_TIMEOUT = 124' "$FACADE" || { echo "FAIL EXIT_TIMEOUT constant missing"; fail=1; }
grep -q 'const val STDERR_CAP_BYTES = 64 \* 1024' "$FACADE" || { echo "FAIL STDERR_CAP_BYTES constant missing"; fail=1; }
grep -q 'const val MAX_MAIN_THREAD_WRITE_BYTES = 16 \* 1024' "$FACADE" || { echo "FAIL main-thread write bound missing"; fail=1; }
grep -q 'MAX_MAIN_THREAD_WRITE_BYTES' "$FACADE" || { echo "FAIL write bound not referenced"; fail=1; }

for method in run runStreaming runScript; do
  grep -q "requireBackgroundThread(\"$method\")" "$FACADE" || { echo "FAIL missing background-thread guard for $method"; fail=1; }
done
echo "OK   blocking method guards present"

if grep -qE '^[[:space:]]*fun [A-Za-z]+Sync\(' "$FACADE"; then
  echo "FAIL internal *Sync method leaked into public facade"; fail=1
fi
if grep -rq 'maxMemMb' "$ROOT/pureshell-sdk/src/main/java"; then
  echo "FAIL maxMemMb still present in SDK API"; fail=1
fi
if grep -rq 'charset("UTF-8")' "$ROOT/pureshell-sdk/src/main/java"; then
  echo "FAIL charset(\"UTF-8\") found; use Charsets.UTF_8"; fail=1
fi
if grep -rqE 'import android\.app\.Activity|import android\.widget' "$ROOT/pureshell-sdk/src/main/java"; then
  echo "FAIL Android UI import found in SDK module"; fail=1
fi

grep -q '\[pureshell: timed out after' "$FACADE" || { echo "FAIL timeout marker missing from code"; fail=1; }
grep -rq '\[pureshell: timed out after' "$ROOT/docs" || { echo "FAIL timeout marker missing from docs"; fail=1; }
grep -q '\[pureshell: stderr truncated; showing last 64 KiB\]' "$FACADE" || { echo "FAIL truncation marker missing from code"; fail=1; }

# Public surface freeze: exactly one top-level public type (the PureShell
# object); ShellResult/StreamingResult/InteractiveSession are nested inside it.
PUBLIC_TOP_COUNT=$(grep -cE '^(public )?(class|object|interface|data class) [A-Z][A-Za-z]+' "$FACADE")
if [ "$PUBLIC_TOP_COUNT" != "1" ]; then
  echo "FAIL expected exactly 1 top-level public type in PureShell.kt, got $PUBLIC_TOP_COUNT"; fail=1
fi
grep -qE '^object PureShell' "$FACADE" || { echo "FAIL top-level type is not object PureShell"; fail=1; }
for type in "data class ShellResult" "data class StreamingResult" "class InteractiveSession"; do
  grep -qE "^[[:space:]]+$type" "$FACADE" || { echo "FAIL public nested type missing: $type"; fail=1; }
done

# api.txt freezes types, constants, fields, and methods. A new public fun in
# the facade must be added here deliberately or the exact-name check below fails.
for line in \
  "public object PureShell" \
  "public const PureShell.EXIT_TIMEOUT" \
  "public const PureShell.STDERR_CAP_BYTES" \
  "public const PureShell.MAX_STREAM_LINE_CHARS" \
  "public const PureShell.MAX_MAIN_THREAD_WRITE_BYTES" \
  "public data class PureShell.ShellResult" \
  "public val PureShell.ShellResult.exitCode" \
  "public val PureShell.ShellResult.stdout" \
  "public val PureShell.ShellResult.stderr" \
  "public val PureShell.ShellResult.durationMs" \
  "public data class PureShell.StreamingResult" \
  "public val PureShell.StreamingResult.exitCode" \
  "public val PureShell.StreamingResult.durationMs" \
  "public val PureShell.StreamingResult.stderrTail" \
  "public val PureShell.StreamingResult.stderrTruncated" \
  "public fun PureShell.init(Context)" \
  "public fun PureShell.run(String): ShellResult" \
  "public fun PureShell.runStreaming(String, (String) -> Unit): StreamingResult" \
  "public fun PureShell.openSession((ByteArray) -> Unit): InteractiveSession" \
  "public fun PureShell.runScript(String, Long): ShellResult" \
  "public class PureShell.InteractiveSession" \
  "public fun PureShell.InteractiveSession.write(ByteArray)" \
  "public fun PureShell.InteractiveSession.write(String)" \
  "public fun PureShell.InteractiveSession.resize(Int, Int)" \
  "public fun PureShell.InteractiveSession.close()" \
  "public fun PureShell.InteractiveSession.isRunning(): Boolean"; do
  grep -qxF "$line" "$ROOT/pureshell-sdk/api.txt" || { echo "FAIL api.txt lacks: $line"; fail=1; }
done

EXPECTED_FUNCS=$(printf '%s\n' close init isRunning openSession resize run runScript runStreaming write | sort -u)
ACTUAL_FUNCS=$(grep -E '^ {4}fun |^ {8}fun ' "$FACADE" \
  | grep -vE '^ +(private|internal) fun' \
  | sed -E 's/^ +fun ([A-Za-z]+).*/\1/' \
  | sort -u)
if [ "$ACTUAL_FUNCS" != "$EXPECTED_FUNCS" ]; then
  echo "FAIL public fun surface drift; expected: $EXPECTED_FUNCS; actual: $ACTUAL_FUNCS"; fail=1
fi

OTHER_SDK_FILES=$(find "$ROOT/pureshell-sdk/src/main/java" -name '*.kt' ! -name 'PureShell.kt')
# Deliberate 1.3.0-rc1 widening: the emulator-backed terminal layer is public
# SDK API (embedders building a terminal UI need it; the demo app dogfoods it).
# Bootstrap/PtyNative stay internal. Any OTHER new public type fails here.
UNDOCUMENTED_PUBLIC=$(grep -hE '^(public )?(class|object|interface|data class) [A-Z][A-Za-z]+' $OTHER_SDK_FILES \
  | grep -vE '^(class TerminalEmulator|object KeyEncoder|class ShellSession)\b' || true)
if [ -n "$UNDOCUMENTED_PUBLIC" ]; then
  echo "FAIL undocumented top-level public type outside PureShell.kt:"; echo "$UNDOCUMENTED_PUBLIC"; fail=1
fi
for line in \
  "public class TerminalEmulator" \
  "public object KeyEncoder" \
  "public class ShellSession"; do
  grep -qxF "$line" "$ROOT/pureshell-sdk/api.txt" || { echo "FAIL api.txt lacks promoted type: $line"; fail=1; }
done
echo "OK   public surface freeze (see pureshell-sdk/api.txt)"

# Contract tests live with the SDK artifact they verify.
SDK_TEST_COUNT=$(grep -rh '@Test' "$ROOT/pureshell-sdk/src/androidTest" 2>/dev/null | wc -l)
if [ "$SDK_TEST_COUNT" -lt 5 ]; then
  echo "FAIL SDK instrumentation contract tests: found $SDK_TEST_COUNT @Test, expected >= 5"; fail=1
else
  echo "OK   SDK contract tests present ($SDK_TEST_COUNT @Test)"
fi

# Hot-path logging guard: terminal parsing/native bridge must not log raw output.
if grep -nE 'Log\.[dwi]' \
     "$ROOT/pureshell-sdk/src/main/java/dev/lab/pureshell/TerminalEmulator.kt" \
     "$ROOT/pureshell-sdk/src/main/java/dev/lab/pureshell/PtyNative.kt" \
     "$ROOT/pureshell-sdk/src/main/java/dev/lab/pureshell/PureShell.kt"; then
  echo "FAIL Log.d/w/i found on SDK hot path"; fail=1
fi

# ApiServer hardening — loopback/UDS transports, per-run secret, rate limit.
APISERVER="$ROOT/app/src/main/kotlin/dev/lab/pureshell/deepsync/ApiServer.kt"
grep -q 'const val NONCE_BYTES = 32' "$APISERVER" || { echo "FAIL NONCE_BYTES=32 missing"; fail=1; }
grep -q 'const val AUTH_MAX_FAILURES = 5' "$APISERVER" || { echo "FAIL AUTH_MAX_FAILURES=5 missing"; fail=1; }
grep -q 'const val AUTH_WINDOW_MS = 10_000' "$APISERVER" || { echo "FAIL AUTH_WINDOW_MS=10_000 missing"; fail=1; }
grep -q 'getByName("127.0.0.1")' "$APISERVER" || { echo "FAIL TCP loopback bind missing"; fail=1; }
grep -q 'MessageDigest.isEqual' "$APISERVER" || { echo "FAIL constant-time auth compare missing"; fail=1; }
grep -q 'LocalServerSocket(udsName)' "$APISERVER" || { echo "FAIL abstract UDS server bind missing"; fail=1; }
grep -qE 'Namespace\.(ABSTRACT|FILESYSTEM)' "$APISERVER" "$ROOT/app/src/androidTest/java/dev/lab/pureshell/deepsync/ApiServerHardeningTest.kt" || { echo "FAIL UDS must use an explicit unix namespace"; fail=1; }
grep -q 'pureshell.sock' "$APISERVER" || { echo "FAIL UDS socket name missing"; fail=1; }
grep -q 'Namespace.ABSTRACT' "$ROOT/app/src/androidTest/java/dev/lab/pureshell/deepsync/ApiServerHardeningTest.kt" || { echo "FAIL UDS client must use ABSTRACT namespace"; fail=1; }
# Threat-model honesty: the weaker abstract-namespace posture must stay documented.
grep -qi 'abstract namespace' "$ROOT/docs/security.md" || { echo "FAIL threat model must document abstract-namespace transport"; fail=1; }
grep -qE 'sole authentication barrier|not UID-isolated' "$ROOT/docs/security.md" || { echo "FAIL threat model must state abstract-namespace reachability/residual risk"; fail=1; }
if grep -qE 'getExternalFilesDir|getExternalFilesDirs|externalFilesDir' "$APISERVER"; then
  echo "FAIL UDS socket must not live in external storage"; fail=1
fi
grep -q 'fun secretRotatesOnRestart_oldSecretRejected' "$ROOT/app/src/androidTest/java/dev/lab/pureshell/deepsync/ApiServerHardeningTest.kt" || { echo "FAIL per-run secret rotation test missing"; fail=1; }
if grep -qE 'getByName\("0\.0\.0\.0"\)|bindAddr = null|bindLan|api_bind_lan' "$APISERVER"; then
  echo "FAIL wildcard/LAN bind path still present in ApiServer"; fail=1
fi
if grep -q 'query\["token"\]' "$APISERVER"; then
  echo "FAIL query-string auth still present"; fail=1
fi
if grep -nE 'Log\.[diwe].*(\$token|\$secret|\$nonce|activeSecret)' "$APISERVER"; then
  echo "FAIL secret interpolated into a log call"; fail=1
fi
APP_TEST_COUNT=$(grep -rh '@Test' "$ROOT/app/src/androidTest" 2>/dev/null | wc -l)
if [ "$APP_TEST_COUNT" -lt 9 ]; then
  echo "FAIL ApiServer hardening tests: found $APP_TEST_COUNT @Test, expected >= 9"; fail=1
else
  echo "OK   ApiServer hardening tests present ($APP_TEST_COUNT @Test)"
fi

# Kernel tooling builtins — presence locked, and no fabricated sysctl values:
# a denied /proc/sys/kernel/* read must stay an error, never a fallback constant.
SHELL_C="$ROOT/app/src/main/c/shell.c"
for fn in sh_uname sh_ps sh_kill sh_sysctl; do
  grep -q "static int $fn" "$SHELL_C" || { echo "FAIL kernel builtin missing: $fn"; fail=1; }
done
for name in uname ps kill sysctl; do
  grep -q "\"$name\"" "$SHELL_C" || { echo "FAIL builtin not registered: $name"; fail=1; }
done
echo "OK   kernel tooling builtins present (uname/ps/kill/sysctl)"
if grep -qE 'kernel\.(ostype|osrelease|hostname)' "$SHELL_C"; then
  echo "FAIL hardcoded kernel.* sysctl key/fallback in shell.c (denial must surface as error)"; fail=1
fi
HARNESS_COUNT=$(grep -cE '^    \("' "$ROOT/conformance/run.py")
if [ "$HARNESS_COUNT" -lt 18 ]; then
  echo "FAIL conformance harness shrank: $HARNESS_COUNT cases < 18"; fail=1
else
  echo "OK   conformance harness cases ($HARNESS_COUNT >= 18)"
fi

# Bootstrap must fingerprint the packaged asset. A bare "already extracted" stamp
# (or no stamp at all) means an updated APK can keep executing the previous build's
# shell binary - observed on device 2026-12-13 (APK asset 32,136 B, disk 11,144 B).
BOOTSTRAP="$ROOT/pureshell-sdk/src/main/java/dev/lab/pureshell/Bootstrap.kt"
if grep -q 'assetFingerprint' "$BOOTSTRAP" && grep -q 'stamp.writeText' "$BOOTSTRAP"; then
  echo "OK   bootstrap fingerprints the packaged shell asset"
else
  echo "FAIL bootstrap no longer fingerprints the asset (stale shell after APK update)"; fail=1
fi

# Docs must use the static PureShell facade, not the removed instance/Session forms.
if grep -rqE 'PureShell\.instance|shell\.(run|runStreaming|openSession|runScript)\(|session\.onOutput' "$ROOT/docs"; then
  echo "FAIL stale documented API call found (instance/shell/session.onOutput)"; fail=1
fi

# Cross-document consistency: current-tense docs must not carry superseded
# measurements or claims the code no longer makes. Historical records
# (provenance milestones, compliance growth note, session logs) are exempt.
CURRENT_DOCS="$ROOT/README.md $ROOT/docs/brand.md $ROOT/docs/competitive.md $ROOT/docs/why-pureshell.md $ROOT/docs/architecture.md $ROOT/docs/getting-started.md $ROOT/docs/index.md"
for stale in '1173' '38,178' 'API 23' '13 failing' '/tool/shell' 'pureshell:1.2.0"' '46,776' '0x1fd8'; do
  if grep -q "$stale" $CURRENT_DOCS; then
    echo "FAIL stale claim '$stale' present in current docs (see cross-doc audit 2026-12-14)"; fail=1
  fi
done
echo "OK   no superseded measurements/claims in current docs"
for f in README.md docs/index.md docs/compliance.md docs/getting-started.md docs/why-pureshell.md; do
  BIN_COMMA=$(printf '%s' "$EXPECTED_BIN_BYTES" | sed ':a;s/\B[0-9]\{3\}\b/,&/;ta')
  if grep -q "$BIN_COMMA\|$EXPECTED_BIN_BYTES" "$ROOT/$f"; then echo "OK   $f states binary size $EXPECTED_BIN_BYTES"; else echo "FAIL $f does not state current binary size $EXPECTED_BIN_BYTES"; fail=1; fi
done
# Hash pinning for committed prebuilts: size checks alone let a same-size
# drift through (the arm64 .so differed between app/ and sdk/ at 11,832 vs
# 12,208 B — size caught that one, a same-size swap would not). Rebuilding a
# prebuilt intentionally means updating these hashes in the same commit.
declare -A EXPECTED_SO_SHA256=(
  [arm64-v8a]=8dbf3a44196f27e63518db65644f46ab3b60a06f6e16d591a2d1e425f500a734
  [armeabi-v7a]=16bf68c89ad6d753a186c08f01d8be3adcb1e120102d7590c02ffc1e7c47d66a
  [x86]=cd3b087a7499694a0cba0c671081febca2bee0cf273c0c93dd28223048bcfbcd
  [x86_64]=47532c7bff193fee652a11ab750bbe0266edfb4895461af537556c47ff3fd478
)
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  ACTUAL_SHA=$(sha256sum "$ROOT/pureshell-sdk/src/main/prebuilt/$abi/libptyjni.so" | awk '{print $1}')
  check "libptyjni.so sha256 ($abi)" "$ACTUAL_SHA" "${EXPECTED_SO_SHA256[$abi]}"
done
ACTUAL_SH_SHA=$(sha256sum "$ROOT/pureshell-sdk/src/main/assets/bin/arm64-v8a/sh" | awk '{print $1}')
check "arm64 sh sha256" "$ACTUAL_SH_SHA" "441cf907141170ab3707ea5bb46f3b8d677f9c16d3b3caff9aff884e8f8aeb22"
# Committed SDK shell binaries present for every ABI (canonical artifacts).
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  SSDK_BIN="$ROOT/pureshell-sdk/src/main/assets/bin/$abi/sh"
  if [ -s "$SSDK_BIN" ]; then echo "OK   SDK shell binary present ($abi)"; else echo "FAIL SDK shell binary missing ($abi)"; fail=1; fi
done
# Token/auth facts must match code (NONCE_BYTES=32, per-run, header-only).
grep -q '32 bytes' "$ROOT/docs/api.md" || { echo "FAIL docs/api.md must state 32-byte token"; fail=1; }
if grep -q '16 bytes\|auto-generated on first run\|generated on first run' "$ROOT/docs/api.md" "$ROOT/docs/security.md"; then
  echo "FAIL stale token-size/lifetime claim (16 bytes / first-run) in api/security docs"; fail=1
fi
grep -qi 'per-run' "$ROOT/docs/api.md" || { echo "FAIL docs/api.md must state per-run secret"; fail=1; }
# No literal sample token may be published in the API reference.
if grep -qE '\b[0-9a-f]{32,}\b' "$ROOT/docs/api.md"; then
  echo "FAIL literal hex token published in docs/api.md"; fail=1
else
  echo "OK   no literal token in docs/api.md"
fi
# The specific leaked sample token (prefix only — not itself a credential) must
# not reappear in any current doc; it survives only in git history (see
# docs/security.md residual 5).
LEAKED_PREFIX='5d241205'
if grep -rq "$LEAKED_PREFIX" "$ROOT/README.md" "$ROOT/docs"/*.md 2>/dev/null; then
  echo "FAIL leaked sample token prefix reappeared in current docs"; fail=1
else
  echo "OK   leaked sample token absent from current docs"
fi
# NOTICE must exist and carry the not-yet-filed patent wording.
if [ -f "$ROOT/NOTICE" ] && grep -qi 'in preparation' "$ROOT/NOTICE" && grep -qi 'not been' "$ROOT/NOTICE"; then
  echo "OK   NOTICE present with in-preparation (not filed) patent wording"
else
  echo "FAIL NOTICE missing or patent wording drifted"; fail=1
fi
# Differential suite must exist (conformance/differential.py referenced by competitive.md).
[ -f "$ROOT/conformance/differential.py" ] || { echo "FAIL conformance/differential.py missing"; fail=1; }
# Gradle wrapper must exist and pin the version (fresh clones have no system gradle).
if [ -x "$ROOT/gradlew" ] && grep -q 'gradle-9.8.0' "$ROOT/gradle/wrapper/gradle-wrapper.properties"; then
  echo "OK   Gradle wrapper present (9.8.0)"
else
  echo "FAIL gradlew missing or wrapper not pinned to 9.8.0"; fail=1
fi

# Version currency — single source of truth is the SDK publication version.
# SECURITY.md must call that major.minor current, and every hosted-APK
# filename in README must name exactly that version (no rc4 leftovers).
EXPECTED_VERSION=$(grep -oP 'version = "\K[^"]+' "$ROOT/pureshell-sdk/build.gradle.kts" | head -1)
VERSION_MM=$(printf '%s' "$EXPECTED_VERSION" | grep -oP '^[0-9]+\.[0-9]+')
if grep -q "${VERSION_MM}.x (current)" "$ROOT/SECURITY.md"; then
  echo "OK   SECURITY.md supported version = $VERSION_MM.x (current)"
else
  echo "FAIL SECURITY.md does not state $VERSION_MM.x (current)"; fail=1
fi
for apkver in $(grep -oP 'pureshell-v\K[A-Za-z0-9.\-]+\.apk' "$ROOT/README.md" | sort -u); do
  check "README hosted APK version" "$apkver" "${EXPECTED_VERSION}.apk"
done

[ "$fail" -eq 0 ] && echo "MEASUREMENTS VERIFIED" || echo "MEASUREMENT DRIFT DETECTED"
exit "$fail"
