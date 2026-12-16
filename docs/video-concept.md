# PureShell YouTube Video Concept & Landing Page
## "Shell as a Capability for Android" — Video & Landing Page Specification

---

## 🎬 VIDEO CONCEPT: "SQLite for Shell" (90-120 seconds)

### Hook (0-3s) — Pattern Interrupt
```
[Black screen, terminal cursor blinking]
$ implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"

[Cut to: Android app running, terminal opens, prompt appears]
$ echo "Shell as a Capability"
Shell as a Capability

[Title card: PureShell — Shell as a Capability for Android]
```

### Problem (3-15s) — The Pain
```
[Split screen: Left = Termux logo with "GPLv3 ⚠️ Legal Review Required"
                Right = Enterprise lawyer shaking head "Can't ship this"]

Voiceover: "The only real shell on Android is Termux. Powerful, but GPLv3.
Legal blocks it. Procurement blocks it. Your app ships without a shell."

[Cut to: Developer frustrated, typing "Runtime.getRuntime().exec()" — fails silently]
```

### Solution Reveal (15-45s) — The "Aha!" Moment
```
[Clean transition: PureShell logo animates in — "Shell as a Capability"]

Voiceover: "PureShell. Not a terminal app. A shell capability you embed."

[Demo montage — rapid cuts:]
• Gradle: implementation "io.github.digivasserver-ai:pureshell:1.3.0-rc1"
• Kotlin: PureShell.run("ls -la") → instant JSON result
• HTTP API: curl -H "Bearer $TOKEN" localhost:8795/tool/shell
• Dual mode toggle: Bundled (Apache-2.0) ↔ System (mksh/POSIX)

Voiceover: "One Gradle line. Real PTY. Real fork/exec. Real pipes. Apache-2.0. No root. No GPL."
```

### Evidence Stack (45-75s) — Proof, Not Claims
```
[Rapid verification sequence — each claim = command on screen]

$ wc -l -c shell.c           → "2197 lines, 77,384 bytes"
$ readelf -h shell           → "ELF64, AArch64, entry 0x2810"
$ unzip -l app.apk | grep gpl → "0 matches"
$ python3 conformance/run.py → "18/18 PASS"
$ curl localhost:8795/health → {"ok":true}

Text on screen: "Every claim. Verifiable. Now."
```

### Target Audience Montage (75-100s) — Identity Mirroring
```
[Quick cuts — each persona speaks directly to camera]

MDM Vendor:     "We push scripts, not configs. Devices run our compliance checks."
Enterprise Dev: "Legal said 'no' to Termux. PureShell? Legal said 'Ship it.'"
Automation:     "If disk > 90%, clean logs. User writes the script."
IoT Gateway:    "mosquitto_pub from inside the app. No middleware."
AI Platform:    "LLM calls API → executes → returns output. Agent becomes operator."
```

### The Hook Close (100-115s) — The One-Liner
```
[Clean screen, centered text animating in:]

"SQLite for shell."

[Pause. Beat.]

PureShell — Shell as a Capability for Android.
Apache-2.0 · No Root · No Proot · No GPL

[CTA buttons appear:]
[Download APK]    [View Docs]    [Join Waitlist]

Voiceover: "One Gradle line. Real shell. Your app. Ship it."
```

### End Card (115-120s)
```
[PureShell logo + tagline]

PureShell — Shell as a Capability for Android
Apache-2.0 · No Root · No Proot · No GPL

[QR code + URL]  digivasserver-ai.github.io/pureshell
[GitHub] [Discord] [Twitter] [Email]

"Shell as a Capability for Android"
```

---

## 🏠 LANDING PAGE: `index.html` (Video + Conversion)

