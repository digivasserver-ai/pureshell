---
layout: default
title: PureShell
description: "Shell as a Capability for Android — Apache-2.0, embeddable, no root, no GPL"
---

<div class="hero">
  <h1>PureShell</h1>
  <p class="tagline">Shell as a Capability for Android</p>
  <p class="subtitle">Apache-2.0 · No Root · No GPL · Embeddable</p>
  
  <div class="badges">
    <a href="https://github.com/digivasserver-ai/pureshell/releases">
      <img src="https://img.shields.io/github/v/release/digivasserver-ai/pureshell?include_prereleases&label=Latest%20Release" alt="Latest Release">
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/license-Apache--2.0-green" alt="License">
    </a>
    <a href="https://github.com/digivasserver-ai/pureshell/tags">
      <img src="https://img.shields.io/github/v/tag/digivasserver-ai/pureshell?label=Tag" alt="Tag">
    </a>
    <a href="https://github.com/digivasserver-ai/pureshell/actions/workflows/verify.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/digivasserver-ai/pureshell/verify.yml?label=Verification" alt="Verification">
    </a>
    <a href="https://github.com/digivasserver-ai/pureshell/blob/main/docs/patent.md">
      <img src="https://img.shields.io/badge/patent-in_preparation-lightgrey" alt="Patent">
    </a>
  </div>
</div>

## What is PureShell?

PureShell is **not a terminal app**. It's a **shell capability** you embed in your Android app.

| Termux (App) | PureShell (Capability) |
|--------------|------------------------|
| User-facing terminal | Developer-facing SDK component |
| Full Linux environment | Single PTY + API surface |
| GPLv3 (copyleft) | Apache-2.0 (embeddable) |
| "Run Linux on Android" | "Add shell to your Android app" |

## Why PureShell?

**The Problem:** Android apps need shell capabilities (automation, diagnostics, scripting). Termux is the only option — but it's GPLv3, forcing copyleft on your entire app.

**The Solution:** PureShell gives you a **real, auditable shell** with a **local HTTP API** — Apache-2.0 licensed, no root, no proot, no GPL. Evidence at the point of claim: [provenance](https://github.com/digivasserver-ai/pureshell/blob/main/provenance/PROVENANCE-SHELL.md) · [compliance](compliance.md) · [security](security.md) · [verification status](#verification-status-2026-12-19).

## Quick Start

```gradle
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

> **Release status:** `1.3.0-rc1` is a **release candidate** — a pre-release. The API may still change before a stable `1.3.0`; treat rc1 as evaluation-grade until then. Supported versions and policy: [SECURITY.md](https://github.com/digivasserver-ai/pureshell/blob/main/SECURITY.md#supported-versions).

```kotlin
// One line. PureShell initializes on first use.
PureShell.init(context)

// Run a command from a background thread (blocking APIs reject the main thread)
val result = PureShell.run("ls -la /sdcard/Download")

// Or use the HTTP API
val client = HttpClient()
val response = client.get("http://localhost:8795/health", 
    headers = mapOf("Authorization" to "Bearer $token"))
```

## Key Features

| Feature | Description |
|---------|-------------|
| **Apache-2.0** | Permissive license, no GPL contamination |
| **No Root** | Runs in app sandbox, no proot, no root |
| **PTY/JNI** | Real PTY, real shell semantics |
| **Local HTTP API** | Bearer token auth, REST endpoints |
| **Dual Mode** | Bundled Apache-2.0 shell or system `/system/bin/sh` |
| **Patent Strategy** | Applications in preparation (Digivas Connect), Apache-2.0 §3 grant |

## Verified Artifacts

| Artifact | Size | Verification |
|----------|------|--------------|
| `shell.c` | 2563 lines / 92,534 bytes | `wc -l -c` |
| `assets/bin/sh` | 62,328 bytes | ELF64 AArch64 PIE |
| `libptyjni.so` (arm64-v8a) | 12,208 bytes | PTY/JNI bridge |
| APK (release) | 859 KB | measured 2026-12-19 (858,827 B); `unzip -l` = no GPL; carries the batch-1 shell binaries — a release rebuild is a separate owner-gated step (provenance record) |

[View Verification Commands →](getting-started.md#verification)

## Verification status (2026-12-19)

| Evidence | State | Artifact |
|---|---|---|
| Shell conformance | 34/34 host harness (incl. 3 quote + 2 command-substitution syntax-error cases) · differential 29/29 vs dash | [conformance/](https://github.com/digivasserver-ai/pureshell/tree/main/conformance) |
| On-device | 14/14 batch-3 cmdsub suite + 11/11 batch-2 quote suite + 10/10 batch-1 trap suite on SM-S721B (Android 17) against the committed arm64 binary | [provenance record](https://github.com/digivasserver-ai/pureshell/blob/main/provenance/PROVENANCE-SHELL.md) |
| Build traceability | fingerprint-verified toolchain — pre-batch-2 source reproduces all four committed batch-1 binaries byte-identically (Phase-2 rebuild criterion, met for the bundled shell); re-confirmed per batch — pre-batch-3 source reproduces the batch-2 arm64 byte-identically. Independent third-party rebuild still outstanding | [PROVENANCE-SHELL.md](https://github.com/digivasserver-ai/pureshell/blob/main/provenance/PROVENANCE-SHELL.md) |
| Measurement gates | docs, binaries, APK inventory, hashes and entry points must agree in the same commit | [verify.yml](https://github.com/digivasserver-ai/pureshell/blob/main/.github/workflows/verify.yml) |
| Security | threat model, verified controls, named residual risks | [SECURITY.md](https://github.com/digivasserver-ai/pureshell/blob/main/SECURITY.md) · [security.md](security.md) |


## Documentation

- [Getting Started](getting-started.md) — Install, verify, run
- [Architecture](architecture.md) — PTY/JNI, shell modes, API
- [API Reference](api.md) — Endpoints, auth, examples
- [Compliance](compliance.md) — License, GPL-free proof, provenance
- [Brand](brand.md) — Vision, use cases, roadmap
- [Competitive Positioning](competitive.md) — Head-to-head vs Termux, aShellYou, custom JNI
- [Why PureShell](why-pureshell.md) — One-pager for evaluation/partnership
- [Patent](patent.md) — Patent applications in preparation (not filed), Apache-2.0 grant
- [Security](security.md) — Threat model, controls, residual risks

## License

Apache License 2.0 — see [LICENSE](../LICENSE)

**Patent Rights:** Patent applications for PureShell are in preparation by Digivas Connect (not yet filed; no application number exists). The Apache-2.0 license includes an explicit patent grant (Section 3), providing users a perpetual, worldwide, royalty-free patent license.

## Links

- [GitHub Repository](https://github.com/digivasserver-ai/pureshell)
- [Releases](https://github.com/digivasserver-ai/pureshell/releases)
- [Issues](https://github.com/digivasserver-ai/pureshell/issues)
- [Email](mailto:hello@digivas.io)
EOF