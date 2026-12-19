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
    <a href="https://github.com/digivasserver-ai/pureshell/releases/tag/v1.2.0-rc4">
      <img src="https://img.shields.io/badge/version-1.2.0--rc4-blue" alt="Version">
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/license-Apache--2.0-green" alt="License">
    </a>
    <a href="https://github.com/digivasserver-ai/pureshell/tree/v1.2.0-rc4">
      <img src="https://img.shields.io/badge/tag-v1.2.0--rc4-orange" alt="Tag">
    </a>
    <a href="https://github.com/digivasserver-ai/pureshell/actions">
      <img src="https://img.shields.io/badge/build-passing-brightgreen" alt="Build">
    </a>
    <a href="PATENT.md">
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

**The Solution:** PureShell gives you a **real, auditable shell** with a **local HTTP API** — Apache-2.0 licensed, no root, no proot, no GPL.

## Quick Start

```gradle
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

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
| **Dual Mode** | Bundled shell (2197 lines) or system `/system/bin/sh` |
| **Patent Strategy** | Applications in preparation (Digivas Connect), Apache-2.0 §3 grant |

## Verified Artifacts

| Artifact | Size | Verification |
|----------|------|--------------|
| `shell.c` | 2507 lines / 89,241 bytes | `wc -l -c` |
| `assets/bin/sh` | 61,536 bytes | ELF64 AArch64 PIE |
| `libptyjni.so` (arm64-v8a) | 12,208 bytes | PTY/JNI bridge |
| APK (signed release) | 830 KB | `unzip -l` = no GPL |

[View Verification Commands →](getting-started.md#verification)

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