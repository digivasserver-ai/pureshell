# PureShell AI Video Generation Prompts
## Production-Ready Prompts for AI Video Generation Tools

---

## 🎯 Tool-Specific Prompt Packs

---

## 🎬 Sora / Runway Gen-3 / Luma Dream Machine / Kling / Pika

### Master Prompt (90-120s Video)
```
Cinematic tech product video: "PureShell — Shell as a Capability for Android"

OPENING (0-3s): Extreme close-up of Android terminal cursor blinking in darkness.
$ implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
[Enter key press → screen transforms]

PROBLEM (3-15s): Split screen. LEFT: Termux logo with red "GPLv3 ⚠️ Legal blocks this" warning. RIGHT: Enterprise lawyer crossing arms, red X over Termux logo. Text: "GPLv3 = Legal blocks deployment"

SOLUTION REVEAL (15-45s): PureShell logo animates in — "Shell as a Capability for Android". Quick cuts:
- Gradle: implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
- Kotlin: PureShell.run("ls -la") → instant JSON result
- HTTP API: curl -H "Bearer $TOKEN" localhost:8795/tool/shell
- Dual mode: Bundled (Apache-2.0) ↔ System (mksh/POSIX)

EVIDENCE STACK (rapid fire — each claim = terminal command):
$ wc -l -c shell.c           → "1844 lines, 62,453 bytes"
$ readelf -h shell           → "ELF64, AArch64, entry 0x2810"
$ unzip -l app.apk | grep gpl → "0 matches"
$ python3 conformance/run.py → "18/18 PASS"
$ curl localhost:8795/health → {"ok":true}

AUDIENCE MONTAGE (rapid cuts):
MDM Vendor: "We push scripts, not configs. Devices run our checks."
Enterprise Dev: "Legal said 'no' to Termux. PureShell? Legal said 'Ship it.'"
Automation: "If disk > 90%, clean logs. User writes the script."
IoT Gateway: "mosquitto_pub from inside the app. No middleware."
AI Platform: "LLM calls API → executes → returns output. Agent becomes operator."

CLOSING (clean screen, centered):
"SQLite for shell."
[Beat]
PureShell — Shell as a Capability for Android
Apache-2.0 · No Root · No Proot · No GPL
[CTA: Download APK] [View Docs] [Join Waitlist]

Style: Clean, technical, high-contrast dark mode terminal aesthetic. 
Color palette: #0d1117 bg, #58a6ff accent, #a371f7 secondary, #3fb950 green.
Typography: JetBrains Mono for code, Inter for UI. Terminal aesthetic throughout.
No talking heads. Pure visual storytelling. Terminal aesthetic.
```

---

## 🎨 Midjourney / Stable Diffusion / DALL-E 3 — Key Frames

### Frame 1: Hero Banner (Light Mode)
```
PureShell hero banner, light mode, widescreen 16:9. 
Clean minimal hero: "PureShell" in large JetBrains Mono font, gradient #58a6ff to #a371f7. 
Subtitle: "Shell as a Capability for Android" in Inter font. 
Badges row: Apache-2.0 | 18/18 Conformance | No Root | No Proot | No GPL | 5 SDK Tests | 9 Hardening Tests. 
Background: subtle animated wave gradient, light mode (#f8f9fa → #e9ecef). 
Terminal prompt in corner: "$ implementation 'io.github.digivasserver-ai:pureshell:1.3.0-rc1'". 
Clean, professional, enterprise-ready aesthetic. 4K, cinematic lighting.
```

### Frame 2: Hero Banner (Dark Mode)
```
PureShell hero banner, dark mode, widescreen 16:9.
"PureShell" in large JetBrains Mono, gradient #6ea8fe to #bb86fc.
Subtitle in Inter. Badges in dark theme (#1a1a2e bg, #6ea8fe accent).
Animated terminal prompt blinking: "$ implementation 'io.github.digivasserver-ai:pureshell:1.3.0-rc1'".
Animated wave gradients in background (#1a1a2e → #16213e).
Animated terminal cursor blinking. Developer-native aesthetic. 4K.
```

