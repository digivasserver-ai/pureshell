# Publishing PureShell

The code-side pipeline is proven (local `mavenLocal` publish + sample build +
CI green). The remaining steps need **secrets only the owner holds** — this
checklist is the exact sequence, in order.

## 0. Status — 2026-12-16 (verified this date)

- **GPG signing key = Key 3** — primary `[SC]` `7F4244D6DD6D96F7` (rsa4096,
  no expiry), fingerprint `877921E34A216F784E4C8AE97F4244D6DD6D96F7`, subkey
  `[E]` `0D407A90116F99E2`, uid `Jean-Pierre van der Schyff
  <hello@digivas.io>` (the project address). Created 2026-12-16.
  Two earlier keys exist in the ring and are **unused**: Key 1
  (`CF0012E9FD3E82B7`, gmail uid) and Key 2 (`8A9B03043F94A775`, hello@
  digivas.io). Key 2's passphrase was not recoverable, so a fresh key was
  generated — nothing had been signed or published with it (zero Portal
  deployments; its public key on the keyserver is inert and never signed
  anything). **Note:** `SIGNING_KEY_ID` is the last 16 hex of the
  *fingerprint* (`7F4244D6DD6D96F7`) — taking bytes 9–16 instead yields a
  plausible-looking but wrong ID.
