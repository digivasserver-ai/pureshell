---
layout: default
title: Security & Threat Model — PureShell
---

# Security & Threat Model

This page states the threat model honestly, including what is **not** protected. It replaces any earlier reassurance-style security table.

## Assets

| Asset | Impact of compromise |
|-------|----------------------|
| Bearer token for the local API (`127.0.0.1:8795`) | Full ability to run the DeepSync sync tools (`POST /tool/<name>` executes `/root/<name>.sh` via `SyncService`) and read/set the ADB endpoint |
| Token at rest in `SharedPreferences` (`deepsync_prefs.xml`, app-private) | Same as above |
| Shell session itself | Arbitrary command execution **as the app UID**, inside the app sandbox |

## Attackers considered

| Attacker | Capability | Result today |
|----------|-----------|--------------|
| **Co-resident malicious app** (no special permission) | Can open TCP connections to loopback — loopback is shared across apps on Android, it is **not** a trust boundary | Blocked unless it obtains the token: 128-bit random token required on every endpoint, constant-time compare (`MessageDigest.isEqual`). It cannot read this app's private prefs on a release build. Known residual: the handler is thread-per-connection, so a parallel flood can exhaust threads (the 120 ms failure delay worsens held-thread time — see Controls) |
| **LAN attacker** | Can reach the API only if the user explicitly enables LAN binding in Settings | Loopback-only by default. If LAN binding is on and the token leaks, the attacker gets tool execution — treat LAN mode as trusted-network only |
| **Person with the phone / adb access** | On a **debuggable** build, `run-as <pkg>` can read prefs and extract the token | The shipped lab artifact is a debug build. A release build (`debuggable=false`, the Gradle default) closes `run-as`; adb on a locked, non-debuggable install cannot read app-private prefs |
| **Rooted / compromised device** | Full memory and storage access | **Out of scope.** Token and session are extractable; no in-app control survives a rooted device. Stated plainly rather than papered over |
| **Shoulder-surfing / screenshot of Settings** | Token is shown in an EditText in Settings | User responsibility; rotate by editing the field. Treat the Settings screen as a credential display |

## Controls in place

- Token required on **every** endpoint — there is no unauthenticated state (an empty token previously meant "open"; removed).
- 128-bit `SecureRandom` token, generated on first run, stored in app-private `SharedPreferences`.
- Constant-time token comparison (`MessageDigest.isEqual`, the JDK/Android standard primitive).
- A 120 ms delay on **auth failures of well-formed requests** (missing/wrong token). Honest scope: this does **not** defend against brute force (the 128-bit token already makes that infeasible), against a stolen token (which never hits the failure path), or against parallel-connection flooding (each connection sleeps on its own thread). Its value is friction against on-device guessing/scanning and removing the cheapest timing signal. Malformed requests that fail parsing return early **without** the delay, so response timing distinguishes request shape — it does not distinguish token correctness.
- Loopback bind (`127.0.0.1`) by default; LAN binding is opt-in.
- Shell runs as the app UID inside the normal Android sandbox — no root, no `MODE_WORLD_*`, no exported shell service.
- Header auth (`Authorization: Bearer …`) is preferred; `?token=` query auth exists for convenience and can leak via logs/history — don't use it anywhere logs are kept.

## Known residual risks (accepted, documented)

1. **Loopback TCP is reachable by every app on the device.** The token is the only barrier. Mitigation direction (known gap, with a path): move the transport to a Unix-domain socket in the app-private directory, or deliver a per-session nonce via explicit Intent to the embedding app — both would remove cross-app reachability. Not done today because the lab's own cross-uid clients (the proot on the same phone, the phone's browser) rely on loopback; revisit for embedder-mainline use.
2. **Token at rest is plaintext in prefs.** Protection today is the app sandbox + release-build `run-as` denial, not encryption. Mitigation direction if needed: AndroidKeyStore-backed encryption (e.g. Jetpack Security `EncryptedSharedPreferences`) — known fix, not yet implemented.
3. **`run-as` extraction is a debug-build risk only.** `run-as` works solely on debuggable builds; a release build (`debuggable=false`, the Gradle default) cannot be read that way. The production residual for token extraction is therefore narrower: a **rooted device** (or an attacker holding the app's signing key + adb on a debuggable install). Ship release builds to production embedders.
4. **No TLS** — loopback only by default makes this acceptable; LAN mode sends the token in cleartext on the local network. Don't enable LAN binding on untrusted networks.

## Verification evidence (2026-12-13, on-device)

Measured via `adb forward` + timed requests against the running API:

| Case | Result | Time |
|------|--------|------|
| Wrong token | 401 | 0.307 s (includes forward overhead; ≥120 ms delay present) |
| Correct token | 200 | 0.032 s |
| Missing header | 401 | 0.137 s (delay present) |
| Malformed request (`GARBAGE`) | no response (early return) | 0.050 s (no delay — shape oracle only, not token) |
| Well-formed, no token (raw socket) | 401 | 0.132 s |

## Embedder guidance

- Ship a **release** build; never ship the lab debug APK.
- Keep LAN binding off unless the deployment network is trusted.
- Treat the token like any other API credential: don't hardcode it, don't log it, rotate it if a device is decommissioned.
- The shell session itself is confined to the app sandbox — but anything the *app* can do, code running in its shell can do. Audit what you expose the API to.
