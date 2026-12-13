# PureShell SDK

Embeddable Android library module. The public API is `dev.lab.pureshell.PureShell`
plus its nested `ShellResult`, `StreamingResult`, and `InteractiveSession`
types; see `api.txt` for the frozen surface checked by
`tools/verify_measurements.sh`.

## Native libraries are intentional prebuilts

`libptyjni.so` for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64` is built
outside Gradle (no NDK download) and checked in under `src/main/prebuilt/`.
Rebuild with `tools/build_pty.sh` and `tools/build_abi_variants.sh` from the
repository root.

The `.so` files are intentionally left unstripped in the AAR: Gradle reports
`Unable to strip the following libraries, packaging them as they are:
libptyjni.so`. Do not “fix” this by wiring in the full NDK or by stripping
blindly—the checked-in binaries are the measured artifacts the docs and gate
assert. If stripping is ever introduced, re-measure sizes and update the gate
in the same commit.

## Verification

Contract behavior is verified by instrumentation tests in this module:

```bash
gradle :pureshell-sdk:connectedDebugAndroidTest
```

Use one ADB transport to the physical device at a time for connected tests;
duplicate transports to the same device can confuse the installer.
