<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg">
    <img alt="PureShell — Shell as a Capability for Android" src="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg" width="100%">
  </picture>

  <p>
    <a href="https://github.com/digivasserver-ai/pureshell/actions"><img src="https://img.shields.io/github/actions/workflow/status/digivasserver-ai/pureshell/pages.yml?label=Pages%20Deploy" alt="Pages Deploy" /></a>
    <a href="https://github.com/digivasserver-ai/pureshell/releases"><img src="https://img.shields.io/github/v/release/digivasserver-ai/pureshell?include_prereleases&label=Latest%20Release" alt="Latest Release" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/github/license/digivasserver-ai/pureshell?label=License" alt="License" /></a>
    <a href="https://github.com/digivasserver-ai/pureshell/actions/workflows/verify.yml"><img src="https://img.shields.io/github/actions/workflow/status/digivasserver-ai/pureshell/verify.yml?label=Verification" alt="Verification" /></a>
    <a href="https://github.com/digivasserver-ai/pureshell/issues"><img src="https://img.shields.io/github/issues/digivasserver-ai/pureshell" alt="Issues" /></a>
    <a href="https://github.com/digivasserver-ai/pureshell/discussions"><img src="https://img.shields.io/github/discussions/digivasserver-ai/pureshell" alt="Discussions" /></a>
  </p>

  <p>
    <a href="#quickstart">Quickstart</a> •
    <a href="#features">Features</a> •
    <a href="#architecture">Architecture</a> •
    <a href="docs/api.md">API Reference</a> •
    <a href="CONTRIBUTING.md">Contributing</a>
  </p>
</div>

---

## 🎨 Visual Assets (HTML Source)

The animated demo and hero banners are available as direct HTML sources:

| Asset | HTML Source | Direct Link |
|-------|-------------|-------------|
| **Animated Demo (GIF)** | `<img src="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/animated-active-smooth.gif" alt="PureShell ACTIVE demo" width="720">` | [animated-active-smooth.gif](https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/animated-active-smooth.gif) |
| **Hero Banner (Light)** | `<img src="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg" alt="PureShell Hero" width="100%">` | [hero-light.svg](https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg) |
| **Hero Banner (Dark)** | `<img src="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-dark.svg" alt="PureShell Hero" width="100%">` | [hero-dark.svg](https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-dark.svg) |

**Embedding example:**
```html
<!-- Light/Dark adaptive hero -->
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-dark.svg">
  <source media="(prefers-color-scheme: light)" srcset="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg">
  <img alt="PureShell — Shell as a Capability for Android" src="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/assets/hero-light.svg" width="100%">
</picture>
```

---

> [!TIP]
> **PureShell** is not a terminal app — it's a **shell capability** you embed. One Gradle line gives your Android app a real, programmable shell with a local HTTP API. No root, no proot, no GPL.

## Visual Demo

<div align="center">
  <a href="https://raw.githubusercontent.com/digivasserver-ai/pureshell/main/animated-active-smooth.gif" target="_blank">
    <img src="animated-active-smooth.gif" alt="PureShell ACTIVE demo — click to view full size" width="720" style="max-width: 100%; height: auto; border-radius: 8px; box-shadow: 0 4px 12px rgba(0,0,0,0.3);" />
  </a>
  <br />
  <em>Click the demo to view full-size · Recorded on SM-S721B (Android 17)</em>
</div>

> [!IMPORTANT]
> The animated demo shows PureShell running on a physical SM-S721B (Android 17). The bundled Apache-2.0 shell executes pipelines, arithmetic, functions, and control flow — all verified on-device.

## Why PureShell?

| Need | Current Options | PureShell |
|------|-----------------|-----------|
| **In-app automation** | Hardcode every action | Users script their own workflows |
| **AI agent execution** | LLMs only suggest, can't run | Local HTTP API = real execution |
| **MDM/remote diagnostics** | Push configs, not scripts | Push scripts, get JSON results |
| **Dev tools on mobile** | Toy REPLs, no real shell | Real PTY, fork/exec, pipes |

**Root cause:** The only real shell on Android is **Termux — GPLv3**, forcing copyleft on your entire app. PureShell gives you a **real, auditable shell** with a **local HTTP API** — Apache-2.0 licensed, no root, no proot, no GPL.

---

## Quickstart

### Gradle (Recommended)

