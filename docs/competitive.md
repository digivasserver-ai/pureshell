---
layout: default
title: Competitive Positioning — PureShell
---

# Competitive Positioning

## The Market Map

```
                        ┌─────────────────────────────────────┐
                        │        EMBEDDABLE SHELL SDK         │
                        │        (PureShell's category)       │
                        └─────────────────────────────────────┘
                                       ▲
                    ┌──────────────────┼──────────────────┐
                    ▼                  ▼                  ▼
           ┌─────────────┐    ┌─────────────────┐  ┌─────────────┐
           │  Termux:API │    │   aShellYou     │  │   Custom    │
           │  (GPLv3)    │    │  (closed, paid) │  │   JNI +     │
           │  App-dep.   │    │  No HTTP API    │  │   /system/  │
           └─────────────┘    └─────────────────┘  │   bin/sh    │
                                                   └─────────────┘
```

## Head-to-Head

| Dimension | **PureShell** | Termux:API | aShellYou | Custom JNI |
|-----------|---------------|------------|-----------|------------|
| **License** | Apache-2.0 | GPLv3 (copyleft) | Proprietary | Your problem |
| **Embeddable** | ✅ AAR + API | ❌ Requires Termux app | ✅ SDK but paid | ✅ DIY |
| **Embeddable API** | ✅ In-process SDK facade (+ demo-app loopback HTTP, not in SDK) | ✅ Local socket via Termux app | ❌ | Manual |
| **No root** | ✅ | ✅ | ✅ | ✅ (if careful) |
| **No proot** | ✅ | ❌ (proot for Linux) | ✅ | ✅ |
| **PTY/JNI** | ✅ Real PTY | ✅ Via Termux | ✅ | Manual |
| **Bundled shell** | ✅ 2197-line Apache | ❌ BusyBox (GPL) | ❌ | Your build |
| **System shell** | ✅ `/system/bin/sh` | ✅ | ✅ | Manual |
| **Verifiable artifacts** | ✅ Every claim | ❌ | ❌ | ❌ |
| **Evidence-gated commits** | ✅ CI gate | ❌ | ❌ | ❌ |
| **Patent declaration** | ✅ Apache-2.0 §3 | ❌ | ❌ | ❌ |
| **Conformance transparency** | ✅ 18/18 harness published | ❌ | ❌ | ❌ |
| **Play Store safe** | ✅ No GPL, no root | ⚠️ GPL in dep | ✅ | ✅ |

## Why PureShell Wins

### 1. The License Trap Is Real

> **Termux is GPLv3.** Any app that bundles or depends on Termux:API inherits copyleft. Enterprise legal blocks this.

PureShell is **Apache-2.0** — permissive, commercial-friendly, includes patent grant. Legal approves.

### 2. The "No Root" Promise Actually Means No Root

- Termux needs proot for Linux userland (slow, breaks on Android 14+)
- aShellYou is closed-source, paid, no HTTP API
- Custom JNI is 6-12 months of R&D you don't need

PureShell: **APK-only, stock Android, API 26+, zero native deps beyond libc.**

### 3. Evidence-Gated Development = Trust at Scale

Every measurement claim has a verification command. Every commit passes `verify_measurements.sh`. Docs drift is caught by CI.

| Competitor | Measurement Verification | Doc Drift Detection |
|------------|--------------------------|---------------------|
| PureShell | ✅ `wc -l -c`, `readelf -h`, `unzip -l` | ✅ Automated |
| Termux | ❌ Binary only | ❌ |
| aShellYou | ❌ Closed source | ❌ |
| Custom | Your problem | Your problem |

### 4. The Patent Strategy Is a Feature, Not a Threat

- **Apache-2.0 Section 3** grants users a perpetual, worldwide, royalty-free patent license
- **Defensive pool**: If you sue PureShell users, your license terminates
- **Prior art established**: Published measurements + provenance = hard to patent around

Competitors have **no patent strategy** or **aggressive patent portfolios** (Termux is GPL, no patent grant).

