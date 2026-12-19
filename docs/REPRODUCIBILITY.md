# Reproducibility roadmap

Status: **objective, not achievement.** The provenance milestone (toolchain
versions, per-ABI SHA-256 hashes, functional evidence) is documented in
`provenance/PROVENANCE-SHELL.md`. Nothing in this file is claimed as done.

The distinction it exists to keep:

- **Provenance** shows *what was built*: which compiler, linker, sysroot and flags
  produced the committed binaries, and their hashes.
- **Reproducibility** aims to show that *someone else can rebuild the same bytes*
  from the same inputs.

## Current, measured state

| Component | Status |
|---|---|
| Binary provenance (toolchain + hashes) | Documented (VERIFIED in PROVENANCE-SHELL.md) |
| Four-ABI integrity hashes | Recorded |
| Host conformance harness | run.sh 34/34 + run.py 18/18 + differential 29/29 (2026-12-19, batch 3) |
| Reproducible builds | ESTABLISHED for the bundled shell (all four ABIs) and libptyjni.so (all four): rebuilding from the recorded inputs reproduces the recorded hashes byte-identically on this host, zero differences (2026-12-19, batch-2 fingerprint proof; same author, same machine). The APK as a whole is NOT claimed. |
| Independent rebuild verification | NOT done (third-party rebuild outstanding - the one Phase-2 step this lab cannot perform on itself) |

Known blocker: the pinned clang 22 host toolchain is an x86_64 binary and
cannot execute on this aarch64 machine. The 2026-12-18 rebuild therefore used
the NDK r29 sysroot with native clang 21.1.8, which is not bit-reproducible
against the 2026-12-14 binaries.

## Phase 1 - deterministic build environment

- Pin clang, LLD and NDK versions (recorded: clang 21.1.8, LLD 21.1.8, NDK r29
  `29.0.14206865`).
- Provide a runnable aarch64 toolchain, or a cross-host build environment.
- Record the complete build command, not just the flags.
- Hash all source and build inputs.

## Phase 2 - independent verification

- Rebuild each supported ABI from the recorded inputs.
- Compare against the recorded SHA-256 hashes.
- Document any difference and its cause.
- Establish whether byte-for-byte reproducibility is achievable at all.

## Phase 3 - conformance improvements

- Investigate the seven known mismatches in `conformance/run.sh`.
- Fix unintended behavioural differences.
- Document intentional divergences from mksh explicitly.
- Expand automated regression coverage.

Progress (2026-12-19, batches 0+2): the original seven mismatches were all
investigated - six were harness artifacts (corrected in batch 0, baseline
preserved in conformance/BASELINE-20261219.txt) and one was a genuine shell
defect (unterminated quote at EOF executing instead of failing; fixed in
batch 2). Batch 3 closed the deferred nested-$(...) edge (unterminated
command substitution now fails loudly with root-cause attribution. Two
$(-inside-double-quotes sub-variants split: the unterminated-dq one is
covered by batch 2; the closed-dq-wrapping variant diverges and is the
batch-4 candidate (the on-device suite caught a wrong-input verification
claim before commit - recorded in run.sh note 4c).
Harness now 34 cases at 34/34; differential vs dash 29/29.
Intentional divergences documented where they exist (e.g. trap `$?`
restoration follows the bash convention, not dash - PROVENANCE-SHELL.md
batch-1 record; the nested `$(...)` quote edge - run.sh note 4b).

## Rule for every phase

A phase is complete only when its result is produced by running something and
reading the output back - never by asserting it. An empty or killed probe is
INCONCLUSIVE, not a pass.