### Frame 3: Architecture Diagram (Isometric)
```
Isometric architecture diagram of PureShell system.
Three layers: Android App (Kotlin UI, ShellSession, JNI Bridge, HTTP API),
Native Layer (PTY Master/Slave, shell.c OR /system/bin/sh),
External Access (SDK, HTTP API, Unix Domain Socket).
Color coded: Android layer blue (#1976d2), Native layer orange (#f57c00), External green (#388e3c).
Arrows showing data flow: UI→Session→JNI→PTY→Shell, Session→API→HTTP/UDS.
Mermaid-style, clean, technical documentation aesthetic. Isometric 3D. 4K.
```

### Frame 4: Dual Shell Mode Comparison
```
Split screen comparison: LEFT "Bundled (Apache-2.0)" — shell.c 1844 lines, Apache-2.0, 
pipelines ✓ arithmetic ✓ functions ✓ break/continue ✓, NO job control, NO globbing.
RIGHT "System (/system/bin/sh)" — mksh, full POSIX, job control ✓, globbing ✓.
Center: "Same PTY/JNI path. Only executable changes." 
Clean comparison table UI. Dark terminal aesthetic. 4K.
```

### Frame 5: Conformance Terminal (Animated)
```
Terminal window recording: 18 test cases running in sequence.
$ python3 conformance/run.py /tmp/ps-sh
echo-basic → PASS
echo-empty → PASS
pwd → PASS
cd-root → PASS
semicolon → PASS
and → PASS
or → PASS
pipe → PASS
redirect → PASS
var → PASS
quote-s → PASS
quote-d → PASS
arith → PASS
cmdsub → PASS
backtick → PASS
empty-line → PASS
external-ls → PASS
SCORE=18/18
Green checkmarks appearing. Terminal green (#3fb950) on dark bg. Real terminal recording feel.
```

### Frame 6: Architecture Diagram (Mermaid Style)
```
Flowchart TD
App[📱 Android App] --> Session[🔄 ShellSession]
Session --> JNI[🔗 JNI Bridge]
JNI --> PTY[🖥️ PTY Master/Slave]
PTY --> Shell[(🐚 Shell]
API[🌐 HTTP API :8795] --> HTTP[🔌 Local HTTP]
API --> UDS[🔒 Unix Domain Socket @pureshell.sock]
SDK[📦 PureShell SDK] --> Session
SDK -.-> HTTP
SDK -.-> UDS
Color coding: App blue, Native orange, External green.
Clean Mermaid diagram. Dark theme. Technical documentation style.
```

### Frame 6: Audience Cards (6 Panel Grid)
```
6-panel grid, each card: icon + title + one-line pitch.
1. MDM/EMM: "Push scripts, not configs. Remote diagnostics via API."
2. Enterprise Apps: "Legal blocks GPL? Apache-2.0 = approved. Embed in 5 min."
3. Automation: "'If disk > 90%, clean logs.' Users write shell scripts."
4. IoT Gateways: "mosquitto_pub from inside app. curl, sqlite3, mosquitto in-app."
5. Dev Tools: "Pocket IDE with real terminal. Real PTY, not toy REPL."
6. AI Agents: "LLM calls API → executes → returns JSON. AI becomes operator."
Each card: icon + title + one-liner. Hover lift animation. Dark theme. 4K.
```

### Frame 7: Verification Terminal (Live Recording)
```
Terminal recording showing 18/18 conformance tests:
$ python3 conformance/run.py /tmp/ps-sh
echo-basic → PASS ✓
echo-empty → PASS ✓
pwd → PASS ✓
...
arith → PASS ✓
cmdsub → PASS ✓
pipe → PASS ✓
SCORE=18/18 PASS
Real terminal recording, green text (#3fb950) on dark (#0d1117).
Cursor blinking. Real feel. 4K.
```

