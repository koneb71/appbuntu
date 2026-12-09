#!/usr/bin/env bash
# Extracts a proot tarball in an arm64 Ubuntu container and runs it under the Termux proot fork the app
# ships (built for glibc from tools/proot/third_party), the same way the app does: --kill-on-exit,
# fake proc binds, env token. Checks ttyd auth and the agent; with --desktop also XFCE over noVNC.
# Usage: docker-proot-test.sh images/out/appbuntu-proot-ubuntu-24.04-arm64.tar.zst [--desktop]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; REPO="$(cd "$HERE/../../.." && pwd)"
TARBALL="${1:?tarball}"; shift || true
WANT_DESKTOP=0; [ "${1:-}" = "--desktop" ] && WANT_DESKTOP=1
# shellcheck disable=SC1091
source "$REPO/images/versions.env"
SRC="$(ls -d "$REPO"/tools/proot/third_party/proot-*/ | head -1)"
[ -d "$SRC/src" ] || { echo "proot source missing: unzip tools/proot/third_party/proot.zip first (tools/proot/build.sh does it)"; exit 1; }
TAG="appbuntu-proot-test:$(shasum -a 256 "$HERE/Dockerfile" | cut -c1-12)-$(basename "$SRC")"
if ! docker image inspect "$TAG" >/dev/null 2>&1; then
  echo "== building $TAG"
  docker build --platform linux/arm64 --build-arg "BUILDER_IMAGE=$BUILDER_IMAGE" -t "$TAG" -f "$HERE/Dockerfile" "$SRC"
fi
abs() { cd "$(dirname "$1")" && printf '%s/%s' "$PWD" "$(basename "$1")"; }
TARBALL="$(abs "$TARBALL")"
exec docker run --rm --platform linux/arm64 --security-opt seccomp=unconfined --cap-add SYS_PTRACE \
  -e "WANT_DESKTOP=$WANT_DESKTOP" -v "$TARBALL:/in/rootfs.tar.zst:ro" -v "$HERE/inside.sh:/t/inside.sh:ro" \
  "$TAG" bash /t/inside.sh
