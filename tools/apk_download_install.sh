#!/bin/bash
# apk_download_install.sh — download an APK and install it on the lab phone.
#
# Two install paths (both end in Android's PackageInstaller):
#   --pm       adb shell pm install -r <file>                      (simple path)
#   --session  cmd package install-create/write/commit             (session API)
#
# Sources:
#   --url <apk-url>        direct APK URL
#   --release <owner/repo> latest GitHub release .apk asset
#                          (optional --asset <substring> filter)
#
# Examples:
#   tools/apk_download_install.sh --url https://example.com/app.apk
#   tools/apk_download_install.sh --release digivasserver-ai/pureshell --session
#   tools/apk_download_install.sh --url https://example.com/app.apk --sha256 <hex>
#
# The device is resolved once via /root/adb_main.sh (product r12s), so the
# rotating wireless-debug endpoint never needs hardcoding.
trap '' 36
set -euo pipefail

MODE="pm"
URL=""
REPO=""
ASSET_SUBSTR=".apk"
SHA256=""
KEEP=0

while [ $# -gt 0 ]; do
  case "$1" in
    --url) URL="$2"; shift 2 ;;
    --release) REPO="$2"; shift 2 ;;
    --asset) ASSET_SUBSTR="$2"; shift 2 ;;
    --sha256) SHA256="$2"; shift 2 ;;
    --pm) MODE="pm"; shift ;;
    --session) MODE="session"; shift ;;
    --keep) KEEP=1; shift ;;
    -h|--help) sed -n '2,25p' "$0"; exit 0 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done

if [ -z "$URL" ] && [ -z "$REPO" ]; then
  echo "error: pass --url <apk-url> or --release <owner/repo>" >&2
  exit 2
fi
if [ -n "$URL" ] && [ -n "$REPO" ]; then
  echo "error: pass only one of --url / --release" >&2
  exit 2
fi

TARGET="$(/root/adb_main.sh --target)"
ADB=(adb -s "$TARGET")
echo "device transport: $TARGET"

WORKDIR="$(mktemp -d "${TMPDIR:-/tmp/opencode}/apkdl.XXXXXX")"
cleanup_host() { rm -rf "$WORKDIR"; }
trap cleanup_host EXIT

# --- resolve download URL -------------------------------------------------
if [ -n "$REPO" ]; then
  REL_JSON="$WORKDIR/release.json"
  echo "resolving latest release of $REPO ..."
  if [ -n "${GITHUB_TOKEN:-}" ]; then
    curl -fsSL -H "Authorization: Bearer $GITHUB_TOKEN" \
      "https://api.github.com/repos/$REPO/releases/latest" -o "$REL_JSON"
  else
    curl -fsSL "https://api.github.com/repos/$REPO/releases/latest" -o "$REL_JSON"
  fi
  URL="$(python3 - "$REL_JSON" "$ASSET_SUBSTR" <<'PYEOF'
import json, sys
data = json.load(open(sys.argv[1]))
needle = sys.argv[2]
for asset in data.get("assets", []):
    if needle in asset.get("name", ""):
        print(asset["browser_download_url"])
        break
PYEOF
)"
  if [ -z "$URL" ]; then
    echo "error: no release asset matching '$ASSET_SUBSTR' in $REPO" >&2
    exit 1
  fi
  echo "asset url: $URL"
fi

# --- download + verify ----------------------------------------------------
APK_NAME="$(basename "${URL%%\?*}")"
case "$APK_NAME" in
  *.apk) ;;
  *) APK_NAME="downloaded.apk" ;;
esac
APK_HOST="$WORKDIR/$APK_NAME"
echo "downloading $URL"
curl -fL --show-error -o "$APK_HOST" "$URL"

if ! unzip -l "$APK_HOST" >/dev/null 2>&1; then
  echo "error: downloaded file is not a zip/apk archive" >&2
  exit 1
fi
if ! unzip -l "$APK_HOST" | grep -q 'AndroidManifest.xml'; then
  echo "error: archive has no AndroidManifest.xml (not an APK?)" >&2
  exit 1
fi

ACTUAL_SHA="$(sha256sum "$APK_HOST" | awk '{print $1}')"
echo "sha256: $ACTUAL_SHA"
if [ -n "$SHA256" ] && [ "$SHA256" != "$ACTUAL_SHA" ]; then
  echo "error: sha256 mismatch (expected $SHA256)" >&2
  exit 1
fi

PKG=""
for aapt in "${ANDROID_HOME:-}/build-tools"/*/aapt /root/android-sdk/build-tools/*/aapt /usr/bin/aapt; do
  if [ -x "$aapt" ]; then
    BADGING="$("$aapt" dump badging "$APK_HOST" 2>/dev/null | head -1 || true)"
    PKG="$(printf '%s' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
    [ -n "$PKG" ] && break
  fi
done
[ -n "$PKG" ] && echo "package: $PKG" || echo "package: (aapt unavailable; will verify after install if needed)"

# --- push + install -------------------------------------------------------
DEVICE_PATH="/data/local/tmp/$APK_NAME"
echo "pushing to $DEVICE_PATH"
"${ADB[@]}" push "$APK_HOST" "$DEVICE_PATH" >/dev/null

if [ "$MODE" = "session" ]; then
  echo "installing via PackageInstaller session (cmd package install-create/write/commit) ..."
  SID="$("${ADB[@]}" shell cmd package install-create -r | sed -n 's/.*\[\([0-9]*\)\].*/\1/p')"
  if [ -z "$SID" ]; then
    echo "error: install-create did not return a session id" >&2
    exit 1
  fi
  "${ADB[@]}" shell cmd package install-write "$SID" "$APK_NAME" "$DEVICE_PATH"
  RESULT="$("${ADB[@]}" shell cmd package install-commit "$SID")"
  echo "$RESULT"
  case "$RESULT" in
    *Success*) ;;
    *) echo "error: session commit did not report Success" >&2; exit 1 ;;
  esac
else
  echo "installing via pm install -r ..."
  RESULT="$("${ADB[@]}" shell pm install -r "$DEVICE_PATH")"
  echo "$RESULT"
  case "$RESULT" in
    *Success*) ;;
    *) echo "error: pm install did not report Success" >&2; exit 1 ;;
  esac
fi

# --- verify on device -----------------------------------------------------
if [ -z "$PKG" ]; then
  echo "installed (package name unverified — no aapt on host)"
else
  PATHS="$("${ADB[@]}" shell pm path "$PKG" || true)"
  echo "pm path $PKG: $PATHS"
  if [ -z "$PATHS" ]; then
    echo "error: package $PKG not present after install" >&2
    exit 1
  fi
  "${ADB[@]}" shell dumpsys package "$PKG" | grep -m1 'versionName=' || true
fi

if [ "$KEEP" != "1" ]; then
  "${ADB[@]}" shell rm -f "$DEVICE_PATH" >/dev/null 2>&1 || true
fi
echo "OK: $APK_NAME installed via --$MODE"