### 5. Conformance Transparency = Honest Expectations

We publish the bundled shell's score on our 18-case harness: **18/18**. That is not a POSIX certification claim (no job control) and switchable system-shell mode remains the full-POSIX path. A 24-case differential battery vs dash also passes 24/24 (arm64-v8a).

No competitor publishes their conformance gaps.

## Target Segments & Win Themes

| Segment | Pain | PureShell Win |
|---------|------|---------------|
| **MDM/EMM Vendors** | Script push is rigid; remote debug needs ADB | Push scripts, not configs. Diagnose via API. |
| **Enterprise App Builders** | Need shell for automation; legal blocks GPL | Apache-2.0. Embed in 5 min. |
| **Automation Platforms** | "If this then that" limited to app intents | Full shell power in-process via the SDK |
| **IoT/Edge Gateway Makers** | Need local scripting on device | `mosquitto_pub`, `curl`, `sqlite3` in-app |
| **Dev Tool Makers** | Want pocket IDE with real shell | PTY + API = real terminal, not REPL |
| **AI Agent Platforms** | LLMs can only suggest, not execute | Local API = AI becomes operator |

## The "SQLite for Shell" Pitch

> "SQLite gave every app a database. WebView gave every app a browser. PureShell gives every app a shell."

- **Zero-config**: One Gradle line, `PureShell.init(context)`
- **Language-agnostic**: Kotlin, Java, Flutter, React Native, WebView all call HTTP
- **Auditable**: 2197 lines shell, ~400 lines JNI, zero androidx
- **Defensible**: Apache-2.0 + patent grant = legal safe

## Objection Handling

| Objection | Response |
|-----------|----------|
| "Tiny shell can't be real POSIX" | It passes all 18 harness cases (quoting, vars, sequencing, pipes, redirection, substitution, arithmetic) and is still not a full POSIX shell — use `/system/bin/sh` (mksh) mode for that. Bundled is for control + no GPL. |
| "No application filed yet" | Correct. Applications *in preparation*. Apache-2.0 §3 grant applies regardless. Prior art published. Filing is a separate step. |
| "Why not just use Termux?" | Termux = GPLv3 + separate app dependency + proot. PureShell = Apache-2.0 + embeddable AAR + native PTY. |
| "Too early for production" | Tagged, measured, runtime-verified on device. Open items documented (Ctrl-D, UTF-8). Not hidden. |
| "What about x86/armeabi-v7a?" | Universal APK with 4 ABIs built and size-verified. Emulator testing pending on this ARM lab. |

## The Moat Summary

```
┌─────────────────────────────────────────────────────────────────┐
│  PURESHELL MOAT = LICENSE × EVIDENCE × PATENT × API             │
├─────────────────────────────────────────────────────────────────┤
│  Apache-2.0          →  Legal green light for enterprise        │
│  Evidence-gated CI   →  Trust without audit burden              │
│  Patent grant (Apache) →  Defensive IP, not offensive           │
│  Embeddable SDK      →  In-process, language-agnostic pattern     │
│  Verifiable artifacts →  Every claim checkable in 30 seconds    │
│  Honest conformance  →  No surprise gaps in production          │
└─────────────────────────────────────────────────────────────────┘
```

## Next Competitive Moves

1. **Publish AAR to Maven Central** — removes "build from source" friction
2. **Sample apps** — 3 apps demonstrating MDM, Automation, AI Agent use cases
3. **Conformance roadmap** — the 18-case harness passes 18/18 and the 24-case differential battery vs dash passes 24/24 (arm64-v8a); remaining POSIX gaps beyond the battery are job control, trap signals other than EXIT, and a read builtin. Differential battery: `conformance/differential.py`
4. **Enterprise eval kit** — pre-built APK + API docs + legal FAQ for procurement
5. **Partner outreach** — target MDM vendors, automation platforms, AI agent frameworks

---

*Last updated: 2026-12-13 | Based on current repo HEAD (measurements verified by `tools/verify_measurements.sh`)*
EOF