# Contributing to PureShell

Thank you for your interest in contributing to PureShell! This document outlines the process and standards for contributions.

## Quick Links

- [Code of Conduct](CODE_OF_CONDUCT.md)
- [Security Policy](SECURITY.md)
- [Architecture Overview](docs/architecture.md)
- [API Reference](docs/api.md)

## How to Contribute

### Reporting Bugs

1. Check [existing issues](https://github.com/digivasserver-ai/pureshell/issues) first
2. Use the [Bug Report template](.github/ISSUE_TEMPLATE/bug_report.yml)
3. Include:
   - PureShell version (`git describe --tags` or APK version)
   - Device/emulator details (model, Android version, ABI)
   - Steps to reproduce
   - Expected vs actual behavior
   - Relevant logs (`adb logcat` or `pty_raw.log`)

### Suggesting Features

1. Check [existing discussions](https://github.com/digivasserver-ai/pureshell/discussions)
2. Use the [Feature Request template](.github/ISSUE_TEMPLATE/feature_request.yml)
3. Explain the use case and why it belongs in PureShell

### Pull Requests

1. Fork the repo and create a branch: `git checkout -b feat/your-feature`
2. Make changes with clear, focused commits
3. Run verification locally:
   ```bash
   bash tools/verify_measurements.sh
   python3 conformance/run.py /path/to/shell
   ```
4. Ensure all tests pass: `bash tools/build_apk.sh`
5. Open PR with clear description linking any related issues

## Development Setup

### Prerequisites

- Android SDK (API 26+ — matches `minSdk = 26` in both modules; the gate asserts this)
- NDK r29+ (for native compilation)
- JDK 17+
- Gradle 9.8+ (via wrapper)

### Building

```bash
# Build debug APK
bash tools/build_apk.sh

# Build all ABI variants
bash tools/build_abi_variants.sh

# Run conformance tests
python3 conformance/run.py /path/to/shell
```

### Native Development

```bash
# Compile shell.c directly (host)
gcc -O2 -Wall -o ps-sh app/src/main/c/shell.c

# Cross-compile for Android (via NDK)
bash tools/build_abi_variants.sh
```

## Code Standards

### C Code (`shell.c`, `ptyjni.c`)

- C99 / POSIX.1-2008
- `-Wall -Wextra -Werror` clean
- No external dependencies beyond libc/Bionic
- Async-signal-safe operations only in signal handlers
- Document all non-obvious behavior with comments

### Kotlin Code

- Follow [Kotlin Coding Conventions](https://kotlinlang.org/docs/coding-conventions.html)
- No `androidx` dependencies in SDK module
- Prefer `sealed class` for state machines
- Use `Result` for error handling
- Document public API with KDoc

### Commit Messages

Follow [Conventional Commits](https://www.conventionalcommits.org/):

```
type(scope): short description

Longer explanation if needed.

Fixes #123
```

Types: `feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `perf`, `security`

### Testing Requirements

Every PR must pass:

1. `bash tools/verify_measurements.sh` — measurements match docs
2. `bash tools/build_apk.sh` — APK builds with all 4 ABIs
3. `python3 conformance/run.py` — 18/18 conformance
4. SDK contract tests (5) + hardening tests (9) pass

## Release Process

1. Update `CHANGELOG.md` with release notes
2. Bump version in `app/build.gradle.kts` and `pureshell-sdk/build.gradle.kts`; update the coordinate in `README.md`/`docs/` and the supported-version table in `SECURITY.md`; run `bash tools/verify_measurements.sh` (gate must be green)
3. Create annotated tag: `git tag -a v1.x.y -m "PureShell v1.x.y"`
4. Push tag: `git push origin v1.x.y`
5. GitHub Actions builds release artifacts
6. Draft GitHub Release with artifacts and notes
7. For Maven Central, follow [PUBLISHING.md](PUBLISHING.md) (secrets + tag flow + post-publish verification)

## Questions?

- Open a [Discussion](https://github.com/digivasserver-ai/pureshell/discussions)
- Email: hello@digivas.io