# Case Study #1 — Target Shortlist & Outreach Message
## "What broke is mandatory" (template: docs/integration-case-study-template.md)

Status: **ready to send**. Pick one target, send the message, fill the template
with whoever says yes. Case Study #0 (self-integration, mavenLocal sample) is the
proof the mechanism works; Case Study #1 is the first *external* embedding.

---

## Target shortlist (pick one, in this order)

### 1. SPAR (retail group — existing contact)
- **Why it fits**: distributed stores, Android fleet (POS-adjacent devices, scanners,
  back-office tablets) that need scriptable diagnostics and automation without a
  second app per task. A named, warm contact beats a cold cast.
- **Honest constraint**: keep PureShell **off certified payment flows** (PCI PTS
  isolation — see `docs/security.md`). Target store-ops/diagnostics use, not checkout.
- **One-line ask**: "30 minutes to look at a working embeddable shell SDK and tell me
  if store-ops diagnostics is a fit — you keep the case study, warts and all."

### 2. MDM/EMM vendor (device management)
- **Why it fits**: their core job is pushing commands to fleets; PureShell's pitch
  ("push scripts, not configs") is their language. SDK embedding is their native model.
- **One-line ask**: "Apache-2.0 shell SDK you can embed today — want to run a
  compliance-check script through it on one device and see what breaks?"

### 3. Dev-tool / pocket-IDE author
- **Why it fits**: real PTY + fork/exec + pipes is exactly what toy REPLs lack;
  Apache-2.0 removes the Termux licensing blocker for a shipped product.
- **One-line ask**: "A real shell in five lines of Gradle — no GPL, no proot.
  Embed it in your editor's terminal and tell me where it hurts."

### 4. Local SA company needing Android automation
- **Why it fits**: warehouse, field-service, or kiosk fleets; local support and
  timezone alignment; FICA-registered SA vendor (Digivasconnect (Pty) Ltd,
  2026/025791/07) simplifies procurement.
- **One-line ask**: "Local maintainer, Apache-2.0, device-verified — one pilot
  device, one real command set, one honest case study."

### 5. AI-agent platform team
- **Why it fits**: agents that can *execute* on-device via a local API, not just
  suggest commands. Loopback-only, bearer-token, per-run secret.
- **One-line ask**: "Your agent calls one local endpoint and runs real shell
  commands on the device — want to break it in a sandbox and write it up?"

---

## Outreach message (send-ready, adapt names only)

**Subject:** Android shell capability you can embed — looking for one pilot integration

Hi <name>,

I maintain PureShell: an Apache-2.0 Android SDK that embeds a real shell
(PTY/JNI, pipelines, arithmetic, functions — 24/24 vs dash on our differential
battery) behind a frozen API and a local HTTP endpoint. No root, no proot,
no GPL — legal can approve it where Termux can't ship.

It's evidence-gated: every measurement claim in the repo is checked by a
script that fails the build when docs and artifacts disagree, and the SDK
ships signed, reproducible binaries. I built it with AI assistance and
human-directed verification — where a claim and the artifact disagreed, the
claim was corrected. That record is public in the repo.

I'm looking for **one** first external integration to document end-to-end
(the template asks for what worked, what broke, and what was fixed — three
real breaks made it into Case Study #0, a self-integration). If your app has
a place where scriptable on-device commands would help, I'd like 30 minutes
to see if it's a fit. No sale attached — the deliverable is the case study.

- Repo: https://github.com/digivasserver-ai/pureshell
- Docs: https://digivasserver-ai.github.io/pureshell/
- Signed APK: https://digivasserver-ai.github.io/pureshell/apks/pureshell-v1.2.0-rc4.apk

— Jean-Pierre Van Der Schyff, Digivas Connect

---

## Notes for the sender

- Keep the title capability-led ("shell capability you can embed"), not
  tool-led. If asked directly about AI: *"I direct the work and verify it;
  AI moves faster on mechanical parts. The judgment — what to claim, what to
  test, what to correct — is mine, and the gate enforces it."*
- Payment/POS targets: keep PureShell off certified payment flows (PCI PTS
  isolation) — diagnostics and automation only.
- Success criterion for the outreach itself: one **yes** to a 30-minute call.
  The case study template does the rest.
