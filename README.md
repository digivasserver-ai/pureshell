# PureShell — a Digivas Connect product

[![Apache-2.0 Shell](badge-apache.png)](LICENSE)
[![18/18 Conformance](badge-conformance.png)](conformance/)
[![VERIFIED](badge-verified.png)](docs/compliance.md)
[![PTY-Backed](badge-pty.png)](conformance/)
[![Android Native](badge-android.png)](provenance/PROVENANCE-SHELL.md)
[![No GPL](badge-nogpl.png)](docs/compliance.md)

<p align="center">
<img src="animated-active-smooth.gif" alt="PureShell ACTIVE" width="200">
</p>

A Linux shell on Android with no proot and no emulation. A Digivas Connect product.</p>

PureShell is a terminal app that runs a small, permissively-licensed shell natively on the Android kernel, inside the app sandbox. The PTY/JNI plumbing is shell-agnostic: the bundled userland is one option; Android's own `/system/bin/sh` (mksh) is another, through the identical PTY path.

> ELF is a binary container format (System V ABI), not a language. On Android, the kernel runs `/system/bin/linker64` as the interpreter for dynamically linked ELF binaries — which is why the shell process appears as `linker64 …/bin/sh` in `ps`. The bundled shell is a normal dynamically-linked ELF executed directly by the kernel on the physical CPU; `linker64` is the same loader every Android process uses, and there is no instruction translation or emulation layer. See `provenance/PROVENANCE-SHELL.md`.

## Conformance — read this first

The bundled shell is a ~1173-line shell with `cd`, `pwd`, and `exit` builtins plus kernel/process tooling (`uname`, `ps` via `/proc`, `kill`, `sysctl`), quoting, `$VAR`/`$?` expansion, `$((…))` arithmetic, `$(…)`/backtick substitution, assignments, `;`/`&&`/`||` sequencing, pipelines, and redirection. It is **not** a full POSIX shell (no job control or globbing) and does not claim to be one — use `/system/bin/sh` (mksh) mode for full POSIX behavior.

Conformance harness (`conformance/run.py`, 18 cases), host-compiled from `shell.c`:

- host `/bin/sh` baseline: **18/18** — harness sanity check only (validates the harness, not the bundled shell)
- bundled custom shell: **18/18** — all harness cases pass; this is not a POSIX certification.

The 18/18 measures the bundled shell's surface on this harness, not the terminal or the PTY layer, which are separate components.

Per-case results for the bundled shell (host `/bin/sh` passes all 18), reproduced 2026-12-13:

| Case | Bundled | Case | Bundled |
|------|---------|------|---------|
| echo-basic | ✅ pass | quote-s | ✅ pass |
| echo-empty | ✅ pass | quote-d | ✅ pass |
| pwd | ✅ pass | arith | ✅ pass |
| cd-root | ✅ pass | cmdsub | ✅ pass |
| exit-0 | ✅ pass | backtick | ✅ pass |
| semicolon | ✅ pass | empty-line | ✅ pass |
| and | ✅ pass | external-ls | ✅ pass |
| or | ✅ pass | — | — |
| pipe | ✅ pass | — | — |
| redirect | ✅ pass | — | — |
| var | ✅ pass | — | — |

Reproduce: `python3 conformance/run.py <shell> <label>` (`conformance/run.py` in this repo). Source record: `wiki/PURESHELL-CONFORMANCE-20261213.md` in `digivasserver-ai/dev-lab-memory` on `master` (corrected record first committed at `ade3252c2`; supersedes `bf1b7f40b`).

## Licensing & IP

Apache License 2.0 (see `LICENSE`). No GPL userland is bundled in the current build; no GPL libraries are mapped in system-shell mode. Bundled mode loads whatever is bundled — re-run the `unzip -l` and `/proc/PID/maps` checks whenever the userland changes. Provenance and the signed author declaration: `provenance/PROVENANCE-SHELL.md`.

**Patent status:** Patent applications for the PTY/JNI embedding architecture are in preparation by Digivas Connect and have **not been filed** — no application number exists yet, so "patent pending" is not claimed. The Apache-2.0 license includes an explicit patent grant (Section 3) for claims necessarily infringed by the Work.

## Pin

Checkable at tag `v1.2.0-rc4` in this repository:

- this repo (`digivasserver-ai/pureshell`): tag `v1.2.0-rc4`
- lab memory (`digivasserver-ai/dev-lab-memory`): `wiki/PURESHELL-CONFORMANCE-20261213.md` on `master` — that repo carries tag `v1.2.0-rc1` only, so do not assume the same tag exists in both

`git rev-parse <tag>` returns the annotated tag object, not the commit — use `<tag>^{commit}`.

## Status

Built, installed, and running on a physical SM-S721B (r12s) whose build reports Android 17 / SDK 37. Lab-grade and honest about its limits — not a production release. Open items, all documented rather than hidden: UTF-8 wide-char *rendering* is implemented (decoder + wcwidth in `TerminalEmulator`) and host-tested, but not yet device-verified visually; Ctrl-C interrupt, Ctrl-D flush/exit, and rotation resize were tested on-device 2026-12-13 (foreground `sleep` child dies on Ctrl-C, shell survives; Ctrl-D mid-line executes the buffered line, Ctrl-D at an empty prompt exits cleanly; size callback fires on rotation). The bundled shell's parser features were exercised on-device through the real PTY input path 2026-12-13 (pipeline, `$((…))` arithmetic, `$(…)` substitution, quoted variable expansion), and the bootstrap stamp now fingerprints the packaged asset so an updated APK re-extracts its shell instead of running the previous build's binary. No SBOM/signed reproducible release yet. The author declaration is signed (see `provenance/PROVENANCE-SHELL.md`).

### Build Artifacts

- **APK**: `debug/app-debug.apk` (≈956 KiB, measured 2026-12-13) — bundled shell + PTY JNI
- **Native C shell**: 38,178 bytes (`shell.c`) — Apache 2.0 licensed
- **PTY library**: 11,832 bytes (`libptyjni.so`)
- **License audit**: `unzip -l APK | grep -i GPL` = 0 matches

Cross-compiled binaries targeting `aarch64-linux-android` use `/system/bin/linker64` and Bionic libc.

## Scope boundary — what is (and is not) in the APK

The embeddable artifact is the APK only: `libptyjni.so` plus the bundled `sh` binary, built for four ABIs in one universal APK — `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `x86` (32-bit) — targeting API 23+ (`minSdk 23`). No compiler, no Tumbleweed userland, and no NDK runtime is bundled in it — verify with `unzip -l app-debug.apk`. Runtime on non-ARM64 ABIs is build-verified (ELF headers) but not emulator-tested from this ARM lab.

The GCC/Clang/NDK toolchains mentioned in lab notes are **build-host tools in the development lab's proot**, used to produce those two binaries. They are not shipped, not fetched at runtime, and not part of the embeddable artifact. The proot/Tumbleweed layer is how this lab builds and tests; an embedder receives only the APK contents above and the GPL audit (`unzip -l APK | grep -i GPL` = 0) applies to that artifact.

If the bundled userland ever changes, re-run the `unzip -l` and `/proc/PID/maps` checks before claiming the audit still holds.
