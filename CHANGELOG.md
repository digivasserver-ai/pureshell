# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.3.0-rc1] - Unreleased (2026-12-15)

API widening (minor bump): `TerminalEmulator`, `KeyEncoder` and the
emulator-backed `ShellSession` are promoted from SDK-internal/app copies to
public SDK API (recorded in `pureshell-sdk/api.txt`); `Bootstrap` and
`PtyNative` stay internal. Additive only — the frozen `PureShell` facade is
unchanged.

### Changed
- `:app` now depends on `:pureshell-sdk` and its five duplicated copies
  (Bootstrap/ShellSession/TerminalEmulator/KeyEncoder/PtyNative) are deleted;
  the demo dogfoods the SDK. The SDK `Bootstrap` gains the app's SHA-256
  asset fingerprint (stale-shell-after-APK-update fix, observed 2026-12-13)
  and SDK `ShellSession` gains the `InterruptedException` stop() fix.
- Default `ShellMode` is now `BUNDLED` (the Apache-2.0 shell) in
  `run`/`runStreaming`/`runScript`; `SYSTEM` (mksh) is opt-in for full POSIX.
  (Correction to the rc4 entry below: rc4's changelog stated this default,
  but the code default remained `SYSTEM` until this release — the flip
  lands here.) KDoc corrected: bundled supports compound
  commands/functions/heredoc/`case`.
- Maven publication version `1.2.0-rc4` → `1.3.0-rc1`; a named `sonatype`
  staging repository and conditional GPG signing are wired in
  `pureshell-sdk/build.gradle.kts` (CI `publish-maven` job now passes an
  absolute `signing.secretKeyRingFile`).
- The newer arm64 `libptyjni.so` (12,208 B) previously only in `app/` is now
  the SDK's canonical prebuilt for that ABI.

### Fixed
- Gate (`tools/verify_measurements.sh`) now guards binary-size prose:
  stale `46,776`/`0x1fd8` in current docs fails, and key docs must state the
  current 53,688 B binary. Bootstrap-fingerprint check now reads the SDK copy.
- Docs: demo-app HTTP API no longer pitched as an SDK feature
  (README/why-pureshell/competitive aligned).

### CI
- New `verify-arm` job on `ubuntu-24.04-arm` builds the APK and runs
  conformance + differential against the bundled arm64 shell natively.

## [1.2.0-rc4] - 2026-12-13

### Fixed
- Token size documentation: reconciled 256-bit (32 bytes) across code, gate, and docs
- Bootstrap fingerprinting: APK updates now re-extract shell binary correctly
- Conformance harness: fixed relative path handling for absolute shell paths
- GPL staging script: now refuses to stage BusyBox (enforces no-GPL invariant)

### Added
- Compound statements: `if/elif/else`, `while/until`, `for`, function definitions
- Control flow builtins: `break`, `continue`, `return`
- Positional parameters (`$1..$9`, `$#`, `$@`, `$*`) via `set --`
- Parameter expansions: `${var:-default}`, `${var:=default}`, `${var:+alt}`, `${var?err}`, `${#var}`
- Arithmetic: comparisons (`<`, `<=`, `>`, `>=`, `==`, `!=`), logical (`&&`, `||`, `!`), hex/octal literals
- Globbing: `*`, `?`, `[...]` pattern matching
- Signal handling: `SIGINT`/`SIGQUIT` reset in child processes (fixes Ctrl-C)
- Bootstrap asset fingerprinting (SHA-256 + size stamp)

### Changed
- Default `ShellMode` for SDK: `BUNDLED` (Apache-2.0 shell)
- `shell.c` grew from 1173 to 1844 lines with compound statements
- Bundled binary grew from 11 KB to 38 KB
- Conformance: 5/18 → 18/18 on 18-case harness

### Security
- DEBUG_INPUT receiver guarded with `RECEIVER_NOT_EXPORTED` (SDK 33+)
- Token size: 256-bit (32 bytes) per `NONCE_BYTES = 32` constant

### Documentation
- README badges updated to resolve to local paths
- `docs/security.md`: token size corrected to 256-bit throughout
- `docs/architecture.md`, `docs/getting-started.md`: updated measurements
- `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md` added

## [1.2.0-rc3] - 2026-12-13

### Fixed
- Ctrl-C interrupt: child now resets `SIGINT`/`SIGQUIT` before `exec`
- On-screen Ctrl-C and Ctrl-D buttons added to `MainActivity`
- Rotation resize verified via PTY size callback

### Added
- `Ctrl-D` flush/exit reader + UTF-8 decoder/wcwidth in emulator
- Personal UI redesign: terminal home, snippets, connections tabs

## [1.2.0-rc2] - 2026-12-13

### Added
- Universal APK: 4 ABIs (arm64-v8a, armeabi-v7a, x86_64, x86)
- MinSdk 23, TargetSdk 36, CompileSdk 36
- History rewrite to remove `.kotlin/` blobs

## [1.2.0-rc1] - 2026-12-13

### Added
- Initial PureShell baseline: PTY/JNI bridge, bundled shell, HTTP API
- Apache-2.0 licensing with provenance declaration
- Conformance harness (5/18 baseline)
- Provenance declaration signed (AI-assisted)

---

**Legend:**
- `Added` for new features
- `Changed` for changes in existing functionality
- `Deprecated` for soon-to-be removed features
- `Removed` for now removed features
- `Fixed` for bug fixes
- `Security` for vulnerability fixes