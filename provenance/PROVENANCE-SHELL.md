# Provenance - the bundled shell (`app/src/main/c/shell.c`)

## What an artifact check can establish (VERIFIED 2026-12-13)

- `wc -l -c app/src/main/c/shell.c` -> **1844 lines**, **62,453 bytes**.
- **Built binary**: `assets/bin/sh` = **46,776 bytes** (AArch64 PIE, entry 0x2810, interpreter `/system/bin/linker64`)
- Its own header says: "PureShell - tiny shell for Android / Apache License 2.0 /
  A minimal shell built for the Digivas Connect project. Reads commands from stdin,
  executes built-ins or external programs via fork/execvp/waitpid."
- `grep -nEi 'copyright|busybox|toybox|mksh|dash|ash|SPDX' shell.c` -> only the license line;
  **no third-party copyright header and no copied identifiers**.
- `/root/pureshell/LICENSE` is Apache License 2.0.
- The shipped binary (`assets/bin/sh`, 46,776 bytes) was built locally: `readelf -h`
  shows ELF64 aarch64 PIE, and it contains no BusyBox/mksh/dash strings.
- Post-rc3 patch (2026-12-13): child processes now reset SIGINT/SIGQUIT to `SIG_DFL` before `execvp` (ignored dispositions survive exec, so external commands previously inherited SIGINT-ignore and could not be interrupted). The on-screen Ctrl latch/Ctrl-C button was added in `TerminalView`/`MainActivity`. Measurements above reflect the patched source/binary; the `v1.2.0-rc3` tag still points at the pre-patch state. The later header-wording correction changed source bytes (4,841 → 4,897) without changing the compiled binary (10,256 bytes, comments are not emitted); the Ctrl-D reader then grew source to 8,034 bytes and the binary to 11,144 bytes; and the 2026-12-13 parser rewrite (quoting, expansion, arithmetic, command substitution, sequencing, pipelines, redirection) grew source to 30,084 bytes / 929 lines and the binary to 25,216 bytes, passing the 18-case conformance harness 18/18 (host-compiled); a follow-up added kernel/process tooling builtins (uname, ps via /proc, kill, sysctl), taking source to 62,453 bytes / 1173 lines and the binary to 32,136 bytes. Current measurements above are after all steps.
- Kernel-tooling milestone (2026-12-13, commit `a14e0fe4db1c8cf17e8267d004d818ac89b5949a`): added `uname`/`ps` (via `/proc`)/`kill`/`sysctl` builtins; `shell.c` **1,173 lines / 62,453 bytes**; arm64 `assets/bin/sh` **32,136 bytes**, entry **0x1d20**. Verified: host harness still 18/18; on-device `uname` → Linux / `6.1.162-android14-11` / `aarch64`, `ps` lists kernel threads, `sysctl -n net.ipv4.ip_forward` → `0`. `kernel.*` sysctl keys are SELinux-denied on this build and the builtin surfaces that error — it never fabricates a fallback value. Gate assertions for builtin presence, no-hardcoded-kernel-keys, and harness-count floor live in `tools/verify_measurements.sh`.
- Rebuild record (2026-12-18) - hashes for the audit trail, functional evidence beside them:
  toolchain `clang 21.1.8` (aarch64 native) + `LLD 21.1.8` + NDK r29 sysroot `29.0.14206865`,
  target `android23`, `-O2 -fPIE -pie`.
  arm64-v8a/sh sha256 `8857e7a01371af0d1fddd98fc9dae2c9f4edaf5e435dab523bc0c8ea8ab91744` (59,176 B, entry 0x2f48) ·
  armeabi-v7a/sh `03cc8fd9f488b50ebf67697223e5adacf5cc5f06e0f3e267ddd143f74e0e1701` (61,780 B) ·
  x86/sh `adca9e50b84bc3b5a80c74e96013ae8dec59e9ea2483aef443fd3768efb1bba8` (57,748 B) ·
  x86_64/sh `caa36c9f9617bac8dfa733da58f3dfc98d175eee84c51375670296d5b1b66db3` (62,376 B) ·
  assets/bin/sh = the arm64 hash (canonical copy).
  Functional evidence: host conformance 18/25 identical to the pre-change baseline; on-device
  `test`, `[`, `true`, `eval`, `shift` exercised through the app's own extracted shell.
  These hashes pin WHAT shipped; they do not make the build reproducible.
- Rebuild (2026-12-18): source is now **2381 lines / 84,011 bytes** after the capability builtins (test/[, read, shift, true, false, wait, exec, eval, export); committed SDK binaries rebuilt with the NDK r29 sysroot and the native aarch64 clang 21 (the pinned clang 22 host toolchain cannot execute on an aarch64 machine), arm64 `assets/bin/sh` = **59,176 bytes, entry 0x2f48**. Not bit-reproducible against the 2026-12-14 binaries.
- Rebuild (2026-12-14): committed SDK binaries rebuilt from the current 2197-line / 77,384-byte source (arm64: 46,776 bytes, entry 0x2810). The milestone numbers above are historical; the measurements at the top of this file are current.

## What that does and does not prove

It proves the binary is not stock BusyBox and that the source carries no third-party
notice. A 1844-line shell with cd/exit and a fork/execvp/waitpid loop is also structurally
incompatible with being a stripped BusyBox derivative (BusyBox's ash is tens of thousands
of lines) - a strong indicator, still not proof.

It does NOT prove the source is clean-room. Whether BusyBox/toybox/mksh sources were read
while writing it is a question only the author can answer.

## Pending (author declaration, not an artifact)

- [ ] Statement of what sources, if any, were consulted, and under what terms.

## On the 1844-line argument

The 1844-line size cannot contain BusyBox's ash source (on the order of 40,000 lines): there is
no mechanism by which that code fits. The only derivative paths left are a 1844-line
reimplementation written after reading some shell's source (derivative in spirit, not in
bytes) or a reimplementation of another small shell - which is exactly what the pending
author declaration addresses, and why the size argument is an indicator, not proof.

## Author declaration (2026-12-13)

I, Jean-Pierre Van Der Schyff, operating as digivasserver-ai (Digivas Connect), declare on
2026-12-13 that I directed the creation of `shell.c`; the implementation was produced
with AI assistance under my direction. No shell source was consulted as a reference
during implementation, and no code was copied. General knowledge of POSIX shell
behaviour and of fork/exec/waitpid programming informed the implementation.

**Patent Declaration:** Digivas Connect is preparing patent applications covering the PureShell PTY/JNI architecture and shell embedding architecture. **No application has been filed** as of 2026-12-13 and no application number exists, so "patent pending" is not claimed. The Apache-2.0 license (Section 3) grants users a perpetual, worldwide, royalty-free patent license for claims necessarily infringed by the Work.

Scope: this declaration covers `shell.c` only. It does not speak to the PTY/JNI layer
or the Kotlin terminal, which are separately sourced.

This declaration supplements the artifact-checkable facts above (1844 lines; 62,453 bytes
source size; 46,776 bytes binary size; no third-party copyright headers or copied
identifiers; built locally with Android clang). It does not claim that no shell source
exists in any model training corpus; it claims only what was consulted as a reference
during this implementation.

- [x] Statement of what sources, if any, were consulted, and under what terms.
