# Provenance - the bundled shell (`app/src/main/c/shell.c`)

## What an artifact check can establish (VERIFIED 2026-12-13)

- `wc -l app/src/main/c/shell.c` -> **192 lines**.
- Its own header says: "PureShell - tiny shell for Android / Apache License 2.0 /
  A minimal shell built for the Digivas Connect project. Reads commands from stdin,
  executes built-ins or external programs via fork/execvp/waitpid."
- `grep -nEi 'copyright|busybox|toybox|mksh|dash|ash|SPDX' shell.c` -> only the license line;
  **no third-party copyright header and no copied identifiers**.
- `/root/pureshell/LICENSE` is Apache License 2.0.
- The shipped binary (`assets/bin/sh`, 10,224 bytes) was built locally: `readelf -p .comment`
  shows Android clang 22 / LLD 21, and it contains no BusyBox strings.

## What that does and does not prove

It proves the binary is not stock BusyBox and that the source carries no third-party
notice. A 192-line shell with cd/exit and a fork/execvp/waitpid loop is also structurally
incompatible with being a stripped BusyBox derivative (BusyBox's ash is tens of thousands
of lines) - a strong indicator, still not proof.

It does NOT prove the source is clean-room. Whether BusyBox/toybox/mksh sources were read
while writing it is a question only the author can answer.

## Pending (author declaration, not an artifact)

- [ ] Statement of what sources, if any, were consulted, and under what terms.

## On the 192-line argument

The 192-line size cannot contain BusyBox's ash source (on the order of 40,000 lines): there is
no mechanism by which that code fits. The only derivative paths left are a 192-line
reimplementation written after reading some shell's source (derivative in spirit, not in
bytes) or a reimplementation of another small shell - which is exactly what the pending
author declaration addresses, and why the size argument is an indicator, not proof.