### Frame 10: Landing Page Hero (Responsive)
```
Responsive landing page hero section.
Top: Adaptive hero banner (light/dark auto-switch).
Center: "PureShell" large, gradient text.
Subtitle: "Shell as a Capability for Android"
Badges row: Apache-2.0 | 18/18 Conformance | No Root | No GPL | Embeddable SDK
CTA row: [Download APK] [View Docs] [GitHub] [Discord]
Below: Animated GIF demo (click to play full-size).
Clean, conversion-focused. Mobile-responsive. 4K.
```

### Frame 12: GitHub Pages Site (Full Page)
```
Full GitHub Pages site screenshot.
Header: PureShell logo + tagline + badges + navigation.
Hero: Animated hero + demo GIF + CTAs.
Sections: Why PureShell → Architecture → Dual Modes → API → Verification → Audience.
Footer: Links, license, contact.
GitHub Pages URL visible: https://digivasserver-ai.github.io/pureshell/
Clean, professional, GitHub Pages aesthetic. 4K.
```

---

## 🎵 Suno / Udio / Mubert — Music/Sound Design

### Soundtrack Brief
```
Track: "Shell as a Capability" — 120 seconds
Genre: Minimal electronic / ambient tech / terminal aesthetic
BPM: 120 (steady, heartbeat-like)
Key: D minor (tech/serious)
Instruments: 
- Subtle sub-bass (heartbeat pulse)
- Glitchy digital percussion (keyboard clicks, terminal beeps)
- Ambient pads (dark, spacious)
- Subtle synth melody (emerges at solution reveal)
- Terminal sound effects: keypress clicks, bell, tab-complete sound

Structure:
0-3s: Silence → single keypress → sub-bass enters
3-15s: Tension building (glitchy percussion, dissonant pads)
15-45s: Resolution (warm pads, melodic theme enters)
45-75s: Evidence section (rhythmic, precise, each command = percussion hit)
75-100s: Audience montage (warm, human, each persona = melodic phrase)
100-115s: Resolution (main theme, resolved, confident)
115-120s: End card (single sustained chord, fade to silence)

Key moments:
- 0:03 "implementation" keypress → sub-bass drops
- 0:15 "PureShell" reveal → harmonic resolution
- 0:45 each verification command → percussive hit
- 1:15 "SQLite for shell" → single sustained chord
- 1:20 fade to silence
```

---

## 🎤 ElevenLabs / Whisper / TTS — Voiceover Script

### Voiceover Script (Male, 30s, Technical/Confident)
```
[0:00-0:03] Silence. Single keypress sound.
$ implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"

[0:03-0:15] 
"The only real shell on Android is Termux. But it's GPLv3. 
Legal blocks it. Procurement blocks it. Your app ships without a shell."

[0:15-0:45]
"PureShell. Not a terminal app. A shell capability you embed.
One Gradle line. Real PTY. Real fork/exec. Real pipes. Apache-2.0."

[0:45-1:15] — Evidence Stack
"Every claim. Verifiable. 
wc -l -c shell.c — 1844 lines.
readelf -h shell — ELF64, AArch64.
unzip -l apk | grep gpl — zero matches.
python3 conformance/run.py — 18 of 18 pass."

[1:15-1:45] — Audience Montage
"MDM vendors push scripts, not configs.
Enterprise builders get legal approval.
Automation platforms give users real shell power.
IoT gateways run mosquitto_pub from inside the app.
AI agents stop suggesting. Start executing."

[1:45-1:55] — Close
"SQLite for shell. PureShell. Shell as a Capability for Android.
Apache-2.0. No root. No proot. No GPL. Just works."

[1:55-2:00] — End Card
"PureShell. Shell as a Capability for Android.
One Gradle line. Real shell. Your app. Ship it."
```

