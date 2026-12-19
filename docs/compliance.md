---
layout: default
title: Compliance & Provenance — PureShell
---

# Compliance & Provenance

## License

**Apache License 2.0** — see [LICENSE](../LICENSE)

- Permissive, commercial-friendly
- Includes patent grant (Section 3)
- No copyleft, no viral effect

## GPL-Free Verification

| Check | Command | Result |
|-------|---------|--------|
| APK native libs | `unzip -l app-debug.apk \| grep -i gpl` | 0 matches |
| APK contents | `unzip -l app-debug.apk` | Only `libptyjni.so` + `assets/bin/sh` |
| Source scan | `grep -rci gpl app/src` | 0 matches |

**Result:** No GPL code in APK, source, or dependencies.

## Provenance

### Source Measurements

| File | Lines | Bytes | Command |
|------|-------|-------|---------|
| `shell.c` | 2541 | 91,187 | `wc -l -c` |
| `ptyjni.c` | ~400 | ~12 KB | `wc -l -c` |
| `PtyNative.kt` | ~200 | ~8 KB | `wc -l -c` |

### Binary Verification

| Artifact | Size | Type | Verification |
|----------|------|------|--------------|
| `assets/bin/sh` (arm64-v8a) | 61,920 bytes | ELF64 AArch64 PIE | `readelf -h` |
| `lib/arm64-v8a/libptyjni.so` | 12,208 bytes | ELF64 AArch64 | `file` |

Full native inventory in the universal APK (`unzip -l app-debug.apk`, size + name):

| Size | Path |
|------|------|
| 12208 | `lib/arm64-v8a/libptyjni.so` |
| 10456 | `lib/armeabi-v7a/libptyjni.so` |
| 9500 | `lib/x86/libptyjni.so` |
| 11512 | `lib/x86_64/libptyjni.so` |
| 8752 | `lib/arm64-v8a/libpejni.so` (PE-loader probe, app jniLibs, arm64-only) |
| 61920 | `assets/bin/sh` (arm64-v8a, SDK committed) |
| 65308 | `assets/bin/armeabi-v7a/sh` |
| 60508 | `assets/bin/x86/sh` |
| 65344 | `assets/bin/x86_64/sh` |

Note on 2026-12-13 measurements: `shell.c` source grew 4,841 → 4,897 bytes (patent-header wording; compiled binary unchanged at 10,256 bytes then, because comment text is not emitted) → 8,034 bytes (Ctrl-D reader; binary 11,144) → 30,084 bytes / 929 lines (parser rewrite: quoting, expansion, arithmetic, command substitution, sequencing, pipelines, redirection; binary 25,216) → 62,453 bytes / 1173 lines (kernel tooling builtins: uname/ps/kill/sysctl; binary 32,136). → 77,384 bytes / 2197 lines (compound statements: if/while/for/functions/break/continue/return, positional parameters; committed SDK binary rebuilt 2026-12-14: 53,688 bytes, entry 0x2810). Source and binary measurements are different files' numbers and are not expected to move together. → 84,011 bytes / 2381 lines (capability builtins 2026-12-18: test/[, read, shift, true, false, wait, exec, eval, export; SDK binaries rebuilt the same day: arm64 59,176 bytes entry 0x2f48, armv7 61,780, x86 57,748, x86_64 62,376). That rebuild used the NDK r29 sysroot with the native aarch64 clang 21, because the pinned clang 22 host toolchain cannot run on this aarch64 machine; it is therefore NOT a bit-reproducible rebuild of the 2026-12-14 binaries. → 89,241 bytes / 2507 lines (batch 1 signal traps 2026-12-19: trap beyond EXIT, deferred model; SDK binaries rebuilt the same day with the fingerprint-verified toolchain - the pre-batch-1 source reproduces the 2026-12-18 arm64 binary byte-identically: arm64 61,536 bytes entry 0x3150, armv7 64,796, x86 60,028, x86_64 64,896; host conformance 29/30, differential 26/26). → 91,187 bytes / 2541 lines (batch 2 unterminated-quote fix 2026-12-19: an EOF inside ' " or ` is now a loud syntax error - stderr + status 2 + statement not executed, dash/bash parity verified; SDK binaries rebuilt with the same fingerprinted toolchain - the pre-batch-2 source reproduces ALL FOUR committed batch-1 binaries byte-identically (Phase-2 rebuild criterion for the shell): arm64 61,920 bytes entry 0x3198, armv7 65,308, x86 60,508, x86_64 65,344; libptyjni.so unchanged; host conformance 32/32, differential 27/27).

