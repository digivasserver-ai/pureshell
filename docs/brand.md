---
layout: default
title: Brand & Vision — PureShell
---

# Brand & Vision

## The Core Insight

> **PureShell isn't a terminal app. It's a shell capability you embed.**

Just as SQLite gave apps "database as a capability" and WebView gave apps "browser as a capability," PureShell gives apps **"shell as a capability."**

## The Brand Position

| Old Mental Model | PureShell Mental Model |
|------------------|------------------------|
| "Another terminal app" | "Shell capability for your app" |
| "GPL alternative to Termux" | "Apache-2.0 shell SDK for Android" |
| "Run Linux on Android" | "Add programmable automation to your app" |
| User-facing tool | **Developer-facing primitive** |

**Tagline:** *Shell as a Capability for Android*

## How This Changes App Production

### 1. Features Become Scriptable, Not Hardcoded

| Before (Hardcoded) | After (Scriptable) |
|--------------------|---------------------|
| Button → hardcoded action | Button → runs user script |
| Settings menu → fixed options | Settings → user-defined workflows |
| Export feature → fixed formats | Export → user-defined transform |
| Backup → fixed schedule | Backup → user cron expressions |
| Debug menu → fixed logs | Debug → interactive shell session |

**Example:** A photo app exposes `process(image, script)` — users write their own filters, batch operations, exports.

### 2. AI Assistants Get Real Agency

| Without PureShell | With PureShell |
|-------------------|----------------|
| AI suggests steps | AI **executes** steps |
| "Here's how to batch rename" | "Done. Renamed 500 files." |
| "Here's a script to run" | "Running it now. Output captured." |
| User copies/pastes | AI drives app via local API |

**The AI becomes an operator, not just an advisor.**

### 3. Enterprise/MDM Gets Native Automation

| Current MDM | PureShell-Enabled MDM |
|-------------|----------------------|
| Push APK configs | Push **scripts** |
| Fixed policies | **Dynamic policies** (scripts that adapt) |
| Remote wipe only | **Remote diagnose & repair** |
| "Is device compliant?" | "Run compliance script, return JSON" |

### 4. Developer Tools Become Native Features

| Standalone Tool | Embedded Capability |
|-----------------|---------------------|
| ADB for debugging | In-app `shell` command |
| Logcat viewer | `logcat \| grep` in-app |
| File manager | `ls`, `cp`, `mv`, `rsync` via API |
| Network tools | `curl`, `ping`, `netstat` in-app |
| Database browser | `sqlite3` queries in-app |

### 5. New App Categories Emerge

| Category | Example |
|----------|---------|
| **Automation Apps** | "If this, then that" but with full shell power |
| **Network Admin Apps** | SSH, tunneling, packet capture via local shell |
| **Dev Environment Apps** | Pocket IDE with real shell, not toy REPL |
| **Diagnostics Apps** | "Run health check" → runs shell script, returns JSON |
| **Learning Apps** | "Learn Bash" with real shell, not simulator |
| **IoT/Edge Apps** | Device talks to sensors via shell commands |
| **CI/CD Mobile** | Run build scripts on device |

## The API Surface (What Apps Actually Call)

```kotlin
// One dependency, one API. Blocking calls must run on a background thread.
// One-shot commands use pipes, so stdout and stderr stay separate.
val mainHandler = Handler(Looper.getMainLooper())
val result = PureShell.run("ls -la /sdcard/Download")
result.exitCode      // Int
result.stdout        // String
result.stderr        // String
result.durationMs    // Long

// Streaming returns StreamingResult, not ShellResult: stdout is delivered
// as lines and not retained; stderr keeps only its last 64 KiB.
val streaming = PureShell.runStreaming("rsync -av /src /dst") { line ->
    mainHandler.post { ui.updateProgress(line) }
}
streaming.exitCode
streaming.durationMs
streaming.stderrTail
streaming.stderrTruncated

// Interactive PTY session. The listener is registered before spawn, so
// immediately emitted output is not lost. Chunks are raw ByteArray values
// delivered on the reader thread.
val session = PureShell.openSession { chunk ->
    mainHandler.post { ui.render(chunk) }
}
session.write("vim config.json\n")
session.close()

// Script execution with a timeout. On timeout the exit code is 124 and
// stderr ends with: [pureshell: timed out after 30000ms; exit 124]
// A legitimate child exit code of 124 is distinguishable only by that marker.
// Descendant termination is best-effort; detached descendants may escape.
// Per-child memory caps are not currently enforced.
PureShell.runScript("""
    #!/bin/sh
    for f in *.jpg; do
        convert "$f" -resize 50% "thumb_$f"
    done
""", timeoutMs = 30_000)
```

