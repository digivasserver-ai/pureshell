# Publishing PureShell

The code-side pipeline is proven (local `mavenLocal` publish + sample build +
CI green). The remaining steps need **secrets only the owner holds** — this
checklist is the exact sequence, in order.

## 1. One-time account setup

- [ ] Central Portal account with a verified namespace `com.digivas.pureshell`
      (central.sonatype.com → "Add namespace" → prove ownership via the DNS/TXT
      or repository check it offers).
- [ ] User Token (Central Portal → View Profile → **Generate User Token**) —
      used as the publish username/password pair.
- [ ] GPG key for artifact signing, with the public key published to a keyserver
      (`hkp://keyserver.ubuntu.com`) so consumers can verify signatures.

## 2. CI secrets (repo → Settings → Secrets → Actions)

| Secret | Value |
|--------|-------|
| `OSSRH_USERNAME` | Central Portal user token username |
| `OSSRH_PASSWORD` | Central Portal user token password |
| `SIGNING_KEY_ID` | Last 8+ chars of the GPG key ID (long form preferred) |
| `SIGNING_PASSWORD` | GPG key passphrase |
| `SIGNING_SECRET_KEY_RING_FILE` | base64 of the binary secret keyring (`gpg --export-secret-keys`) |

The CI `publish-maven` job decodes the keyring to `$RUNNER_TEMP/secring.gpg`
(**absolute path — Gradle does not expand `~`**) and passes
`-Psigning.keyId/-Psigning.password/-Psigning.secretKeyRingFile`.
The SDK build signs the publication **only when `signing.keyId` is present**,
so local builds never require a keyring.

## 2b. Pre-flight (before the tag push — catches the three classic failures)

```bash
gpg --list-secret-keys --keyid-format LONG   # key exists; last 8+ chars = SIGNING_KEY_ID
gpg --export-secret-keys --armor <KEYID> > /tmp/secring.asc   # SECRET keyring, not pubring
base64 -w0 /tmp/secring.asc | wc -c          # ≈ the CI secret's length (sanity)
echo test | gpg --clearsign --batch --pinentry-mode loopback \
  --passphrase "$SIGNING_PASSWORD" >/dev/null && echo SIGN_OK
```

- `SIGNING_SECRET_KEY_RING_FILE` must decode to the **secret** keyring and be
  referenced by an **absolute path** (`$RUNNER_TEMP/secring.gpg` in CI);
  `~/.gnupg/secring.gpg` does not expand in a Gradle property.
- `SIGNING_KEY_ID`: the long key ID (16 hex) or full fingerprint both work
  with the signing plugin's property lookup; the passphrase must match.

## 2c. Upload route: Central Publisher API (current) vs legacy staging

Sonatype's current route is the **Publisher API** on
`https://central.sonatype.com` (Swagger: *Central Publisher API 1.0*):

| Step | Call |
|------|------|
| Upload bundle | `POST /api/v1/publisher/upload` (multipart bundle zip) |
| Poll status | `POST /api/v1/publisher/status` |
| Publish | `POST /api/v1/publisher/deployment/{deploymentId}` |
| Check live | `GET /api/v1/publisher/published` |

Auth: `Authorization: Bearer <base64(USER_TOKEN:TOKEN)>` — the Central Portal
**User Token** pair from §1, base64-encoded with the colon separator.

The build currently defines a legacy OSSRH staging repo (`sonatype`,
`s01.oss.sonatype.org/.../staging`) so the
`publishReleasePublicationToSonatypeRepository` task exists and the bundle
artifacts (AAR/POM/sources/javadoc + signatures) are proven by the
`mavenLocal` publish. **Before the first real publish, verify which route
the account uses:** new Portal namespaces publish via the Publisher API —
either the `gradle-maven-publish` plugin's `CENTRAL_PORTAL` host, or publish
to a local directory repo, zip the bundle, and upload/poll/publish with the
calls above. Do not assume the legacy staging endpoint accepts a new
namespace; confirm in Central Portal → the namespace's publishing method.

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
6. Watch the job: `gh run watch <id>` (or the Actions tab). Signing happens
   in-pipeline; the bundle uploads to Sonatype staging.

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