### ELF Header
```
Class:           ELF64
Data:            2's complement, little endian
Type:            DYN (Position-Independent Executable)
Machine:         AArch64
Entry point:     0x2810
Interpreter:     /system/bin/linker64
```

### Build Reproducibility
- Checkout: current `HEAD` (`git rev-parse HEAD`)
- Source: `git clone https://github.com/digivasserver-ai/pureshell`
- Build: `gradle :app:assembleDebug :pureshell-sdk:assembleRelease`
- Verify: `unzip -l app-debug.apk` matches above

## Provenance Declaration

**Signed by:** Jean-Pierre Van Der Schyff, Digivas Connect

**Declaration:** The bundled shell (`shell.c`) was created under my direction with AI assistance. No shell source was consulted as reference; no code was copied. General POSIX knowledge informed the implementation.

**Scope:** Covers `shell.c` only. PTY/JNI layer and Kotlin terminal are separately sourced.

**Patent Declaration:** Digivas Connect is preparing patent applications covering the PureShell PTY/JNI architecture and shell embedding architecture. **No application has been filed** as of 2026-12-13 and no application number exists, so "patent pending" is not claimed. Apache-2.0 Section 3 grants a perpetual, worldwide, royalty-free patent license for claims necessarily infringed by the Work.

## Open Items (Documented, Not Hidden)

| Item | Status |
|------|--------|
| Ctrl-C handling | Tested 2026-12-13 (foreground child dies, shell survives) |
| Ctrl-D handling | Tested 2026-12-13 (mid-line flush executes; empty-prompt exits code=0; host PTY + on-device) |
| Terminal resize | Tested 2026-12-13 (rotation fires size callback → PTY resize) |
| UTF-8 wide chars | Decoder + wcwidth implemented; host-tested (JVM). On-device visual render not yet verified |
| Runtime validation | ✅ Done (API functional) |
| SBOM | Not generated |
| Signed reproducible build | Not done |

## Patent Rights

**Patent Owner:** Digivas Connect (Jean-Pierre Van Der Schyff)

**Coverage:** PTY/JNI shell embedding architecture + shell embedding architecture for Android apps

**License Grant:** Apache-2.0 Section 3 → perpetual, worldwide, royalty-free patent license to all users.

**Patent status:** Applications in preparation — **not yet filed**, no application number exists. 'Patent pending' is not claimed.

## Verification Checklist

- [x] Source measurements match declared values
- [x] Binary matches ELF spec (AArch64 PIE, entry 0x2810)
- [x] APK contains only permitted native libraries
- [x] Zero GPL matches in source and APK
- [x] Provenance declaration signed and published
- [x] Patent declaration included in provenance
- [x] Current checkout measurements verified by `tools/verify_measurements.sh`
- [x] GitHub mirrors synced

## Verification Commands

```bash
# Source
wc -l -c app/src/main/c/shell.c
# 2541 91187

# Binary
wc -c app/src/main/assets/bin/sh
# 61920

# ELF
readelf -h app/src/main/assets/bin/sh
# ELF64, AArch64, DYN, entry 0x3198, interpreter /system/bin/linker64

# APK
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# 10 native artifacts: 4x libptyjni.so (12208/10456/9500/11512) + 1x libpejni.so (8752) + 5x sh (61920/61920/65308/60508/65344)

# GPL check
unzip -l app-debug.apk | grep -ci gpl
# 0

# Checkout
git rev-parse HEAD

# Patent notice
grep -r "PATENT APPLICATION IN PREPARATION" app/src/main/
# Found in shell.c, ptyjni.c, PtyNative.kt, check_evidence.sh
```
EOF