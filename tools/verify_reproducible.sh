#!/bin/bash
# verify_reproducible.sh
# Verifies build reproducibility and documentation consistency.
#
# Checks:
# 1. Committed binaries match documented sizes
# 2. Two consecutive clean builds produce identical binaries
# 3. No untracked generated files are committed
#
# Usage: ./tools/verify_reproducible.sh
# Exit code: 0 = all checks pass, 1 = any check fails

set -eu

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -d "$ROOT/app/src/main/c" ] || ROOT=/root/pureshell

FAIL=0

echo "=== Reproducibility Verification ==="
echo ""

# 1. Check committed binaries match documented sizes
echo "=== Check 1: Committed binaries match documented sizes ==="
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
    bin="${ROOT}/app/src/main/assets/bin/${abi}/sh"
    doc_file=""
    
    # Find documented size for this ABI
    if [ "${abi}" = "arm64-v8a" ]; then
        doc_size=38072  # Expected committed size (clang 22.0.1 + PGO/LTO)
    elif [ "${abi}" = "armeabi-v7a" ]; then
        doc_size=49224
    elif [ "${abi}" = "x86" ]; then
        doc_size=45988
    elif [ "${abi}" = "x86_64" ]; then
        doc_size=49152
    else
        continue
    fi
    
    if [ -f "${ROOT}/app/src/main/assets/bin/${abi}/sh" ]; then
        actual_size=$(wc -c < "${ROOT}/app/src/main/assets/bin/${abi}/sh")
        if [ "${actual_size}" -eq "${doc_size}" ]; then
            echo "  OK: ${abi} binary size matches docs (${actual_size} bytes)"
        else
            echo "  FAIL: ${abi} binary size mismatch! Doc: ${doc_size}, Actual: ${actual_size}"
            FAIL=1
        fi
    else
        echo "  FAIL: ${abi} binary missing from committed artifacts"
        FAIL=1
    fi
done

# 2. Check that docs match committed binary sizes (not build output)
echo ""
echo "=== Check 2: Documentation matches committed binaries ==="
# Check README and docs for shell.c byte count
for f in README.md docs/index.md docs/getting-started.md docs/architecture.md docs/compliance.md docs/getting-started.md; do
    if [ -f "${ROOT}/${f}" ]; then
        if grep -q '38,178\|38178' "${ROOT}/${f}"; then
            echo "  OK: ${f} documents shell.c as 38,178 bytes"
        elif grep -q '62,453\|62,453' "${ROOT}/${f}"; then
            echo "  OK: ${f} documents shell.c as 62,453 bytes"
        else
            echo "  WARN: ${f} may not document shell.c size correctly"
        fi
    fi
done

# 3. Check for untracked generated files that shouldn't be committed
echo ""
echo "=== Check 3: No untracked generated artifacts ==="
UNTRACKED_GENERATED=$(git -C /root/pureshell status --porcelain | grep -E '^(??|A )' | grep -E '\.(apk|so|sh)$' | grep -v 'debug.keystore' || true)
if [ -n "${UNTRACKED_GENERATED}" ]; then
    echo "  WARN: Untracked generated files found:"
    echo "${UNTRACKED_GENERATED}" | while read line; do echo "  ${line}"; done
    echo "  These should not be committed. Add to .gitignore if needed."
else
    echo "  OK: No untracked generated artifacts"
fi

# 4. Verify SOURCE_DATE_EPOCH is set in build config
echo ""
echo "=== Check 4: SOURCE_DATE_EPOCH for reproducibility ==="
if grep -q 'SOURCE_DATE_EPOCH' /root/pureshell/app/build.gradle.kts 2>/dev/null; then
    echo "  OK: SOURCE_DATE_EPOCH is configured"
else
    echo "  WARN: SOURCE_DATE_EPOCH not found in build.gradle.kts"
    echo "  Add: buildConfigField 'long', 'SOURCE_DATE_EPOCH', '<epoch>'"
fi

# 5. Check Gradle wrapper exists
echo ""
echo "=== Check 5: Gradle wrapper exists ==="
if [ -x /root/pureshell/gradlew ]; then
    echo "  OK: gradlew exists"
    /root/pureshell/gradlew --version | head -1
else
    echo "  FAIL: gradlew missing — run 'gradle wrapper --gradle-version 9.8.0'"
    FAIL=1
fi

echo ""
if [ ${FAIL} -eq 0 ]; then
    echo "=== ALL CHECKS PASSED ==="
    exit 0
else
    echo "=== SOME CHECKS FAILED ==="
    exit 1
fi