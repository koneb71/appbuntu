#!/usr/bin/env bash
set -euo pipefail; cd /work
source images/versions.env; source images/common/lib.sh
f="$CACHE/$(basename "$UBUNTU_BASE_URL")"
if [ ! -f "$f" ]; then
  log "downloading $UBUNTU_BASE_URL"
  curl -fL --retry 3 -o "$f.part" "$UBUNTU_BASE_URL" && mv "$f.part" "$f"
fi
sha256_check "$f" "$UBUNTU_BASE_SHA256"
t="$CACHE/ttyd-$TTYD_VERSION.aarch64"
if [ ! -f "$t" ]; then
  log "downloading $TTYD_URL"
  curl -fL --retry 3 -o "$t.part" "$TTYD_URL" && mv "$t.part" "$t"
fi
sha256_check "$t" "$TTYD_SHA256"
log "inputs verified"
