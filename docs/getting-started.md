---
layout: default
title: Getting Started — PureShell
---

# Getting Started

## Installation

### Gradle (Recommended)
```gradle
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

### Direct APK
Download from [Releases](https://github.com/digivasserver-ai/pureshell/releases)

## Quick Start

```kotlin
// Initialize (once per app lifecycle)
PureShell.init(context)

// Run a command from a background thread (blocking APIs reject the main thread)
val result = PureShell.run("ls -la /sdcard/Download")
println("Exit: ${result.exitCode}")
println("Output: ${result.stdout}")
```

### API contract

- `run`, `runStreaming`, and `runScript` block and throw if called from the main thread.
- One-shot commands use separate stdout/stderr pipes. Interactive PTY output is merged by design.
- `runStreaming` does not retain stdout. It returns `StreamingResult`, whose `stderrTail` contains the last 64 KiB of stderr; `stderrTruncated` is the machine-readable truncation signal.
- `runScript` timeout returns exit code `124` and appends `[pureshell: timed out after <timeoutMs>ms; exit 124]` to stderr. A legitimate child exit code of `124` can be distinguished only by that marker.
- Timeout descendant termination is best-effort; detached or double-forked descendants may escape.
- Interactive main-thread writes are limited to 16 KiB to bound, not eliminate, possible PTY blocking.
- Per-child memory caps are not currently enforced.

## Verification

All claims are verifiable in the current checkout:

```bash
# Verify shell.c source
wc -l -c app/src/main/c/shell.c
# 2381 lines / 84,011 bytes

# Verify binary
wc -c app/src/main/assets/bin/sh
# 59,176 bytes

# Verify ELF
readelf -h app/src/main/assets/bin/sh
# ELF64, AArch64, DYN, entry 0x2810, interpreter /system/bin/linker64

# Verify APK contents
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# Only libptyjni.so + assets/bin/sh

# Verify no GPL
unzip -l app-debug.apk | grep -ci gpl
# 0

# Verify checkout
git rev-parse HEAD
```

## Running the App

```bash
# Install
adb install -r app-debug.apk

# Launch dashboard (starts API server)
adb shell am start -n com.digivas.deepsync.pureshell/dev.lab.pureshell.deepsync.DashboardActivity

# Get API token
adb shell "run-as com.digivas.deepsync.pureshell cat shared_prefs/deepsync_prefs.xml | grep api_token"
```

## API Quick Test

```bash
# Get token
TOKEN=$(adb shell "run-as com.digivas.deepsync.pureshell cat shared_prefs/deepsync_prefs.xml | grep -o 'api_token\">[^<]*' | cut -d'>' -f2")

# Test health
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/health

# Run a tool
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8795/tool/memory_sync
```

## Requirements

- Android 8.0+ (API 26+)
- Internet permission (for HTTP API)
- No root, no proot, no special permissions

## Troubleshooting

| Issue | Solution |
|-------|----------|
| API not starting | Check `api_enabled` in SharedPreferences |
| Port in use | Change `api_port` in settings (default 8795) |
| 401 Unauthorized | Include `Authorization: Bearer <token>` header |
| Port 8399 in use | Default is 8795; change in settings |

## Next Steps

- [Architecture](architecture.md) — How it works
- [API Reference](api.md) — Full API docs
- [Compliance](compliance.md) — License & provenance
EOF