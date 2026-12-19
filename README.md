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
    <a href="https://gateway.scarf.sh/digivasserver-ai/pureshell"><img src="https://scarf.sh/digivasserver-ai/pureshell/badge" alt="Scarf Analytics" /></a>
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

> [!TIP]
> **PureShell** is not a terminal app — it's a **shell capability** you embed. One Gradle line gives your Android app a real, programmable shell in-process (the demo app additionally shows a loopback HTTP surface — not part of the SDK). No root, no proot, no GPL. Evidence for every claim: [Verification status](#verification-status-2026-12-19) · [Provenance](provenance/PROVENANCE-SHELL.md) · [Security](SECURITY.md).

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

## Verification status (2026-12-19)

Every claim on this page links to the artifact behind it. These rows are re-established by the repo's own gates on every change — not asserted once:

| Evidence | State | Artifact |
|---|---|---|
| License & no-GPL provenance | Apache-2.0; the shell source carries no third-party copyright headers or copied identifiers | [provenance/PROVENANCE-SHELL.md](provenance/PROVENANCE-SHELL.md) · [docs/compliance.md](docs/compliance.md) |
| Shell conformance | 34/34 host harness (incl. 3 quote + 2 command-substitution syntax-error cases) · differential 29/29 vs dash | [conformance/](conformance) |
| On-device | 11/11 batch-2 quote suite + 10/10 batch-1 trap suite on SM-S721B (Android 17) against the committed arm64 binary (2026-12-19) | provenance record, commits `693bb95` + batch 2 |
| Build traceability | fingerprint-verified toolchain — pre-batch-2 source reproduces all four committed batch-1 binaries byte-identically (sha256 + `cmp`; the reproducibility roadmap's Phase-2 rebuild criterion, met for the bundled shell). Independent third-party rebuild still outstanding | [provenance/PROVENANCE-SHELL.md](provenance/PROVENANCE-SHELL.md) |
| Measurement gates | docs, binaries, hashes and entry points must agree in the same commit | `tools/verify_measurements.sh` · `tools/verify_reproducible.sh` · CI Verification badge |
| Security | threat model, verified controls, named residual risks, private reporting | [SECURITY.md](SECURITY.md) · [docs/security.md](docs/security.md) |

## Why PureShell?

| Need | Current Options | PureShell |
|------|-----------------|-----------|
| **In-app automation** | Hardcode every action | Users script their own workflows |
| **AI agent execution** | LLMs only suggest, can't run | In-process SDK = real execution (demo HTTP API shows the pattern) |
| **MDM/remote diagnostics** | Push configs, not scripts | Push scripts, get JSON results |
| **Dev tools on mobile** | Toy REPLs, no real shell | Real PTY, fork/exec, pipes |

**Root cause:** The only real shell on Android is **Termux — GPLv3**, forcing copyleft on your entire app. PureShell gives you a **real, auditable shell** as an embeddable SDK — Apache-2.0 licensed, no root, no proot, no GPL. "Auditable" here means artifacts, not adjectives: [provenance](provenance/PROVENANCE-SHELL.md) (no third-party identifiers), [compliance](docs/compliance.md), [conformance + gates](#verification-status-2026-12-19).

---

## Quickstart

### Gradle

Available on Maven Central:

```gradle
// settings.gradle.kts / build.gradle.kts
repositories {
    mavenCentral()
}
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

> **Release status:** `1.3.0-rc1` is a **release candidate** — a pre-release. The API may still change before a stable `1.3.0`; treat rc1 as evaluation-grade until then. Supported versions and policy: [SECURITY.md](SECURITY.md#supported-versions).

> **Optional: Scarf gateway** (download analytics)
> Create a gateway at [scarf.sh](https://scarf.sh) pointing to `https://repo1.maven.org/maven2/io/github/digivasserver-ai/pureshell/`, then use the gateway URL in place of `mavenCentral()`:
> ```gradle
> repositories {
>     maven { url = uri("https://gateway.scarf.sh/your-org/pureshell/") }
> }
> implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
> ```

```kotlin
// Initialize once per app lifecycle
PureShell.init(context)

// Run a command from a background thread (blocking APIs reject the main thread)
val result = PureShell.run("ls -la /sdcard/Download")
println("Exit: ${result.exitCode}")
println("Output: ${result.stdout}")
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

Download the latest release APK:

- **Release**: [pureshell-v1.3.0-rc1.apk](https://digivasserver-ai.github.io/pureshell/apks/pureshell-v1.3.0-rc1.apk) (859 KB) — signed with the project debug keystore (`CN=PureShell Debug`); for distribution re-sign with your own key — a debug-signed APK cannot be updated in place to a differently-signed one
- **Debug**: [Releases page](https://github.com/digivasserver-ai/pureshell/releases)

```bash
adb install -r pureshell-v1.3.0-rc1.apk
```

---

## Features

| Feature | Description |
|---------|-------------|
| **Apache-2.0** | Permissive license, no copyleft — legal approves |
| **No Root / No Proot** | Runs in app sandbox, stock Android, Play Store safe |
| **Real PTY/JNI** | Not a REPL — real `fork/exec/waitpid`, real pipes, real signals |
| **In-process SDK** | Kotlin/Java embedders call the frozen facade directly; the demo app's loopback HTTP API (not in the SDK) shows the same pattern for other runtimes |
| **Dual Shell Mode** | Bundled (Apache-2.0) OR system `/system/bin/sh` (mksh, POSIX) |
| **Evidence-Gated CI** | Every claim has a `wc -l -c` / `readelf -h` / `unzip -l` command |
| **Patent Grant (Apache §3)** | Perpetual, worldwide, royalty-free patent license |
| **Honest Conformance** | 18/18 harness + 24/24 differential vs dash (arm64-v8a verified on-device; other ABIs build-verified only); bundled supports `case`/heredoc/functions — remaining gaps: job control, trap≠EXIT, no `read` builtin; use system mode for full POSIX |

---

## Architecture

```mermaid
flowchart TD
    subgraph App[Android App Process]
        direction TB
        UI["📱 Kotlin UI\nTerminalView · Dashboard · Settings"]
        Session["🔄 ShellSession\nPTY Owner · Lifecycle"]
        JNI["🔗 JNI Bridge\nptyjni.c"]
        API["🌐 HTTP API Server\nSyncService · Port 8795"]
    end

    subgraph Native[Native Layer]
        direction TB
        PTY["🖥️ PTY Master/Slave\nopenpty · fork/exec"]
        Shell[("🐚 Native Shell\nshell.c (bundled) OR\n/system/bin/sh (system)")]
    end

    subgraph External[External Access]
        direction TB
        SDK["📦 PureShell SDK\nrun · runStreaming · openSession"]
        HTTP["🔌 Local HTTP API\nBearer Token Auth"]
        UDS["🔒 Unix Domain Socket\n@pureshell.sock (abstract)"]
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
| **Bundled** | `shell.c` (2197 lines, Apache-2.0) | Full control, no GPL, default |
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

**SDK API (what embedders call):** `PureShell.init(context)`, `PureShell.run(command, shellMode)`,
`PureShell.runStreaming(...)`, `PureShell.runScript(...)`, `PureShell.openSession(...)` —
see `pureshell-sdk/api.txt` for the frozen surface. The SDK ships **no HTTP server**.

**Demo app HTTP API (not part of the SDK):** the `:app` deepsync demo service exposes the
loopback HTTP API below. It is the lab/demo app's surface, documented here because the
signed APK includes it — embedders evaluating the SDK can ignore this section.

### Base URL (demo app)
```
http://localhost:8795
```
Default port **8795** (configurable in settings)

### Authentication (demo app)
All endpoints require Bearer token:
```http
Authorization: Bearer <token>
```
The secret is generated fresh on every server start (per-run, 32 bytes) and persisted to
app-private `SharedPreferences` so Settings can show the current run's value. Header auth
only — query-string tokens are not accepted. See `docs/security.md` for the full model.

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
# Verify shell.c source (native sources live in app/src/main/c; built artifacts in the SDK)
wc -l -c app/src/main/c/shell.c
# 2563 lines / 92,534 bytes

# Verify binary
wc -c pureshell-sdk/src/main/assets/bin/sh
# 62,328 bytes

# Verify ELF
readelf -h pureshell-sdk/src/main/assets/bin/sh
# ELF64, AArch64, DYN, entry 0x2810, interpreter /system/bin/linker64

# Verify APK contents
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# 10 artifacts: 4× libptyjni.so + 1× libpejni.so + 5× sh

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
- No Internet permission required by the SDK (in-process PTY/JNI, no HTTP
  server); the demo app declares `INTERNET` for its loopback HTTP service
- No root, no proot, no special permissions

---

## Documentation

| Document | Description |
|----------|-------------|
| [Getting Started](docs/getting-started.md) | Install, verify, run |
| [Architecture](docs/architecture.md) | PTY/JNI, shell modes, API |
| [API Reference](docs/api.md) | Full endpoint docs |
| [Compliance](docs/compliance.md) | License, GPL-free proof, provenance |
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

Apache License 2.0 — see [LICENSE](LICENSE). Redistributors must include
the [NOTICE](NOTICE) file (Apache-2.0 §4(d)) in any redistribution.

**Patent Rights:** Patent applications for PureShell are in preparation by Digivas Connect (not yet filed; no application number exists). The Apache-2.0 license includes an explicit patent grant (Section 3), providing users a perpetual, worldwide, royalty-free patent license.

**How it was built:** with AI assistance and human-directed verification — every measurement claim above is gated by `tools/verify_measurements.sh`, and where a claim and the artifact disagreed, the claim was corrected (see `provenance/PROVENANCE-SHELL.md` for the signed author declaration).

---

## Links

- [GitHub Repository](https://github.com/digivasserver-ai/pureshell)
- [Releases](https://github.com/digivasserver-ai/pureshell/releases)
- [Issues](https://github.com/digivasserver-ai/pureshell/issues)
- [Email](mailto:hello@digivas.io)

---

*PureShell — Shell as a Capability for Android. Apache-2.0. No Root. No GPL. Just works.*