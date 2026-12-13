---
layout: default
title: Getting Started — PureShell
---

# Getting Started

## Installation

### Gradle (Recommended)
```gradle
implementation "com.digivas.pureshell:pureshell:1.2.0"
```

### Direct APK
Download from [Releases](https://github.com/digivasserver-ai/pureshell/releases)

## Quick Start

```kotlin
// Initialize (once per app lifecycle)
PureShell.init(context)

// Run a command
val result = shell.run("ls -la /sdcard/Download")
println("Exit: ${result.exitCode}")
println("Output: ${result.stdout}")
```

## Verification

All claims are verifiable at frozen tag `v1.2.0-rc3` (`32c34cc`):

```bash
# Verify shell.c source
wc -l -c app/src/main/c/shell.c
# 192 lines / 4,379 bytes

# Verify binary
wc -c app/src/main/assets/bin/sh
# 10,224 bytes

# Verify ELF
readelf -h app/src/main/assets/bin/sh
# ELF64, AArch64, DYN, entry 0xcf8, interpreter /system/bin/linker64

# Verify APK contents
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# Only libptyjni.so + assets/bin/sh

# Verify no GPL
unzip -l app-debug.apk | grep -ci gpl
# 0

# Verify tags
git ls-remote --tags origin | grep v1.2.0-rc3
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