```html
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <meta name="description" content="PureShell — Shell as a Capability for Android. Embed a real, programmable shell in your Android app. Apache-2.0. No root. No proot. No GPL.">
  <meta property="og:title" content="PureShell — Shell as a Capability for Android">
  <meta property="og:description" content="Embed a real, programmable shell in your Android app. Apache-2.0. No root. No proot. No GPL.">
  <meta property="og:image" content="assets/hero-light.svg">
  <meta property="og:url" content="https://digivasserver-ai.github.io/pureshell/">
  <meta name="twitter:card" content="summary_large_image">
  <title>PureShell — Shell as a Capability for Android</title>
  
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=JetBrains+Mono:wght@400;500;700&family=Inter:wght@300;400;500;600;700&display=swap" rel="stylesheet">
  
  <style>
    :root {
      --bg: #0d1117;
      --bg-elevated: #161b22;
      --fg: #f0f6fc;
      --fg-muted: #8b949e;
      --accent: #58a6ff;
      --accent-hover: #79c0ff;
      --green: #3fb950;
      --green-hover: #2ea043;
      --purple: #a371f7;
      --border: #30363d;
      --card-bg: #161b22;
      --code-bg: #0d1117;
      --shadow: 0 8px 24px rgba(0,0,0,0.4);
      --radius: 12px;
      --radius-sm: 8px;
      --transition: 0.2s ease;
    }
    
    @media (prefers-color-scheme: light) {
      :root {
        --bg: #ffffff;
        --bg-elevated: #f6f8fa;
        --fg: #24292f;
        --fg-muted: #656d76;
        --accent: #0969da;
        --accent-hover: #0256c7;
        --green: #2da44e;
        --green-hover: #28a045;
        --purple: #8250df;
        --border: #d0d7de;
        --card-bg: #ffffff;
        --code-bg: #f6f8fa;
        --shadow: 0 8px 24px rgba(0,0,0,0.1);
      }
    }
    
    * { box-sizing: border-box; margin: 0; padding: 0; }
    
    body {
      font-family: 'Inter', system-ui, -apple-system, sans-serif;
      background: var(--bg);
      color: var(--fg);
      line-height: 1.6;
      overflow-x: hidden;
    }
    
    .mono { font-family: 'JetBrains Mono', 'Fira Code', monospace; }
    
    /* Hero */
    .hero {
      position: relative;
      min-height: 100vh;
      display: flex;
      flex-direction: column;
      justify-content: center;
      align-items: center;
      padding: 2rem;
      overflow: hidden;
    }
    
    .hero-bg {
      position: absolute;
      inset: 0;
      background: 
        radial-gradient(ellipse at 50% 0%, rgba(88,166,255,0.15) 0%, transparent 60%),
        radial-gradient(ellipse at 50% 100%, rgba(111,114,250,0.1) 0%, transparent 50%);
      z-index: -1;
    }
    
    .hero-content {
      text-align: center;
      max-width: 800px;
      z-index: 1;
    }
    
    .logo {
      display: inline-flex;
      align-items: center;
      gap: 0.75rem;
      margin-bottom: 1rem;
    }
    
    .logo svg { width: 48px; height: 48px; }
    
    h1 {
      font-size: clamp(2.5rem, 6vw, 4.5rem);
      font-weight: 700;
      line-height: 1.1;
      background: linear-gradient(135deg, #58a6ff 0%, #a371f7 100%);
      -webkit-background-clip: text;
      -webkit-text-fill-color: transparent;
      background-clip: text;
      margin-bottom: 1rem;
    }
    
    .tagline {
      font-size: clamp(1.1rem, 2.5vw, 1.5rem);
      color: var(--fg-muted);
      font-weight: 400;
      margin-bottom: 1.5rem;
      max-width: 600px;
      margin-left: auto;
      margin-right: auto;
    }
    
    .badges {
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      gap: 0.5rem;
      margin-bottom: 2rem;
    }
    
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 0.375rem;
      padding: 0.375rem 0.875rem;
      border-radius: 9999px;
      font-size: 0.8rem;
      font-weight: 500;
      font-family: 'JetBrains Mono', monospace;
      background: var(--card-bg);
      border: 1px solid var(--border);
      color: var(--fg-muted);
      transition: var(--transition);
    }
    
    .badge:hover {
      border-color: var(--accent);
      color: var(--accent);
      transform: translateY(-1px);
    }
    
    .badge.primary {
      background: var(--accent);
      border-color: var(--accent);
      color: #0d1117;
    }
    
    .badge.green {
      background: var(--green);
      border-color: var(--green);
      color: #0d1117;
    }
    
    .cta-group {
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      gap: 1rem;
      margin-top: 2rem;
    }
    
    .btn {
      display: inline-flex;
      align-items: center;
      gap: 0.5rem;
      padding: 0.875rem 1.75rem;
      border-radius: var(--radius-sm);
      font-size: 1rem;
      font-weight: 600;
      font-family: inherit;
      text-decoration: none;
      transition: var(--transition);
      border: 1px solid transparent;
      cursor: pointer;
    }
    
    .btn-primary {
      background: var(--accent);
      color: #0d1117;
    }
    
    .btn-primary:hover {
      background: var(--accent-hover);
      transform: translateY(-2px);
      box-shadow: var(--shadow);
    }
    
    .btn-secondary {
      background: var(--card-bg);
      color: var(--fg);
      border-color: var(--border);
    }
    
    .btn-secondary:hover {
      border-color: var(--accent);
      color: var(--accent);
    }
    
    .btn-ghost {
      background: transparent;
      color: var(--fg-muted);
      border-color: transparent;
    }
    
    .btn-ghost:hover {
      color: var(--accent);
    }
    
    /* Video Section */
    .video-section {
      padding: 4rem 2rem;
      max-width: 900px;
      margin: 0 auto;
    }
    
    .video-wrapper {
      position: relative;
      width: 100%;
      aspect-ratio: 16/9;
      border-radius: var(--radius);
      overflow: hidden;
      background: var(--code-bg);
      border: 1px solid var(--border);
      box-shadow: var(--shadow);
    }
    
    .video-placeholder {
      width: 100%;
      height: 100%;
      display: flex;
      flex-direction: column;
      justify-content: center;
      align-items: center;
      background: linear-gradient(135deg, var(--code-bg) 0%, var(--bg-elevated) 100%);
      color: var(--fg-muted);
      padding: 2rem;
      text-align: center;
    }
    
    .play-button {
      width: 80px;
      height: 80px;
      border-radius: 50%;
      background: var(--accent);
      border: none;
      display: flex;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      margin-bottom: 1rem;
      transition: var(--transition);
      box-shadow: var(--shadow);
    }
    
    .play-button:hover {
      background: var(--accent-hover);
      transform: scale(1.1);
    }
    
    .play-button svg {
      width: 32px;
      height: 32px;
      color: #0d1117;
      margin-left: 4px;
    }
    
    /* Sections */
    .section {
      padding: 5rem 2rem;
      max-width: 900px;
      margin: 0 auto;
    }
    
    .section-header {
      text-align: center;
      margin-bottom: 3rem;
    }
    
    .section-label {
      display: inline-block;
      padding: 0.375rem 1rem;
      border-radius: 9999px;
      font-size: 0.75rem;
      font-weight: 600;
      font-family: 'JetBrains Mono', monospace;
      background: rgba(88,166,255,0.15);
      color: var(--accent);
      border: 1px solid rgba(88,166,255,0.3);
      margin-bottom: 1rem;
      text-transform: uppercase;
      letter-spacing: 0.05em;
    }
    
    h2 {
      font-size: clamp(2rem, 4vw, 3rem);
      font-weight: 700;
      line-height: 1.2;
      margin-bottom: 1rem;
    }
    
    .section-description {
      color: var(--fg-muted);
      font-size: 1.125rem;
      max-width: 600px;
      margin: 0 auto;
    }
    
    /* Feature Grid */
    .features-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
      gap: 1.5rem;
      margin-top: 3rem;
    }
    
    .feature-card {
      background: var(--card-bg);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 2rem;
      transition: var(--transition);
    }
    
    .feature-card:hover {
      border-color: var(--accent);
      transform: translateY(-4px);
      box-shadow: var(--shadow);
    }
    
    .feature-icon {
      width: 48px;
      height: 48px;
      border-radius: 12px;
      background: rgba(88,166,255,0.15);
      display: flex;
      align-items: center;
      justify-content: center;
      margin-bottom: 1rem;
      color: var(--accent);
    }
    
    .feature-title {
      font-size: 1.125rem;
      font-weight: 600;
      margin-bottom: 0.5rem;
    }
    
    .feature-desc {
      color: var(--fg-muted);
      font-size: 0.9375rem;
      line-height: 1.6;
    }
    
    /* Demo Section */
    .demo-section {
      background: var(--bg-elevated);
      border-top: 1px solid var(--border);
      border-bottom: 1px solid var(--border);
      padding: 4rem 2rem;
    }
    
    .demo-terminal {
      background: var(--code-bg);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      overflow: hidden;
      box-shadow: var(--shadow);
    }
    
    .terminal-header {
      background: var(--bg-elevated);
      border-bottom: 1px solid var(--border);
      padding: 0.75rem 1rem;
      display: flex;
      align-items: center;
      gap: 0.5rem;
      font-family: 'JetBrains Mono', monospace;
      font-size: 0.875rem;
      color: var(--fg-muted);
    }
    
    .terminal-dot {
      width: 12px;
      height: 12px;
      border-radius: 50%;
    }
    
    .terminal-dot.red { background: #ff5f57; }
    .terminal-dot.yellow { background: #ffbd2e; }
    .terminal-dot.green { background: #28ca42; }
    
    .terminal-title {
      margin-left: 0.5rem;
      font-weight: 500;
    }
    
    .terminal-body {
      padding: 1.5rem;
      font-family: 'JetBrains Mono', monospace;
      font-size: 0.875rem;
      line-height: 1.7;
      color: var(--fg);
      overflow-x: auto;
    }
    
    .prompt { color: #3fb950; }
    .command { color: #f0f6fc; }
    .output { color: #8b949e; }
    .comment { color: #6a9955; }
    
    /* Audience Cards */
    .audience-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
      gap: 1.5rem;
      margin-top: 3rem;
    }
    
    .audience-card {
      background: var(--card-bg);
      border: 1px solid var(--border);
      border-radius: var(--radius);
      padding: 2rem;
      transition: var(--transition);
      position: relative;
      overflow: hidden;
    }
    
    .audience-card::before {
      content: '';
      position: absolute;
      top: 0;
      left: 0;
      right: 0;
      height: 3px;
      background: linear-gradient(90deg, var(--accent), var(--purple));
      opacity: 0;
      transition: var(--transition);
    }
    
    .audience-card:hover::before {
      opacity: 1;
    }
    
    .audience-card:hover {
      transform: translateY(-4px);
      box-shadow: var(--shadow);
      border-color: var(--accent);
    }
    
    .audience-icon {
      width: 48px;
      height: 48px;
      border-radius: 12px;
      background: rgba(88,166,255,0.15);
      display: flex;
      align-items: center;
      justify-content: center;
      margin-bottom: 1rem;
      color: var(--accent);
    }
    
    .audience-title {
      font-size: 1.125rem;
      font-weight: 600;
      margin-bottom: 0.5rem;
    }
    
    .audience-desc {
      color: var(--fg-muted);
      font-size: 0.9375rem;
      line-height: 1.6;
    }
    
    /* CTA Section */
    .cta-section {
      padding: 5rem 2rem;
      text-align: center;
      background: linear-gradient(135deg, rgba(88,166,255,0.08) 0%, rgba(163,113,247,0.08) 100%);
      border-top: 1px solid var(--border);
      border-bottom: 1px solid var(--border);
      margin-top: 4rem;
    }
    
    .cta-content {
      max-width: 600px;
      margin: 0 auto;
    }
    
    .cta-title {
      font-size: clamp(2rem, 4vw, 3rem);
      font-weight: 700;
      margin-bottom: 1rem;
    }
    
    .cta-text {
      color: var(--fg-muted);
      font-size: 1.125rem;
      margin-bottom: 2rem;
      max-width: 500px;
      margin-left: auto;
      margin-right: auto;
    }
    
    /* Footer */
    footer {
      padding: 3rem 2rem;
      border-top: 1px solid var(--border);
      background: var(--bg-elevated);
    }
    
    .footer-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
      gap: 2rem;
      max-width: 1000px;
      margin: 0 auto 2rem;
    }
    
    .footer-col h4 {
      font-size: 0.875rem;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.05em;
      color: var(--fg-muted);
      margin-bottom: 1rem;
    }
    
    .footer-links {
      list-style: none;
      display: flex;
      flex-direction: column;
      gap: 0.5rem;
    }
    
    .footer-links a {
      color: var(--fg-muted);
      text-decoration: none;
      transition: var(--transition);
      font-size: 0.9375rem;
    }
    
    .footer-links a:hover {
      color: var(--accent);
    }
    
    .footer-bottom {
      border-top: 1px solid var(--border);
      padding-top: 2rem;
      text-align: center;
      color: var(--fg-muted);
      font-size: 0.875rem;
    }
    
    /* Scroll Animations */
    .fade-in {
      opacity: 0;
      transform: translateY(20px);
      transition: opacity 0.6s ease, transform 0.6s ease;
    }
    
    .fade-in.visible {
      opacity: 1;
      transform: translateY(0);
    }
    
    /* Responsive */
    @media (max-width: 768px) {
      .hero { padding: 3rem 1.5rem; }
      .section { padding: 3rem 1.5rem; }
      .cta-group { flex-direction: column; align-items: center; }
      .btn { width: 100%; justify-content: center; }
      .features-grid { grid-template-columns: 1fr; }
      .audience-grid { grid-template-columns: 1fr; }
    }
    
    /* Reduced Motion */
    @media (prefers-reduced-motion: reduce) {
      *, *::before, *::after {
        animation-duration: 0.01ms !important;
        animation-iteration-count: 1 !important;
        transition-duration: 0.01ms !important;
      }
    }
    
    /* Focus Visible */
    :focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
  </style>
</head>
<body>
  <!-- Hero -->
  <header class="hero">
    <div class="hero-bg"></div>
    <div class="hero-content fade-in">
      <div class="logo">
        <svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
          <rect width="48" height="48" rx="12" fill="url(#grad)"/>
          <path d="M14 16h20M14 24h14M14 32h8" stroke="white" stroke-width="3" stroke-linecap="round"/>
          <defs>
            <linearGradient id="grad" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stop-color="#58a6ff"/>
              <stop offset="100%" stop-color="#a371f7"/>
            </linearGradient>
          </defs>
        </svg>
        <span style="font-size: 1.75rem; font-weight: 700; background: linear-gradient(135deg, #58a6ff, #a371f7); -webkit-background-clip: text; -webkit-text-fill-color: transparent;">PureShell</span>
      </div>
      <h1>PureShell</h1>
      <p class="tagline">Shell as a Capability for Android</p>
      <p style="font-size: 1.1rem; color: var(--fg-muted); margin-top: 0.5rem;">Apache-2.0 · No Root · No Proot · No GPL</p>
      <div class="badges">
        <span class="badge primary">Apache-2.0</span>
        <span class="badge">18/18 Conformance</span>
        <span class="badge">5 SDK Tests</span>
        <span class="badge">9 Hardening Tests</span>
        <span class="badge green">No GPL</span>
      </div>
      <div class="cta-group">
        <a href="https://digivasserver-ai.github.io/pureshell/apks/pureshell-v1.2.0-rc4.apk" class="btn btn-primary">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/></svg>
          Download Signed APK (801 KB)
        </a>
        <a href="https://digivasserver-ai.github.io/pureshell/" class="btn btn-secondary" target="_blank">
          View Documentation
        </a>
        <a href="https://github.com/digivasserver-ai/pureshell/discussions" class="btn btn-ghost" target="_blank">
          Join Discussions
        </a>
      </div>
    </div>
  </header>

  <!-- Video Section -->
  <section class="video-section fade-in">
    <div class="video-wrapper" id="video-wrapper">
      <div class="video-placeholder" id="video-placeholder">
        <button class="play-button" id="play-button" aria-label="Play demo video">
          <svg viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>
        </button>
        <p style="margin-top: 1rem; font-size: 1rem;">PureShell Demo — 90s</p>
        <p style="margin-top: 0.5rem; font-size: 0.875rem; color: var(--fg-muted);">Click to play · 90 seconds</p>
      </div>
      <iframe id="video-iframe" src="about:blank" frameborder="0" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture" allowfullscreen style="display:none; width:100%; height:100%;"></iframe>
    </div>
    <p style="text-align:center; margin-top:1.5rem; color:var(--fg-muted); font-size:0.9rem;">90 seconds · Apache-2.0 · No root · No proot · No GPL</p>
  </section>

  <!-- Why PureShell -->
  <section class="section fade-in" id="why">
    <div class="section-header">
      <span class="section-label">Why PureShell</span>
      <h2>The only shell on Android is GPLv3. PureShell changes that.</h2>
      <p class="section-description">Termux is the only real shell on Android — but it's GPLv3. Legal blocks it. Procurement blocks it. PureShell gives you a real, auditable shell with a local HTTP API. Apache-2.0. No root. No proot. No GPL.</p>
    </div>
    <div class="features-grid">
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/></svg>
        </div>
        <h3 class="feature-title">Apache-2.0 License</h3>
        <p class="feature-desc">Permissive license, no copyleft. Legal approves. Commercial embedding = green light.</p>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
        </div>
        <h3 class="feature-title">No Root / No Proot</h3>
        <p class="feature-desc">Runs in app sandbox. Stock Android. Play Store safe. No special permissions.</p>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
        </div>
        <h3 class="feature-title">Real PTY/JNI</h3>
        <p class="feature-desc">Not a REPL. Real fork/exec/waitpid. Real pipes. Real signals. Real shell semantics.</p>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8"/><path d="M5.93 15h12.22"/></svg>
        </div>
        <h3 class="feature-title">Local HTTP API</h3>
        <p class="feature-desc">Kotlin, Java, Flutter, React Native, WebView — all call the same Bearer-token API.</p>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
        </div>
        <h3 class="feature-title">Dual Shell Mode</h3>
        <p class="feature-desc">Bundled (Apache-2.0 shell, 2197 lines) OR system `/system/bin/sh` (mksh, POSIX).</p>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
        </div>
        <h3 class="feature-title">Patent Grant (Apache §3)</h3>
        <p class="feature-desc">Perpetual, worldwide, royalty-free patent license. Defensive pool included.</p>
      </div>
    </div>
  </section>

  <!-- Architecture -->
  <section class="section" id="architecture">
    <div class="section-header fade-in">
      <span class="section-label">Architecture</span>
      <h2>PTY/JNI Bridge + Dual Shell Modes + Local HTTP API</h2>
    </div>
    <div class="demo-terminal fade-in">
      <div class="terminal-header">
        <div class="terminal-dot red"></div>
        <div class="terminal-dot yellow"></div>
        <div class="terminal-dot green"></div>
        <span class="terminal-title">pureshell-architecture</span>
      </div>
      <div class="terminal-body">
        <div class="mermaid" style="text-align:center;">
flowchart TD
    subgraph App[Android App Process]
        direction TB
        UI[📱 Kotlin UI<br/>TerminalView · Dashboard]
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
        </div>
    </div>
  </section>

  <!-- Dual Shell Modes -->
  <section class="section">
    <div class="section-header fade-in">
      <span class="section-label">Dual Shell Modes</span>
      <h2>Two Shells. One PTY Path. Your Choice.</h2>
    </div>
    <div class="features-grid">
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/></svg>
        </div>
        <h3 class="feature-title">Bundled (Default)</h3>
        <ul style="list-style:none;padding:0;color:var(--fg-muted);line-height:1.8;font-size:0.9375rem;">
          <li>✅ Apache-2.0 shell.c (2197 lines)</li>
          <li>✅ No GPL, no copyleft</li>
          <li>✅ Full control, auditable source</li>
          <li>✅ Pipelines, arithmetic, functions</li>
          <li>⚠️ No job control, no globbing</li>
        </ul>
      </div>
      <div class="feature-card">
        <div class="feature-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/></svg>
        </div>
        <h3 class="feature-title">System (/system/bin/sh)</h3>
        <ul style="list-style:none;padding:0;color:var(--fg-muted);line-height:1.8;font-size:0.9375rem;">
          <li>✅ mksh (MirOS license)</li>
          <li>✅ Full POSIX compliance</li>
          <li>✅ Job control, globbing, aliases</li>
          <li>✅ Native Android shell</li>
          <li>⚠️ Not bundled — platform dependent</li>
        </ul>
      </div>
    </div>
    <p style="text-align:center;margin-top:2rem;color:var(--fg-muted);">Same PTY/JNI path. Only the executable changes. Switch via <code>ShellMode</code> enum.</p>
  </section>

  <!-- Audience Cards -->
  <section class="section">
    <div class="section-header fade-in">
      <span class="section-label">Built For</span>
      <h2>Teams Who Need Shell Capability — Not a Terminal App</h2>
    </div>
    <div class="audience-grid">
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h10M12 17v-8"/></svg>
        </div>
        <h3 class="audience-title">MDM / EMM Vendors</h3>
        <p class="audience-desc">Push compliance scripts, not rigid configs. Remote diagnostics via API. No ADB required on managed devices.</p>
      </div>
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h10M12 17v-8"/></svg>
        </div>
        <h3 class="audience-title">Enterprise App Builders</h3>
        <p class="audience-desc">Legal blocks GPL? Apache-2.0 = approved. Embed shell in 5 minutes. Users script their own workflows.</p>
      </div>
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h10M12 17v-8"/></svg>
        </div>
        <h3 class="audience-title">Automation Platforms</h3>
        <p class="audience-desc">"If disk > 90%, clean logs." Users write shell scripts, not config YAML. HTTP API = any language.</p>
      </div>
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h10M12 17v-8"/></svg>
        </div>
        <h3 class="audience-title">IoT Gateway Makers</h3>
        <p class="audience-desc">`mosquitto_pub -t "sensor/1" -m "$(read_sensor)"` — in-app. `curl`, `sqlite3`, `mosquitto` all available.</p>
      </div>
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M5.93 15h12.22"/></svg>
        </div>
        <h3 class="audience-title">Dev Tool Makers</h3>
        <p class="audience-desc">Pocket IDE with real terminal. Not a toy REPL — real PTY, fork/exec, pipes, signals.</p>
      </div>
      <div class="audience-card fade-in">
        <div class="audience-icon">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M5.93 15h12.22"/></svg>
        </div>
        <h3 class="audience-title">AI Agent Platforms</h3>
        <p class="audience-desc">LLM calls HTTP API → executes shell → returns JSON. AI becomes operator, not just suggester.</p>
      </div>
    </div>
  </section>

  <!-- Evidence / Verification -->
  <section class="section">
    <div class="section-header fade-in">
      <span class="section-label">Verified</span>
      <h2>Every Claim. Verifiable. Now.</h2>
    </div>
    <div class="demo-terminal fade-in" style="max-width:700px;margin:0 auto;">
      <div class="terminal-header">
        <div class="terminal-dot red"></div>
        <div class="terminal-dot yellow"></div>
        <div class="terminal-dot green"></div>
        <span class="terminal-title">verify_measurements.sh</span>
      </div>
      <div class="terminal-body">
<span class="prompt">$</span> <span class="command">wc -l -c app/src/main/c/shell.c</span>
<span class="output">2197 lines / 77,384 bytes</span>

<span class="prompt">$</span> <span class="command">wc -c app/src/main/assets/bin/sh</span>
<span class="output">53,688 bytes</span>

<span class="prompt">$</span> <span class="command">readelf -h app/src/main/assets/bin/sh</span>
<span class="output">ELF64, AArch64, DYN, entry 0x2810, interpreter /system/bin/linker64</span>

<span class="prompt">$</span> <span class="command">unzip -l app-debug.apk | grep -E '\.so$|bin/sh'</span>
<span class="output">8 artifacts: 4× libptyjni.so + 4× sh</span>

<span class="prompt">$</span> <span class="command">unzip -l app-debug.apk | grep -ci gpl</span>
<span class="output">0</span>

<span class="prompt">$</span> <span class="command">python3 conformance/run.py /path/to/shell</span>
<span class="output">bundled: PASS=18 FAIL=0 TOTAL=18</span>

<span class="prompt">$</span> <span class="command">python3 conformance/run.py /bin/sh</span>
<span class="output">host: PASS=18 FAIL=0 TOTAL=18</span>
        </div>
    </div>
    <p style="text-align:center;margin-top:1.5rem;color:var(--fg-muted);">
      <strong>MEASUREMENTS VERIFIED</strong> — Run <code>bash tools/verify_measurements.sh</code> yourself
    </p>
  </section>

  <!-- CTA Section -->
  <section class="cta-section fade-in">
    <div class="cta-content">
      <h2 class="cta-title">One Gradle Line. Real Shell. Ship It.</h2>
      <p class="cta-text">PureShell is not a terminal app. It's a shell capability you embed. One Gradle line gives your Android app a real, programmable shell with a local HTTP API. No root. No proot. No GPL.</p>
      <div class="cta-group">
        <a href="https://digivasserver-ai.github.io/pureshell/apks/pureshell-v1.2.0-rc4.apk" class="btn btn-primary">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/></svg>
          Download Signed APK (801 KB)
        </a>
        <a href="https://digivasserver-ai.github.io/pureshell/" class="btn btn-secondary" target="_blank">
          View Full Documentation
        </a>
        <a href="https://github.com/digivasserver-ai/pureshell/discussions" class="btn btn-ghost" target="_blank">
          Join Discussions
        </a>
      </div>
    </div>
  </section>

  <!-- Footer -->
  <footer>
    <div class="footer-grid">
      <div class="footer-col">
        <h4>Product</h4>
        <ul class="footer-links">
          <li><a href="#features">Features</a></li>
          <li><a href="#architecture">Architecture</a></li>
          <li><a href="https://digivasserver-ai.github.io/pureshell/docs/api.md">API Reference</a></li>
          <li><a href="https://digivasserver-ai.github.io/pureshell/docs/compliance.md">Compliance</a></li>
          <li><a href="https://digivasserver-ai.github.io/pureshell/docs/security.md">Security</a></li>
        </ul>
      </div>
      <div class="footer-col">
        <h4>Resources</h4>
        <ul class="footer-links">
          <li><a href="https://github.com/digivasserver-ai/pureshell">GitHub Repository</a></li>
          <li><a href="https://github.com/digivasserver-ai/pureshell/releases">Releases</a></li>
          <li><a href="https://github.com/digivasserver-ai/pureshell/issues">Issues</a></li>
          <li><a href="https://github.com/digivasserver-ai/pureshell/discussions">Discussions</a></li>
        </ul>
      </div>
      <div class="footer-col">
        <h4>Company</h4>
        <ul class="footer-links">
          <li><a href="mailto:hello@digivas.io">Contact</a></li>
          <li><a href="https://github.com/digivasserver-ai">GitHub Org</a></li>
        </ul>
      </div>
      <div class="footer-col">
        <h4>Legal</h4>
        <ul class="footer-links">
          <li><a href="../LICENSE">Apache-2.0 License</a></li>
          <li><a href="docs/patent.md">Patent Notice</a></li>
          <li><a href="docs/security.md">Security Policy</a></li>
        </ul>
      </div>
    </div>
    <div class="footer-bottom">
      <p>PureShell — Shell as a Capability for Android. Apache-2.0. No Root. No Proot. No GPL.</p>
      <p style="margin-top:0.5rem;font-size:0.8rem;">© 2026 Digivas Connect. Built with evidence, not marketing.</p>
    </div>
  </footer>

  <script>
    // Intersection Observer for scroll animations
    const observer = new IntersectionObserver((entries) => {
      entries.forEach(entry => {
        if (entry.isIntersecting) {
          entry.target.classList.add('visible');
        }
      });
    }, { threshold: 0.1, rootMargin: '0px 0px -50px 0px' });

    document.querySelectorAll('.fade-in').forEach(el => observer.observe(el));

    // Video player
    const playButton = document.getElementById('play-button');
    const videoPlaceholder = document.getElementById('video-placeholder');
    const videoWrapper = document.getElementById('video-wrapper');
    const videoIframe = document.getElementById('video-iframe');

    playButton?.addEventListener('click', () => {
      videoPlaceholder.style.display = 'none';
      videoIframe.style.display = 'block';
      videoIframe.src = 'https://www.youtube.com/embed/VIDEO_ID?autoplay=1&rel=0';
    });

    // Smooth scroll for anchor links
    document.querySelectorAll('a[href^="#"]').forEach(anchor => {
      anchor.addEventListener('click', function(e) {
        e.preventDefault();
        const target = document.querySelector(this.getAttribute('href'));
        if (target) {
          target.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    });
  </script>

  <!-- Mermaid -->
  <script src="https://cdn.jsdelivr.net/npm/mermaid@10/dist/mermaid.min.js"></script>
  <script>
    mermaid.initialize({ 
      startOnLoad: true,
      theme: 'dark',
      themeVariables: {
        primaryColor: '#161b22',
        primaryTextColor: '#f0f6fc',
        primaryBorderColor: '#30363d',
        lineColor: '#30363d',
        secondaryColor: '#0d1117',
        tertiaryColor: '#21262d'
      }
    });
  </script>
</body>
</html>