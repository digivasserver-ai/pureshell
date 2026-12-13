#!/bin/bash
# cross_uid_probe.sh — empirically verify abstract-socket cross-UID refusal.
#
# Starts the real SyncService (via the exported DashboardActivity, which
# starts the service), confirms @pureshell.sock is listening, then attempts
# an AF_UNIX abstract connect from this proot process (a different UID from
# the app). Expected on this build: EACCES (13) at connect, before auth.
# If connect succeeds, isolation is absent on this build and the probe
# reports the HTTP status instead — refuting the isolation claim is also a
# valid, recorded outcome (exit 1).
trap '' 36
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$APK" ]; then
  echo "building app-debug.apk ..."
  (cd "$ROOT" && gradle :app:assembleDebug >/dev/null 2>&1) || {
    echo "FAIL: could not build app-debug.apk" >&2; exit 2; }
fi

TARGET="$(/root/adb_main.sh --target)"
ADB=(adb -s "$TARGET")
echo "transport: $TARGET"

"${ADB[@]}" install -r "$APK" >/dev/null
"${ADB[@]}" shell am start -W -n \
  com.digivas.deepsync.pureshell/dev.lab.pureshell.deepsync.DashboardActivity >/dev/null 2>&1

FOUND=0
for _ in $(seq 1 20); do
  if "${ADB[@]}" shell 'cat /proc/net/unix' 2>/dev/null | grep -q '@pureshell.sock'; then
    FOUND=1; break
  fi
  sleep 0.5
done
if [ "$FOUND" != "1" ]; then
  echo "FAIL: @pureshell.sock not listening (SyncService did not start?)" >&2
  exit 2
fi
echo "listening: @pureshell.sock present in /proc/net/unix"

python3 - <<'PY'
import socket, sys
s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
s.settimeout(5)
try:
    s.connect('\0pureshell.sock')
except PermissionError as e:
    print(f"CROSS_UID_REFUSED EACCES errno={e.errno} (connect refused cross-UID on this build)")
    sys.exit(0)
except OSError as e:
    print(f"CONNECT_FAIL {type(e).__name__} errno={e.errno} {e}")
    sys.exit(2)
try:
    s.sendall(b'GET /health HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n')
    data = s.recv(4096)
    status = data.split(b'\r\n')[0].decode(errors='replace')
    print(f"CONNECT_OK unauthenticated status: {status}")
    print("RESULT: abstract socket reachable cross-UID; secret is the only barrier")
    sys.exit(1)
except OSError as e:
    print(f"POST_CONNECT_FAIL {type(e).__name__} errno={e.errno} {e}")
    sys.exit(2)
finally:
    s.close()
PY