```gradle
implementation "com.digivas.pureshell:pureshell:1.2.0"
```

```kotlin
// Initialize once per app lifecycle
PureShell.init(context)

// Run a command from a background thread (blocking APIs reject the main thread)
val result = PureShell.run("ls -la /sdcard/Download")
println("Exit: ${result.exitCode}")
println("Output: ${result.stdout}")
```

### Direct APK

Download the latest signed APK:

- **Release (signed)**: [pureshell-v1.2.0-rc4.apk](https://digivasserver-ai.github.io/pureshell/apks/pureshell-v1.2.0-rc4.apk) (801 KB)
- **Debug**: [Releases page](https://github.com/digivasserver-ai/pureshell/releases)

```bash
adb install -r pureshell-v1.2.0-rc4.apk
```

---

## Features

| Feature | Description |
|---------|-------------|
| **Apache-2.0** | Permissive license, no copyleft — legal approves |
| **No Root / No Proot** | Runs in app sandbox, stock Android, Play Store safe |
| **Real PTY/JNI** | Not a REPL — real `fork/exec/waitpid`, real pipes, real signals |
| **Local HTTP API** | Kotlin, Java, Flutter, React Native, WebView — all call the same API |
| **Dual Shell Mode** | Bundled (Apache-2.0) OR system `/system/bin/sh` (mksh, POSIX) |
| **Evidence-Gated CI** | Every claim has a `wc -l -c` / `readelf -h` / `unzip -l` command |
| **Patent Grant (Apache §3)** | Perpetual, worldwide, royalty-free patent license |
| **Honest Conformance** | 18/18 on published harness; no job control/globbing — use system mode for POSIX |

---

## Architecture

```mermaid
flowchart TD
    subgraph App[Android App Process]
        direction TB
        UI[📱 Kotlin UI<br/>TerminalView · Dashboard · Settings]
        Session[🔄 ShellSession<br/>PTY Owner · Lifecycle]
        JNI[🔗 JNI Bridge<br/>ptyjni.c]
        API[🌐 HTTP API Server<br/>SyncService · Port 8795]
    end

    subgraph Native[Native Layer]
        direction TB
        PTY[🖥️ PTY Master/Slave<br/>openpty · fork/exec]
        Shell[(🐚 Native Shell<br/>shell.c (bundled) OR<br/>/system/bin/sh (system))]
    end

    subgraph External[External Access]
        direction TB
        SDK[📦 PureShell SDK<br/>run · runStreaming · openSession]
        HTTP[🔌 Local HTTP API<br/>Bearer Token Auth]
        UDS[🔒 Unix Domain Socket<br/>@pureshell.sock (abstract)]
    end

    UI -.->|onInput / onSize| Session
    Session -->|PTY ops| JNI
    JNI -->|openpty / forkExec| PTY
    PTY -->|fork / execve| Shell
    JNI <-->|read/write/ioctl| PTY
    
    Session -.->|spawn| API
    API -.->|Bearer token| HTTP
    API -.->|abstract UDS| UDS
    SDK -.->|run / openSession| Session
    SDK -.->|HTTP fallback| HTTP

    classDef app fill:#e3f2fd,stroke:#1976d2,stroke-width:2px;
    classDef native fill:#fff3e0,stroke:#f57c00,stroke-width:2px;
    classDef ext fill:#e8f5e9,stroke:#388e3c,stroke-width:2px;
    class UI,Session,JNI,API app;
    class PTY,Shell native;
    class SDK,HTTP,UDS ext;
```

### Two Shell Modes

| Mode | Shell | Use Case |
|------|-------|----------|
| **Bundled** | `shell.c` (1844 lines, Apache-2.0) | Full control, no GPL, default |
| **System** | `/system/bin/sh` (mksh) | Full POSIX, compatibility |

Both use the **same PTY path** — only the executable changes.

<details>
<summary><b>🔍 PTY/JNI Bridge Details</b></summary>

| Native Function | Purpose | Signature |
|-----------------|---------|-----------|
| `openpty()` | Open PTY master/slave pair | `IntArray` → `[masterFd, slaveFd]` |
| `forkExec(shellPath)` | Fork + exec shell on slave | `Int` → PID |
| `readBytes(fd, buffer)` | Read from PTY master | `Int` → bytes read |
| `writeBytes(fd, buffer)` | Write to PTY master | `Int` → bytes written |
| `setWindowSize(fd, rows, cols)` | `ioctl(TIOCSCTTY)` for resize | `Unit` |

</details>

> [!NOTE]
> **Same PTY path, different executable.** The Java/Kotlin layer is shell-agnostic — it only manages the PTY. The shell executable is swapped at spawn time via `Bootstrap.prepare()`.

---

## API Reference

## API Reference

### Base URL
```
http://localhost:8795
```
Default port **8795** (configurable in settings)

### Authentication
All endpoints require Bearer token:
```http
Authorization: Bearer <token>
```
Token is auto-generated on first run, stored in app-private `SharedPreferences`.

### Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/health` | Health check |
| `GET` | `/status` | Sync status & system info |
| `GET` | `/tools` | List available sync tools |
| `POST` | `/tool/<name>` | Run sync tool by name |
| `GET` | `/endpoint` | Get ADB endpoint |
| `POST` | `/endpoint` | Set ADB endpoint |
| `POST` | `/shizuku` | Start Shizuku server |

### Example
```bash
# Health check
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/health

# Run a sync tool
curl -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8795/tool/memory_sync
```

---

## Verification

All claims are verifiable in the current checkout:

<details>
<summary><b>🔍 Click to expand verification commands</b></summary>

```bash
# Verify shell.c source
wc -l -c app/src/main/c/shell.c
# 1844 lines / 62,453 bytes

# Verify binary
wc -c app/src/main/assets/bin/sh
# 38,072 bytes

# Verify ELF
readelf -h app/src/main/assets/bin/sh
# ELF64, AArch64, DYN, entry 0x1fd8, interpreter /system/bin/linker64

# Verify APK contents
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# 8 artifacts: 4× libptyjni.so + 4× sh

# Verify no GPL
unzip -l app-debug.apk | grep -ci gpl
# 0

# Verify conformance
python3 conformance/run.py /path/to/shell
# 18/18 PASS
```

</details>

> [!NOTE]
> The `verify_measurements.sh` script runs all these checks automatically and is gated in CI. Run `bash tools/verify_measurements.sh` to verify locally.

---

## Requirements

- Android 8.0+ (API 26+)
- Internet permission (for HTTP API)
- No root, no proot, no special permissions

---

## Documentation

| Document | Description |
|----------|-------------|
| [Getting Started](docs/getting-started.md) | Install, verify, run |
| [Architecture](docs/architecture.md) | PTY/JNI, shell modes, API |
| [API Reference](docs/api.md) | Full endpoint docs |
| [Compliance](docs/compliance.md) | License, GPL-free proof, provenance |
| [Security](docs/security.md) | Threat model, controls, residuals |
| [Brand](docs/brand.md) | Vision, use cases, roadmap |
| [Competitive](docs/competitive.md) | vs Termux, aShellYou, custom JNI |
| [Why PureShell](docs/why-pureshell.md) | One-pager for evaluation |
| [Patent](docs/patent.md) | Applications in preparation |
| [Security](docs/security.md) | Threat model, controls, residuals |

---

## Community

- [Contributing](CONTRIBUTING.md) — Development setup, code standards, PR process
- [Security Policy](SECURITY.md) — Vulnerability reporting, threat model
- [Code of Conduct](CODE_OF_CONDUCT.md) — Community standards
- [Changelog](CHANGELOG.md) — Version history
- [Discussions](https://github.com/digivasserver-ai/pureshell/discussions) — Q&A, ideas
- [Issues](https://github.com/digivasserver-ai/pureshell/issues) — Bugs, features

---

## License

Apache License 2.0 — see [LICENSE](LICENSE)

**Patent Rights:** Patent applications for PureShell are in preparation by Digivas Connect (not yet filed; no application number exists). The Apache-2.0 license includes an explicit patent grant (Section 3), providing users a perpetual, worldwide, royalty-free patent license.

---

## Links

- [GitHub Repository](https://github.com/digivasserver-ai/pureshell)
- [Releases](https://github.com/digivasserver-ai/pureshell/releases)
- [Issues](https://github.com/digivasserver-ai/pureshell/issues)
- [Email](mailto:hello@digivas.io)

---

*PureShell — Shell as a Capability for Android. Apache-2.0. No Root. No GPL. Just works.*