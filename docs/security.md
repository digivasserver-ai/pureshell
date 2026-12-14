---
layout: default
title: Security & Threat Model — PureShell
---

# Security & Threat Model

This page states the threat model honestly, including what is **not** protected. It replaces any earlier reassurance-style security table.

## Assets

| Asset | Impact of compromise |
|-------|----------------------|
| Bearer token for the local API (`127.0.0.1:8795`) | Full ability to run the DeepSync sync tools and read/set the ADB endpoint. Note: `/tool/<name>` maps to **lab host scripts under `/root/`** (`SyncService` → `/root/<name>.sh`) — lab-only wiring that does not exist on a stock device (calls fail there). There is no generic shell-over-HTTP endpoint |
| Token at rest in `SharedPreferences` (`deepsync_prefs.xml`, app-private) | Same as above |
| Shell session itself | Arbitrary command execution **as the app UID**, inside the app sandbox |

## Attackers considered

| Attacker | Capability | Result today |
|----------|-----------|--------------|
| **Co-resident malicious app** (no special permission) | Can open TCP connections to loopback — loopback is shared across apps on Android, it is **not** a trust boundary | Blocked unless it obtains the token: 256-bit random token required on every endpoint, constant-time compare (`MessageDigest.isEqual`). It cannot read this app's private prefs on a release build. Known residual: the handler is thread-per-connection, so a parallel flood can exhaust threads (the 120 ms failure delay worsens held-thread time — see Controls) |
| **LAN attacker** | Can reach the API only if the user explicitly enables LAN binding in Settings | Loopback-only by default. If LAN binding is on and the token leaks, the attacker gets tool execution — treat LAN mode as trusted-network only |
| **Person with the phone / adb access** | On a **debuggable** build, `run-as <pkg>` can read prefs and extract the token | The shipped lab artifact is a debug build. A release build (`debuggable=false`, the Gradle default) closes `run-as`; adb on a locked, non-debuggable install cannot read app-private prefs |
| **Rooted / compromised device** | Full memory and storage access | **Out of scope.** Token and session are extractable; no in-app control survives a rooted device. Stated plainly rather than papered over |
| **Shoulder-surfing / screenshot of Settings** | Token is shown in an EditText in Settings | User responsibility; rotate by editing the field. Treat the Settings screen as a credential display |

## Controls in place