- **Public key published** to `keyserver.ubuntu.com` (2026-12-16). `dirmngr` is
  broken in the lab proot (`gpgconf`: "Configuration file of component
  DirMngr is broken"), so the upload was done via
  `curl -X POST https://keyserver.ubuntu.com/pks/add --data-urlencode keytext@key.asc`
  and verified by querying the same keyserver afterwards.
- **Portal token works** — `GET /api/v1/publisher/deployments` returns
  `HTTP 200 {"deployments": [], ...}` as of 2026-12-16. **Zero deployments have
  ever been uploaded**, so `v1.3.0-rc1` has definitely not been published.
- **CI secrets: 5 of 5 set** (2026-12-16): `OSSRH_USERNAME`, `OSSRH_PASSWORD`,
  `SIGNING_KEY_ID` (Key 3 `7F4244D6DD6D96F7`), `SIGNING_PASSWORD`,
  `SIGNING_SECRET_KEY_RING_FILE` (base64 of Key 3's armored secret key).
  CI-simulated: fresh GNUPGHOME → import keyring → clear-sign with the stored
  passphrase and key ID → `SIGN_OK`.
  Exporting the secret key headless requires the passphrase
  (`--pinentry-mode loopback`); without it the agent times out with no TTY.
- **`publish-maven` never ran for `v1.3.0-rc1`** — the release was created via
  the GitHub UI/API, which does **not** emit `push` events, so the tag-gated
  job never triggered. Fix: delete + re-push `v1.3.0-rc1` on the same commit
  (`d829697`) so a real push event fires the workflow. Awaiting owner approval.
  (Note: `publish-maven` is a **job inside `verify.yml`**, not a workflow file.)
- **Namespace `com.digivas.pureshell`** — assumed, not yet positively confirmed
  in the Portal UI; the empty deployments list is consistent with either state.

## 1. One-time account setup

- [ ] Central Portal account with a verified namespace `com.digivas.pureshell`
      (central.sonatype.com → "Add namespace" → prove ownership via the DNS/TXT
      or repository check it offers). *(Unverified as of 2026-12-16 — token works, but verification status not confirmed.)*
- [x] User Token (Central Portal → View Profile → **Generate User Token**) —
      used as the publish username/password pair. (Generated; token verified
      2026-12-16; stored as repo secrets `OSSRH_USERNAME` / `OSSRH_PASSWORD`.)
- [x] GPG key for artifact signing, with the public key published to a keyserver
      (`keyserver.ubuntu.com` via HTTP POST). Done 2026-12-16 — Key 3
      fingerprint `877921E34A216F784E4C8AE97F4244D6DD6D96F7`.

## 2. CI secrets (repo → Settings → Secrets → Actions)

Status 2026-12-16: all 5 set.

| Secret | Value | Status 2026-12-16 |
|--------|-------|--------------------|
| `OSSRH_USERNAME` | Central Portal user token username | ✅ set |
| `OSSRH_PASSWORD` | Central Portal user token password | ✅ set |
| `SIGNING_KEY_ID` | Long key ID (16 hex, as printed by `gpg --list-secret-keys --keyid-format LONG`) — use the **last 16 hex of the fingerprint** | `7F4244D6DD6D96F7` ✅ set |
| `SIGNING_PASSWORD` | GPG key passphrase | ✅ set |
| `SIGNING_SECRET_KEY_RING_FILE` | base64 of the secret keyring (`gpg --batch --pinentry-mode loopback --passphrase-file <file> --export-secret-keys --armor`) | ✅ set |

Headless export note: `gpg --export-secret-keys` may route through the agent
and time out with no TTY. Use `--pinentry-mode loopback --passphrase-file` and
a root-only passphrase file. Do not put the passphrase in any committed file.

The CI `publish-maven` job decodes the keyring to `$RUNNER_TEMP/secring.gpg`
(**absolute path — Gradle does not expand `~`**) and passes
`-Psigning.keyId/-Psigning.password/-Psigning.secretKeyRingFile`.
The SDK build signs the publication **only when `signing.keyId` is present**,
so local builds never require a keyring.

## 2b. Pre-flight (before the tag push — catches the three classic failures)

```bash
gpg --list-secret-keys --keyid-format LONG   # key exists; its 16-hex long ID = SIGNING_KEY_ID
gpg --export-secret-keys --armor <KEYID> > /tmp/secring.asc   # SECRET keyring, not pubring
base64 -w0 /tmp/secring.asc | wc -c          # ≈ the CI secret's length (sanity)
echo test | gpg --clearsign --batch --pinentry-mode loopback \
  --passphrase "$SIGNING_PASSWORD" >/dev/null && echo SIGN_OK
```

- `SIGNING_SECRET_KEY_RING_FILE` must decode to the **secret** keyring and be
  referenced by an **absolute path** (`$RUNNER_TEMP/secring.gpg` in CI);
  `~/.gnupg/secring.gpg` does not expand in a Gradle property.
- `SIGNING_KEY_ID`: use the **long (16-hex) key ID** — the canonical value
  everywhere in this doc (the signing plugin also accepts a full fingerprint,
  but don't rely on short 8-hex IDs); the passphrase must match.

## 2c. Upload route: OSSRH is dead — compatibility endpoint (wired) or Portal-native

**OSSRH reached end-of-life on 2025-06-30.** The old `s01.oss.sonatype.org`
staging endpoint no longer exists; pointing `maven-publish` at it fails.
Two current routes:

| Route | How |
|-------|-----|
| **A. OSSRH Staging API compatibility (wired in this build)** | `pureshell-sdk`'s `sonatype` repo already points at `https://ossrh-staging-api.central.sonatype.com/service/local/staging/deploy/maven2/`. Sonatype translates the classic Nexus deploy to the Portal Publisher API. Credentials = **Portal User Token** username/password (the `OSSRH_*` CI secrets hold Portal token values; old OSSRH tokens return 401). Lowest change: existing `maven-publish` + `signing` setup, just the URL. |
| **B. Portal-native plugin** | `com.vanniktech.maven.publish` with `SonatypeHost.CENTRAL_PORTAL` (or a bundle script: zip artifacts → `POST /api/v1/publisher/upload` → poll `POST /status` → `POST /deployment/{id}`; auth `Bearer base64(USER_TOKEN:TOKEN)`). Cleaner long-term; more change. |

Route A is the default wired here. **Route A needs the manual handoff**
after the Gradle deploy, or the deployment never appears in the Portal:

```bash
TOKEN64=$(printf '%s' "$OSSRH_USERNAME:$OSSRH_PASSWORD" | base64 -w0)
curl -fsS -X POST -H "Authorization: Bearer $TOKEN64" \
  "https://ossrh-staging-api.central.sonatype.com/manual/upload/defaultRepository/com.digivas.pureshell?publishingType=USER_MANAGED" \
  || curl -fsS -u "$OSSRH_USERNAME:$OSSRH_PASSWORD" -X POST \
  "https://ossrh-staging-api.central.sonatype.com/manual/upload/defaultRepository/com.digivas.pureshell?publishingType=USER_MANAGED"
```
(Bearer form first, Basic retry — CI's handoff step does exactly this and
runs only `if: success()` after the deploy step.)

(CI's `publish-maven` job runs exactly this after the publish step.
`USER_MANAGED` stops at VALIDATED for a manual Publish click in the Portal;
drop the parameter/`AUTOMATIC` to publish immediately after validation.)
The automated alternative is the `io.github.gradle-nexus.publish-plugin`
(`nexusPublishing { packageGroup.set("com.digivas.pureshell") ... }` +
`closeAndReleaseSonatypeStagingRepository`) — larger change, adopted only if
the hand-rolled handoff proves flaky. Before the first publish, confirm in
Central Portal that the `com.digivas.pureshell` namespace exists/verified and
a User Token has been generated — if the namespace was auto-migrated, Route A
with the new token works; the signing key requirement is unchanged (GPG
`.asc` for AAR/POM/sources/javadoc) under either route.

## 3. Release sequence

1. Bump `version =` in `pureshell-sdk/build.gradle.kts` (single source of
   truth — the gate derives everything else from it).
2. Update `CHANGELOG.md`; confirm `README.md` coordinate + hosted-APK filename
   (the gate fails otherwise — see the version-currency check).
3. `bash tools/verify_measurements.sh` → must print `MEASUREMENTS VERIFIED`.
   (`bash tools/build_apk.sh` first if binaries/APK changed.)
4. Commit, push to `main`, wait for CI green (incl. `verify-arm`).
5. Tag (annotated, `-a`) and push: `git tag -a v<version> -m "PureShell v<version>" && git push origin v<version>`
   — the tag triggers `publish-maven`, whose first step asserts the tag
   equals the publication version in `pureshell-sdk/build.gradle.kts`.
   **The tag must reach the remote via `git push`** — a release created via
   the GitHub web UI / REST API does **not** emit a `push` event and the job
   will not run. If a release was cut in the UI (as `v1.3.0-rc1` was on
   2026-12-16), delete and re-push the same tag on the same commit:
   `git push origin :refs/tags/v<version> && git push origin v<version>`
   — no history changes; the tag points at the identical commit.
6. Watch the job: `gh run watch <id>` (or the Actions tab). Signing happens
   in-pipeline; the bundle uploads to Sonatype staging.
7. `publish-maven` deploys with `publishingType=USER_MANAGED`, so the
   deployment stops at **VALIDATED** — a human must click **Publish** in the
   Portal before anything appears on repo1. (Observed 2026-12-16: zero
   deployments on the Portal because the tag push never happened.)

## 4. Post-publish verification (do not skip)

1. Central Portal: deployment goes **Pending → Validated → Published**
   (allow up to ~2h propagation; failed validations name the missing piece —
   usually a missing sources/javadoc artifact or an unverified signature).
2. Verify resolvable from a clean Gradle cache:
   `implementation("com.digivas.pureshell:pureshell:<version>")` with
   `mavenCentral()` (no `mavenLocal()`), then `./gradlew :sample:assembleDebug`
   in a scratch checkout — green build = the coordinate is real.
3. Verify signatures: `gpg --verify pureshell-<version>.aar.asc pureshell-<version>.aar`
   (artifacts on Central under the coordinate).
4. Record the outcome: update `CHANGELOG.md` (add the release date), and the
   memory-repo session doc — *published* is a claim that needs its command.

## 5. Known pre-GA items this checklist does not fix

- **Javadoc jar is a placeholder** (packs `src/main/java` as-is, no Dokka).
  Central accepts it mechanically; a proper Dokka javadoc jar is GA polish.
- **APK signing is separate from Maven signing.** The hosted demo APK stays
  signed with the disclosed project debug keystore (`CN=PureShell Debug`);
  a production APK key is owner material and is never committed.

## Appendix: optional source move (`app/src/main/c` → SDK)

Native C sources (`shell.c`, `ptyjni.c`) live in `app/src/main/c` while built
artifacts live in `pureshell-sdk/`. Moving them is cosmetic (they are a single
copy, not duplicated), so do it only as a deliberate cleanup commit:

1. `git mv app/src/main/c pureshell-sdk/src/main/c` (keep `android_shim/`).
2. Grep-and-update every path reference before building:
   `grep -rn "app/src/main/c" tools/ docs/ README.md .github/ app/ pureshell-sdk/`
   — expected hits: the measurement gate (`SHELL_C`, shell.c metrics), CI arm
   leg (`cc … shell.c`), `tools/build_pty.sh`, `tools/build_abi_variants.sh`,
   `tools/build_shell.sh`, README verification block, `docs/patent.md`.
3. The gate's `EXPECTED_*` numbers do not change (same file, new path) —
   update the path constants only.
4. Verify: `bash tools/build_apk.sh` (gate green) + `PS_SHELL` glibc build:
   `cc -O2 -o /tmp/sh-linux pureshell-sdk/src/main/c/shell.c && python3 conformance/run.py /tmp/sh-linux` → 18/18.
5. Rebuilt prebuilts, if any, require updating the gate's SHA-256 pins in the
   same commit — or the gate correctly fails.
