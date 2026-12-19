---
layout: default
title: Why PureShell — One-Pager
---

# Why PureShell?

**One sentence:** PureShell is **SQLite for shell** — a tiny, embeddable, Apache-2.0 capability that gives any Android app a real, programmable shell in-process. No root. No GPL. Just `implementation 'io.github.digivasserver-ai'`.

---

## The Problem

| Need | Current Options | The Gap |
|------|-----------------|---------|
| **Automation in-app** | Hardcode every action | Users can't script their workflows |
| **AI agent execution** | LLMs only suggest, can't run | No local execution surface |
| **MDM/remote diagnostics** | Push configs, not scripts | Rigid, can't adapt to device state |
| **Dev tools on mobile** | Toy REPLs, no real shell | No PTY, no fork/exec, no pipes |

**Root cause:** The only real shell on Android is **Termux — GPLv3, separate app, proot-dependent**. Enterprise legal blocks it. Building your own JNI+PTY is 6-12 months.

---

## The Solution

```gradle
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

```kotlin
// One line init
PureShell.init(context)

// Run anything from a background thread, get a structured result
val result = PureShell.run("ls -la /sdcard/Download")
result.exitCode      // Int
result.stdout        // String
result.stderr        // String
result.durationMs    // Long

// Arbitrary shell runs through the SDK (in-process). The HTTP API exposes
// named lab sync tools only — there is no generic shell-over-HTTP endpoint:
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/health
# {"ok":true,"service":"deepsync"}
```

---

## Why It Wins

| Differentiator | What It Means For You |
|----------------|----------------------|
| **Apache-2.0** | Legal approves. No copyleft. Commercial embed = green light. |
| **No root / no proot** | Runs in app sandbox. Stock Android. Play Store safe. |
| **Real PTY/JNI** | Not a REPL. Real fork/exec/waitpid. Real pipes. Real signals. |
| **In-process SDK** | The frozen `PureShell` facade (run/runStreaming/runScript/openSession) plus the emulator-backed `ShellSession`. The loopback HTTP API in the demo app is a demo surface, not part of the SDK. |
| **Dual shell mode** | Bundled (2197-line Apache shell) OR system `/system/bin/sh` (mksh, POSIX). |
| **Evidence-gated CI** | Every measurement claim has a `wc -l -c` / `readelf -h` / `unzip -l` command. Docs drift = build fail. |
| **Patent grant (Apache §3)** | Perpetual, worldwide, royalty-free patent license for users. Defensive pool. |
| **Honest conformance** | 18/18 on the published harness and 24/24 differential vs dash; not a POSIX certification (no job control). No surprises in production. |

---

## Verified Artifacts (Check in 30 seconds)

| Artifact | Size | Command |
|----------|------|---------|
| `shell.c` (source) | 2541 lines / 91,187 bytes | `wc -l -c app/src/main/c/shell.c` |
| `assets/bin/sh` (binary, SDK committed) | 61,920 bytes | `wc -c pureshell-sdk/src/main/assets/bin/sh` |
| ELF header | ELF64 AArch64 PIE, entry 0x3198 | `readelf -h pureshell-sdk/src/main/assets/bin/sh` |
| APK native binaries | 10 artifacts (4 ABI × libptyjni.so + 1 libpejni.so + 5 sh) | `unzip -l app-debug.apk \| grep -E '\.so$|bin/sh'` |
| GPL scan | 0 matches | `unzip -l app-debug.apk \| grep -ci gpl` |

**Verification:** current checkout (`git rev-parse HEAD`) plus `tools/verify_measurements.sh`

---

## Target Use Cases (Shippable Now)

| Category | Example | PureShell Enables |
|----------|---------|-------------------|
| **MDM/EMM** | "Run compliance check" | Push script → get JSON → no ADB |
| **Automation** | "If disk > 90%, clean logs" | User writes shell script, not config |
| **AI Agents** | "Rename 500 photos" | LLM calls API → executes → returns output |
| **IoT Gateway** | "Publish sensor data" | `mosquitto_pub -t "sensor/1" -m "$(read_sensor)"` |
| **Dev Tools** | Pocket IDE | Real terminal, not toy REPL |
| **Diagnostics** | "Health check" | Run script → return JSON → dashboard |

---

## The Moat

```
Apache-2.0 + Evidence-Gated CI + Patent Grant + Embeddable SDK
        = Legal Safe + Trustworthy + Defensible + AI-Ready
```

No competitor has all four.

---

## Status

| Item | Status |
|------|--------|
| Runtime on device | ✅ Verified (SM-S721B, Android 17) |
| APK build | ✅ Universal (arm64-v8a, armeabi-v7a, x86_64, x86) |
| Measurements verified | ✅ CI gate (`tools/verify_measurements.sh`) |
| Provenance declared | ✅ Signed author declaration |
| Patent applications | 📝 In preparation (not filed) |
| Maven Central AAR | 🚧 Next milestone |
| Sample apps | 🚧 3 in progress |
| Ctrl-D / UTF-8 | 📋 Documented open items |

---

## Next Step

**For evaluation:** Download `app-debug.apk` from [Releases](https://github.com/digivasserver-ai/pureshell/releases), install on test device, hit `GET /health`.

**For partnership:** We're targeting MDM vendors, automation platforms, and AI agent frameworks. The AAR + Maven Central publish is the next milestone — early partners get input on API surface.

**Contact:** hello@digivas.io | [GitHub](https://github.com/digivasserver-ai/pureshell)

---

*PureShell — Shell as a Capability for Android. Apache-2.0. No Root. No GPL. Just works.*
EOF