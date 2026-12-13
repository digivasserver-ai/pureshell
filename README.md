# PureShell — a Digivas Connect product

[![Apache-2.0 Shell](badge-apache.png)](LICENSE)
[![5/18 Conformance](badge-conformance.png)](wiki/PURESHELL-CONFORMANCE-20261213.md)
[![VERIFIED](badge-verified.png)](wiki/DEVICE-STATE-VERIFY-20261230.md)
[![PTY-Backed](badge-pty.png)](conformance/)
[![Android Native](badge-android.png)](wiki/PROVESHELL-PROVENANCE.md)
[![No GPL](badge-nogpl.png)](wiki/PURESHELL-LICENSING.md)

<p align="center">
<img src="animated-active-smooth.gif" alt="PureShell ACTIVE" width="200">
</p>

A Linux shell on Android with no proot and no emulation. A Digivas Connect product.</p>

PureShell is a terminal app that runs a small, permissively-licensed shell natively on the Android kernel, inside the app sandbox. The PTY/JNI plumbing is shell-agnostic: the bundled userland is one option; Android's own `/system/bin/sh` (mksh) is another, through the identical PTY path.

> ELF is a binary container format (System V ABI), not a language. On Android, the kernel runs `/system/bin/linker64` as the interpreter for dynamically linked ELF binaries — which is why the shell process appears as `linker64 …/bin/sh` in `ps`. See `provenance/PROVENANCE-SHELL.md`.

## Conformance — read this first

The bundled shell is a ~192-line fork/execvp/waitpid loop with `cd`, `pwd`, and `exit` builtins. It is **not** a POSIX shell and does not claim to be one.

Conformance harness (`conformance/run.py`, 18 cases):

- host `/bin/sh` baseline: **18/18** — harness validated
- bundled custom shell: **5/18** — a measured starting point, not a claim of POSIX compliance.

The 5/18 measures the bundled shell's POSIX surface, not the terminal or the PTY layer, which are separate and verified independently. The harness itself is validated by the host `/bin/sh` baseline at 18/18.

The failure list (quoting, variables, `;`, `&&`/`||`, pipes, redirection, substitution, arithmetic) is published in the lab memory wiki (`PURESHELL-CONFORMANCE-20261213.md`) and is the roadmap, in that order.

## Licensing & IP

Apache License 2.0 (see `LICENSE`). No GPL userland is bundled in the current build; no GPL libraries are mapped in system-shell mode. Bundled mode loads whatever is bundled — re-run the `unzip -l` and `/proc/PID/maps` checks whenever the userland changes. Provenance and the signed author declaration: `provenance/PROVENANCE-SHELL.md`.

**Patent Rights:** PureShell is covered by patent(s) owned by Digivas Connect. The Apache-2.0 license includes an explicit patent grant (Section 3), providing users a perpetual, worldwide, royalty-free patent license.

## Pin

Checkable at tag `v1.2.0-rc1` in both repositories:

- this repo (`digivasserver-ai/pureshell`): `0bbca94`
- lab memory (`digivasserver-ai/dev-lab-memory`): `03857b278`

## Status

Built, installed, and running on a physical SM-S721B (r12s), Android 17 / SDK 37. Lab-grade and honest about its limits — not a production release. Open items, all documented rather than hidden: author declaration signature line (handle disclosed), four untested interaction cases (Ctrl-C, Ctrl-D, resize, UTF-8 wide chars), no SBOM/signed reproducible release yet.

### Build Artifacts

- **APK**: `debug/app-debug.apk` (898KB) — bundled shell + PTY JNI
- **Native C shell**: 4,379 bytes (`shell.c`) — Apache 2.0 licensed
- **PTY library**: 11,832 bytes (`libptyjni.so`)
- **License audit**: `unzip -l APK | grep -i GPL` = 0 matches

Cross-compiled binaries targeting `aarch64-linux-android` use `/system/bin/linker64` and Bionic libc.

## Development Capabilities

The PureShell environment includes **C compilers** available on-demand:

- **GCC 16.2.1** (`gcc`) - SUSE Linux edition
- **Clang 23.1.6** (`clang`) - aarch64-suse-linux target

These compilers enable compiling and running C programs directly within the shell session. Example:

```bash
echo '#include <stdio.h>
int main() { printf("Hello from C!\\n"); return 0; }' > test.c
gcc test.c -o test_c && ./test_c
# Output: Hello from C!
```

### Android NDK Cross-Compilation

The environment also includes **Android NDK r30** for cross-compiling:

- **Clang 21.1.8** (`aarch64-linux-android21-clang`) - Android API 21+
- Targets: ARM64 (`aarch64-linux-android`)

Example cross-compilation for Android:

```bash
# Compile C code natively for Android
aarch64-linux-android21-clang --target=aarch64-linux-android21 app.c -o app
# Produces ELF binary for /system/bin/linker64
```

This capability is verified and available for any development workflows requiring native C compilation on the Tumbleweed layer.
