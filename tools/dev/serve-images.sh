#!/usr/bin/env bash
# Developer loop: serve images/out to a connected device/emulator as http://127.0.0.1:8000/latest.json.
# In the app's Settings set the manifest URL to that address and enable "skip signature check".
set -euo pipefail
REPO="$(cd "$(dirname "$0")/../.." && pwd)"
PORT="${PORT:-8000}"
python3 "$REPO/tools/release/make-latest-json.py" "$REPO/images/out"
adb reverse "tcp:$PORT" "tcp:$PORT"
# Debug builds accept this broadcast (app/src/debug): point the app at the local manifest and skip minisign.
adb shell am broadcast -a dev.appbuntu.DEBUG_SETTINGS -n dev.appbuntu/.debug.DebugSettingsReceiver \
  --es manifest_url "http://127.0.0.1:$PORT/latest.json" --ez skip_sig true --ez wifi_only false >/dev/null || true
echo "serving $REPO/images/out on device port $PORT (Ctrl-C to stop)"
cd "$REPO/images/out" && exec python3 -m http.server "$PORT" --bind 127.0.0.1
