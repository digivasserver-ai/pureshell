## Description

Briefly describe the changes in this PR.

## Related Issues

Fixes #(issue number)

## Type of Change

- [ ] Bug fix (non-breaking change fixing an issue)
- [ ] New feature (non-breaking change adding functionality)
- [ ] Breaking change (fix or feature that would cause existing functionality to not work as expected)
- [ ] Documentation update
- [ ] Refactor / cleanup (no functional change)
- [ ] Performance improvement
- [ ] Security fix

## Areas Affected

- [ ] SDK (`pureshell-sdk/`)
- [ ] Native shell (`app/src/main/c/`)
- [ ] App UI (`app/src/main/kotlin/.../MainActivity.kt`, `TerminalView.kt`, etc.)
- [ ] HTTP API / Sync (`deepsync/`)
- [ ] Build system (Gradle, NDK, ABI variants)
- [ ] Documentation
- [ ] Tests / CI

## Testing Done

- [ ] `bash tools/verify_measurements.sh` passes
- [ ] `bash tools/build_apk.sh` succeeds
- [ ] `python3 conformance/run.py /path/to/shell` → 18/18 PASS
- [ ] SDK contract tests pass (5 tests)
- [ ] Hardening tests pass (9 tests)
- [ ] Manual testing on device:
  - [ ] Bundled shell mode
  - [ ] System shell mode
  - [ ] Device model: ___________

## Checklist

- [ ] My code follows the project's code style
- [ ] I have performed a self-review of my code
- [ ] I have commented my code, particularly in hard-to-understand areas
- [ ] I have made corresponding changes to the documentation
- [ ] My changes generate no new warnings or errors
- [ ] I have added tests that prove my fix is effective or that my feature works
- [ ] New and existing unit tests pass locally with my changes
- [ ] Any dependent changes have been merged and published

## Screenshots / Logs (if applicable)

| Before | After |
|--------|-------|
|        |       |

## Additional Context

Add any other context, configuration, or data that might be relevant.