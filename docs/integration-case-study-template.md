# Integration Case Study — Template + Case Study #0 (self-integration)

Purpose: every real integration of PureShell into an app gets recorded here in the
same format, so the next embedder's decision is evidence, not pitch. Fill one copy
per integration. "What broke" is the valuable section — file issues from it.

---

## Template (copy per integration)

### 1. App & context
- **App**: <name, bundle id, version>
- **Device/ABI tested**: <model, Android version, ABI — arm64-v8a verified on-device;
  other ABIs build-verified only unless run>
- **Integration owner**: <name>
- **Date / SDK version**: <PureShell version + coordinate>

### 2. Why PureShell (the decision)
- **Problem**: <what the app needed shell capability for>
- **Alternatives considered**: <Termux (GPL?), custom JNI, hardcoded actions, none>
- **Why PureShell won**: <licensing / API shape / HTTP surface / evidence gate>

### 3. Integration steps (actual)
```kotlin
// gradle
implementation("io.github.digivasserver-ai:pureshell:1.3.0-rc1")  // + mavenCentral()/mavenLocal()

// code
PureShell.init(context)
val result = PureShell.run("diagnostic-command", ShellMode.BUNDLED)
```
- **Time to first successful command**: <elapsed, honest number>
- **Init/background-threading notes**: <main-thread guard surprises, etc.>

### 4. Command set shipped
| Command | Mode | Purpose | Notes |
|---------|------|---------|-------|
| | BUNDLED/SYSTEM | | |

### 5. What broke (the valuable part)
| # | Symptom | Root cause | Fix / workaround | Filed as issue? |
|---|---------|------------|------------------|-----------------|
| 1 | | | | |

### 6. Security review notes (embedder's context)
- Shell mode chosen and why; what the shell can/can't reach in *this* app
- Token handling if HTTP API exposed; network bind (loopback default)
- Anything a QSA/procurement reviewer asked

### 7. Outcome
- Shipped / POC / abandoned — and the one-sentence why
- Would we embed again? What would we need first?

---

## Case Study #0 — Self-integration via `sample/` (2026-12-14)

### 1. App & context
- **App**: `sample/` (`dev.lab.pureshell.sample`, the SDK's own sample app)
- **Device/ABI**: SM-S721B (r12s), Android 17, arm64-v8a — verified running on-device
- **Integration owner**: Digivas Connect (SDK author — self-integration, labeled as such)
- **Date / SDK version**: 2026-12-14, `io.github.digivasserver-ai:pureshell:1.3.0-rc1` from mavenLocal

### 2. Why PureShell
- **Problem**: prove the published AAR is consumable by a stranger's build, not just
  a sibling module — the "proven integration mechanism" claim.
- **Alternatives**: keep `project(":pureshell-sdk")` (demo only, proves nothing about
  embedding).

### 3. Integration steps (actual)
- Published SDK to mavenLocal (`publishReleasePublicationToMavenLocal`): AAR + sources
  jar + complete POM (licenses/developers/scm verified in the generated POM).
- Switched `sample/build.gradle.kts` from `project(":pureshell-sdk")` to
  `implementation("io.github.digivasserver-ai:pureshell:1.3.0-rc1")` + `mavenLocal()` in settings.
- `./gradlew :sample:assembleDebug` → **BUILD SUCCESSFUL**; APK contains SDK shell
  assets (53,688 B arm64 etc.); installs and launches on-device, process alive.
- **Time to first successful command**: pre-existing sample code; the integration
  delta (publish + switch + build) was one working session segment.

### 4. Command set shipped
Sample UI triggers SDK calls on demand (no fixed diagnostic set yet — see template §4
for the first external integration to fill this in).

### 5. What broke
| # | Symptom | Root cause | Fix |
|---|---------|------------|-----|
| 1 | `SoftwareComponent with name 'release' not found` at publish | AGP `singleVariant` component not created under this setup | Manual artifact wiring (`bundleReleaseAar` + `sourceJar`) |
| 2 | `Task with name 'bundleReleaseAar' not found` | Publication registered eagerly, before AGP registers variant tasks | Defer publication creation to `afterEvaluate` |
| 3 | Brace mismatch in build script during the fix | Editing a large Kotlin DSL block in pieces | Rewrote the publishing block wholesale, verified by a full read |

### 6. Security review notes
- Sample runs shell in its own sandbox; no payment/cardholder data involved.
- HTTP API not exercised by the sample path; SDK `run()` is in-process only.

### 7. Outcome
- **Self-integration proven** — an external-style Maven dependency resolves, builds,
  installs, and runs. **Not** counted as an external embedder (author = integrator).
- Next: first external target (MDM vendor, dev-tool author, or SA company needing
  Android automation) using this same template.

---

*Template v1.0 — 2026-12-14. One copy per integration. "What broke" is mandatory.*