## The Brand Visual Language

```
┌─────────────────────────────────────┐
│  PureShell                          │
│  ████████  ██    ██  ███████        │
│  ██   ██  ██    ██  ██   ██        │
│  ████████  ██    ██  ███████        │
│  ██   ██    ██  ██   ██   ██        │
│  ██   ██    ██████   ███████        │
│                                     │
│  Shell as a Capability              │
│  Apache-2.0  ·  No Root  ·  Native  │
└─────────────────────────────────────┘
```

**Color palette:** Deep terminal green (`#00FF87`), charcoal (`#1A1A2E`), amber accent (`#FFB000`)

**Typography:** Monospace for code, clean sans for UI

## The Developer Promise

> **"Add a shell to your app in 5 minutes. Apache-2.0. No root. No GPL. Just works."**

```gradle
implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
```

```kotlin
// That's it. One line. PureShell initializes on first use.
PureShell.init(context)
```

## What This Enables (Concrete Scenarios)

| App Type | Before | With PureShell |
|----------|--------|----------------|
| **Photo Manager** | Fixed export formats | User writes `mogrify -resize 50% *.jpg` |
| **Log Viewer** | Fixed filters | User runs `grep -E "ERROR\|WARN" *.log` |
| **Backup App** | Fixed schedule | User writes `rsync -av --delete /src /dst` |
| **IoT Gateway** | Fixed protocol | User scripts `mosquitto_pub -t "sensor/1" -m "$(read_sensor)"` |
| **Kiosk Mode** | Fixed app | Kiosk runs user script on boot |
| **Test Automation** | External tool | App runs its own test scripts |

## The Strategic Moat

1. **Apache-2.0** → No GPL contamination, enterprises can embed
2. **No root / no proot** → Works on stock Android, passes Play Store review
3. **Local HTTP API** → Language-agnostic (Kotlin, Java, Flutter, React Native, WebView)
4. **Tiny** (~2197 lines shell, ~12KB JNI) → Minimal attack surface, auditable
5. **PTY-based** → Real shell semantics, not toy REPL
6. **Android-native** → Uses `/system/bin/linker64`, Bionic libc, SELinux-compatible
7. **Patent application in preparation** (not yet filed; no application number) — Apache-2.0 §3 patent grant (Digivas Connect)

## The Narrative Arc

> **Chapter 1:** "We built a shell." (Done)
>
> **Chapter 2:** "We proved it's clean, small, auditable." (Done — provenance, measurements, tags)
>
> **Chapter 3:** "We showed it runs." (Done — runtime validated)
>
> **Chapter 4:** "Apps embed it." (The market)
>
> **Chapter 5:** "Android apps become programmable." (The vision)

## The One-Liner for Investors/Partners

> **"PureShell is SQLite for shell: a tiny, embeddable, Apache-2.0 capability that gives any Android app a real, programmable shell with a local API. No root. No GPL. Just `implementation 'io.github.digivasserver-ai'`.**"

## Next Steps to Make This Real

| Phase | Goal |
|-------|------|
| **Runtime validation** | ✅ Done — `adb install` + API verified |
| **SDK packaging** | AAR + Maven Central + docs + sample app |
| **Demo apps** | 3-5 sample apps showing use cases |
| **Outreach** | Target: MDM vendors, automation platforms, enterprise app builders |
| **Community** | GitHub Discussions, Discord, contribution guide |

---

The brand isn't "a better terminal." The brand is **"your app just gained a shell."**
EOF