- Token required on **every** endpoint — there is no unauthenticated state (an empty token previously meant "open"; removed).
- 256-bit `SecureRandom` secret (32 bytes), generated fresh on every server start (per-run; previous run's secret invalidated on stop), persisted to app-private `SharedPreferences` so Settings/local tooling can retrieve the current run's value.
- Constant-time token comparison (`MessageDigest.isEqual`, the JDK/Android standard primitive).
- A 120 ms delay on **auth failures of well-formed requests** (missing/wrong token). Honest scope: this does **not** defend against brute force (the 256-bit token already makes that infeasible), against a stolen token (which never hits the failure path), or against parallel-connection flooding (each connection sleeps on its own thread). Its value is friction against on-device guessing/scanning and removing the cheapest timing signal. Malformed requests that fail parsing return early **without** the delay, so response timing distinguishes request shape — it does not distinguish token correctness.
- Loopback bind (`127.0.0.1`) by default; LAN binding is opt-in.
- Shell runs as the app UID inside the normal Android sandbox — no root, no `MODE_WORLD_*`, no exported shell service.
- Header auth only (`Authorization: Bearer …`). Query-string auth (`?token=`) is **removed**: the server strips the query string and never reads a token from it.

## ApiServer transport hardening (implementation specification)

The embedded ApiServer has two transports with different trust boundaries:

- **Unix-domain socket (preferred):** bound in the **abstract namespace** as
  `pureshell.sock` (`LocalServerSocket(String)`; clients use
  `LocalSocketAddress(name, ABSTRACT)`). Verified on-device 2026-12-13:
  Android's Java `LocalSocket.bind(FILESYSTEM, absolute-path)` fails with
  `ENOENT` on this build and a relative filesystem name fails with `EROFS`,
  so no filesystem socket file exists to chmod — there is no `0600` file and
  no directory-traversal story. Cross-app refusal for abstract sockets, if
  it holds, comes from per-app SELinux category separation, **not** from
  filesystem permissions. That cross-UID claim still needs a two-process
  on-device proof (see Known residual risks); do not quote it as established
  until that test exists. Empirically verified 2026-12-13 on this build
  (emulator API 36): with SyncService running in the app process,
  `@pureshell.sock` is listed in `/proc/net/unix`, and a connect attempt from
  a different UID (Termux/proot python AF_UNIX) fails at connect with
  `EACCES` (errno 13, "Permission denied") before any auth handling. That
  refusal is platform policy (SELinux / AF_UNIX restrictions on this build),
  not a property of abstract sockets in general: they carry no filesystem
  permission to deny with. It must be re-verified per target build/device
  (`tools/cross_uid_probe.sh`); the bearer secret remains the
  transport-independent barrier, and for same-UID callers it is the sole authentication barrier.
- **TCP loopback (opt-in legacy/lab mode):** bound to `127.0.0.1` only, for
  cross-UID lab clients such as proot tooling and the phone browser. There is
  no LAN/`0.0.0.0` bind mode.

Both transports require the same per-ApiServer-run secret:

- 32 bytes from `SecureRandom`, generated at server start and invalidated at
  stop. Existing shorter persisted tokens are rotated at startup.
- Sent only in the `Authorization` header; query-string auth is removed.
- Compared in constant time via SHA-256 digests and `MessageDigest.isEqual`.
- Never logged or interpolated into exception messages. Generic `401`
  responses do not distinguish missing from incorrect secrets.
- Failed attempts are rate-limited to 5 per 10 seconds. The key is the UDS
  peer UID when peer credentials are available; TCP loopback peers all appear
  as `127.0.0.1`, so the TCP limiter necessarily falls back to a global
  bucket and a co-resident app can deny service to legitimate loopback
  clients by burning that budget.

**TCP loopback residual risk:** any co-resident app can connect to
`127.0.0.1:<port>`. The per-run 32-byte (256-bit) secret is the only barrier in this
mode; it is extractable on debuggable (`run-as`) or rooted devices. Use TCP
loopback only for trusted cross-UID lab clients. The UDS mode's cross-app
isolation depends on abstract-socket SELinux separation and is not yet
proven by a two-process test.

Status: implemented and verified on-device 2026-12-13 —
`:app:connectedDebugAndroidTest` passes 9/9 (valid/invalid/missing secret,
abstract-namespace separation, TCP loopback auth, 5-per-10s rate limit and
recovery, per-run secret rotation with old-secret rejection, secret absent
from logcat, stop invalidation), and the cross-UID abstract connect above
failed with `EACCES`. Verification surfaces are separate:
contract = `:pureshell-sdk:connectedDebugAndroidTest`;
hardening = `:app:connectedDebugAndroidTest`.

## Known residual risks (accepted, documented)

1. **Loopback TCP is reachable by every app on the device.** The per-run secret is the only barrier in TCP mode. The abstract-namespace UDS is the preferred transport; cross-UID connect refusal was verified empirically 2026-12-13 (EACCES from a different UID against the running app's `@pureshell.sock`) and is re-runnable via `tools/cross_uid_probe.sh`, though it is not yet a Gradle instrumentation test. Same-UID processes (and `run-as` on debuggable builds) can still connect and must present the secret. The lab's own cross-UID clients (proot on the same phone, the phone's browser) rely on loopback TCP.
2. **Token at rest is plaintext in prefs.** Protection today is the app sandbox + release-build `run-as` denial, not encryption. Mitigation direction if needed: AndroidKeyStore-backed encryption (e.g. Jetpack Security `EncryptedSharedPreferences`) — known fix, not yet implemented.
3. **`run-as` extraction is a debug-build risk only.** `run-as` works solely on debuggable builds; a release build (`debuggable=false`, the Gradle default) cannot be read that way. The production residual for token extraction is therefore narrower: a **rooted device** (or an attacker holding the app's signing key + adb on a debuggable install). Ship release builds to production embedders.
4. **No TLS** — loopback only by default makes this acceptable; LAN mode sends the token in cleartext on the local network. Don't enable LAN binding on untrusted networks.
5. **A sample token was published in git history.** An example credential appeared in `docs/api.md` from commit `c49d1c5` until its removal in `b7fdab3`; history was **not** rewritten (no-force policy). Exposure is bounded because the secret is per-run: the device secret was rotated at source on 2026-12-14 (app restart; prefs hold a fresh value, the published one absent). The gate now forbids literal hex tokens in `docs/api.md` and the leaked prefix anywhere in current docs.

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
