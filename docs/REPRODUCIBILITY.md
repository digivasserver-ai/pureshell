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
| Host conformance harness | 18/25 (unchanged by the 2026-12-18 capability builtins) |
| Reproducible builds | NOT established |
| Independent rebuild verification | NOT done |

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

## Rule for every phase

A phase is complete only when its result is produced by running something and
reading the output back - never by asserting it. An empty or killed probe is
INCONCLUSIVE, not a pass.