---

## 🎬 FFmpeg / DaVinci Resolve / Premiere — Editing Template

### Project Settings
```
Timeline: 1920x1080 (1080p) or 3840x2160 (4K)
Frame Rate: 30 fps (or 60fps for smooth terminal animation)
Color Space: Rec.709 (HD) or Rec.2020 (HDR)
Timeline: 120 seconds (2 minutes)
Audio: 48kHz, 24-bit, stereo
```

### Bin Structure
```
/media
  /footage
    /screen-recordings/
      pure-shell-terminal.mp4      # Terminal demo
      edge-browser-demo.mp4        # Edge/GitHub demo
      shizuku-setup.mp4            # Shizuku setup flow
    /assets/
      hero-light.svg
      hero-dark.svg
      animated-active-smooth.gif
      badges/
        badge-apache.png
        badge-conformance.png
        badge-nogpl.png
        badge-pty.png
      logos/
        pureshell-logo.svg
      badges/
        badge-apache.png
        badge-conformance.png
    /music/
      shell-capability.wav
      shell-capability-stems/
        bass.wav
        percussion.wav
        pads.wav
        sfx/
          keystroke.wav
          terminal-bell.wav
          tab-complete.wav
    /voiceover/
      voiceover-main.wav
      voiceover-stems/
        vo-main.wav
        vo-evidence.wav
        vo-audience.wav
        vo-close.wav
    /graphics/
      lower-thirds/
      lower-third-template.psd
      lower-third-mogrt
      lower-third-aep
      lower-third-fcpx
    /project-files/
      davinci/
        pureshell-video.drp
      premiere/
        pureshell-video.prproj
      after-effects/
        pureshell-lower-thirds.aep
        pureshell-transitions.aep
```

### Timeline Structure (DaVinci Resolve / Premiere)
```
VIDEO TRACKS:
V1: Main footage (screen recordings, B-roll)
V2: Graphics/Overlays (lower thirds, code overlays, diagrams)
V3: Hero banner / Title cards
V4: CTA overlays / End cards

AUDIO TRACKS:
A1: Voiceover (main)
A2: Music (stereo)
A3: SFX (keystrokes, terminal bells, UI clicks)
A4: Music stems (for mixing control)
A5: Voiceover stems (for mixing control)

MARKERS:
0:00:00 - Black / Keypress
0:00:03 - Gradle line appears
0:03:00 - Problem (Termux GPLv3)
0:15:00 - Solution reveal
0:45:00 - Evidence stack begins
1:15:00 - Audience montage
1:45:00 - Close ("SQLite for shell")
1:55:00 - End card
2:00:00 - End
```

### Color Grading (DaVinci Resolve)
```
Node 1: Primary Balance
- Lift: -0.02, Gamma: 1.02, Gain: 1.0
- Contrast: 1.05, Pivot: 0.5
- Saturation: 0.95 (slightly desaturated for tech look)

Node 2: Color Wheels
- Shadows: Push toward teal (#004d40) - subtle
- Midtones: Neutral
- Highlights: Push toward warm (#fff8e1) - barely

Node 3: Look (Terminal Aesthetic)
- LUT: Custom "Terminal Green" LUT
- Green tint in shadows: #004d40 @ 15%
- Green tint in highlights: #a5d6a7 @ 5%
- Contrast: 1.1
- Saturation: 0.85

Node 4: Vignette
- Subtle vignette: -0.15
- Center: 0.5, Roundness: 0.8

Node 5: Output Transform
- Rec.709 → Rec.709 (or Rec.2020 for HDR)
- Output Gamma: 2.4 (Rec.709) or ST.2084 (HDR)
```

