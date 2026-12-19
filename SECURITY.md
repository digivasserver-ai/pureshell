# Security Policy

## Supported Versions

| Version | Supported |
|---------|-----------|
| 1.3.x (current) | ✅ |
| 1.2.x | ✅ |
| < 1.2.0 | ❌ |

## Reporting a Vulnerability

**Do not open a public issue for security vulnerabilities.**

Instead, report privately via:

- **Email**: security@digivas.io (PGP key available on request)
- **GitHub Security Advisories**: Use the "Report a vulnerability" tab

Include:
- Description of the vulnerability
- Steps to reproduce
- Affected versions
- Potential impact
- Any known mitigations

We aim to acknowledge within 48 hours and provide a remediation timeline within 7 days.

## Threat Model

PureShell's security architecture is documented in [docs/security.md](docs/security.md).

### Key Properties

| Property | Implementation |
|----------|----------------|
| **Transport** | Abstract Unix domain socket (`@pureshell.sock`) preferred; TCP loopback (`127.0.0.1:8795`) opt-in |
| **Authentication** | 256-bit Bearer token (32 bytes `SecureRandom`), constant-time comparison |
| **Token Storage** | App-private `SharedPreferences`; release build blocks `run-as` |
| **Authorization** | Per-request header only (`Authorization: Bearer <token>`); query-string auth is removed |
| **Rate Limiting** | 5 requests / 10 seconds per UID (UDS) or global (TCP) |
| **Token Lifetime** | Per-run: generated fresh (32 bytes) on every server start, previous run's secret invalidated on stop |
| **Network Exposure** | Loopback-only by default; LAN binding opt-in |

### Command permissions

The bearer token is the **only** grant: there is no per-command authorization tier in the
documented design. A caller holding a valid token can execute whatever the exposed surface
allows — for the shell that means running shell commands. That is the capability being
embedded, not an oversight. Exposure is bounded by the transport (UDS with peer credentials
per connection — the mechanism behind per-UID rate limiting — or loopback TCP), the rate
limit (5 req/10 s), the per-run token lifetime, and the app sandbox. Residual risk #1 below
applies to loopback mode: there, the token is the only barrier.

### Service lifecycle and shutdown

The server is started and stopped programmatically (`ApiServer.start()` / `stop()` on the
demo surface; the SDK embeds the shell in-process). On stop the transports close and the
previous run's token is invalidated; every start generates a fresh 256-bit token (per-run
lifecycle — rotation on restart is covered by integration test in Verified Controls below).

### Verified Controls

| Control | Verification |
|---------|--------------|
| Abstract UDS cross-UID isolation | `EACCES` on cross-UID connect (verified on-device) |
| Constant-time token comparison | `MessageDigest.isEqual` (code review + test) |
| Auth failure delay | 120 ms delay on well-formed requests (timing test) |
| Token rotation on server restart | Per-run secret, old secret rejected (integration test) |
| Rate limit recovery | 5 req/10s with automatic recovery (load test) |

### Known Residual Risks

1. **Loopback TCP shared across apps** — token is only barrier; use UDS for production
2. **Token at rest unencrypted** — relies on app sandbox + release `run-as` denial
3. **Per-run rotation only** — the secret rotates on server restart, not on a schedule while running
4. **No TLS** — loopback-only default makes acceptable; LAN mode sends cleartext
5. **Abstract UDS SELinux dependence** — cross-UID isolation is platform policy, not guaranteed across all builds

## Scope

This policy covers:
- PureShell SDK (`pureshell-sdk/`)
- PureShell App (`app/`)
- Demo-app HTTP API server (`app/…/deepsync/ApiServer.kt` — demo surface, not part of the SDK)
- Native PTY/JNI bridge (`ptyjni.c`)

Out of scope:
- Android OS vulnerabilities
- Device-specific SELinux policies
- Rooted/compromised device scenarios
- Social engineering / physical access

## Disclosure Timeline

| Milestone | Target |
|-----------|--------|
| Acknowledgment | 48 hours |
| Triage & Impact Assessment | 7 days |
| Fix Development | 30 days (critical), 90 days (moderate) |
| Coordinated Disclosure | After fix released + 14 days |

## Hall of Fame

We recognize responsible disclosure:

*None yet — be the first!*

---

**Questions?** Email security@digivas.io