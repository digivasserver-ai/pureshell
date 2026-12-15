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

## 3. Release sequence

1. Bump `version =` in `pureshell-sdk/build.gradle.kts` (single source of
   truth — the gate derives everything else from it).
2. Update `CHANGELOG.md`; confirm `README.md` coordinate + hosted-APK filename
   (the gate fails otherwise — see the version-currency check).
3. `bash tools/verify_measurements.sh` → must print `MEASUREMENTS VERIFIED`.
   (`bash tools/build_apk.sh` first if binaries/APK changed.)
4. Commit, push to `main`, wait for CI green (incl. `verify-arm`).
5. Tag and push: `git tag -a v<version> -m "PureShell v<version>" && git push origin v<version>`
   — the tag triggers the `publish-maven` job.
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