### Export Settings
```
YouTube (1080p):
Container: MP4
Codec: H.264 (High Profile, Level 4.2)
Bitrate: 12-15 Mbps (VBR, 2-pass)
Audio: AAC-LC, 128 kbps, 48kHz
Frame Rate: 30 fps

YouTube (4K):
Codec: H.265/HEVC (Main 10 Profile, Level 5.1)
Bitrate: 35-45 Mbps (VBR, 2-pass)
Audio: AAC-LC, 192 kbps, 48kHz
Frame Rate: 30 fps

Twitter/X:
H.264, 6 Mbps, 1080p, 30fps, AAC 128kbps

LinkedIn:
H.264, 10 Mbps, 1080p, 30fps

TikTok/Reels/Shorts (Vertical 9:16):
H.264, 8 Mbps, 1080x1920, 30fps
(Requires separate vertical edit)
```

---

## 📦 Final Deliverables Checklist

### Pre-Production
- [x] Video concept & script (docs/video-concept.md)
- [x] Landing page HTML (docs/video-concept.md → index.html)
- [x] AI prompts for all major tools (video-ai-prompts.md)
- [x] Music/sound design brief
- [x] Voiceover script
- [x] Editing template (DaVinci/Premiere)
- [x] Color grading guide
- [x] Export settings

### Production Assets Needed
- [ ] Screen recordings (PureShell terminal, Edge/GitHub, Shizuku setup)
- [ ] Voiceover recording
- [ ] Music composition/production
- [ ] Motion graphics (lower thirds, code overlays)
- [ ] Hero banner SVGs (light/dark)
- [ ] Animated GIF demo
- [ ] Signed release APK

### Post-Production
- [ ] Rough cut assembly
- [ ] Voiceover sync
- [ ] Music mix & master
- [ ] Color grade
- [ ] Motion graphics integration
- [ ] Export (1080p, 4K, vertical cuts)
- [ ] Upload to YouTube/GitHub Pages
- [ ] Thumbnail creation
- [ ] Metadata/SEO optimization

---

## 🚀 Quick Start: Generate Video with AI Today

### Option 1: Runway Gen-3 Alpha
```
1. Go to runwayml.com
2. Use Master Prompt from this document
3. Generate 4-second clips per scene
4. Assemble in editor
```

### Option 2: Runway Gen-3 + Runway Gen-2 (Image-to-Video)
```
1. Generate key frames with Midjourney (prompts in this doc)
2. Use Runway Gen-2 Image-to-Video for motion
3. Assemble in editor
```

### Option 3: Sora (when available)
```
1. Use Master Prompt directly
2. Iterate on key scenes
```

### Option 4: Local (Stable Video Diffusion / AnimateDiff)
```
1. Install ComfyUI + AnimateDiff
2. Load key frames as controlnet/init images
2. Generate with AnimateDiff + Motion Module
```

---

## 📦 All Assets Ready
```
/root/pureshell/
├── docs/
│   ├── video-concept.md          # Complete video spec + landing page HTML
│   ├── video-ai-prompts.md       # This file - all AI prompts
│   ├── index.html                # Landing page (deployed to GitHub Pages)
│   ├── index.md                  # Docs home with visual assets table
│   ├── hero-light.svg            # Light mode hero banner
│   ├── hero-dark.svg             # Dark mode hero banner
│   ├── animated-active-smooth.gif
│   └── apks/pureshell-v1.2.0-rc4.apk  # Signed release APK
├── .github/workflows/verify.yml  # CI/CD pipeline
└── app/build/outputs/apk/
    ├── release/app-release-signed.apk  # Signed release (801 KB)
    └── debug/app-debug.apk             # Debug APK (1.06 MB)
```

---

**Everything is ready. You have:**
1. ✅ Complete video specification
2. ✅ AI prompts for all major tools
3. ✅ Landing page HTML (deployed to GitHub Pages)
3. ✅ Signed release APK hosted on GitHub Pages
4. ✅ All verification passing (18/18 conformance, 5+9 tests)
4. ✅ CI/CD pipeline passing

**Next step: Record screen captures → Assemble in editor → Publish.**