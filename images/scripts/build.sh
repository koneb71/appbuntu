#!/usr/bin/env bash
# Orchestrates the stages inside the builder container. Stages: proot (more later).
set -euo pipefail
cd /work
# shellcheck disable=SC1091
source images/versions.env
# shellcheck disable=SC1091
source images/common/lib.sh
# BUILD lives in the Docker volume: bind mounts from macOS refuse mknod/chown.
export CACHE=/cache BUILD=/cache/build OUT=/work/images/out
mkdir -p "$CACHE" "$BUILD" "$OUT"
for stage in "$@"; do
  case "$stage" in
    proot)
      images/common/fetch-ubuntu-base.sh
      images/common/guest-tools/build-deb.sh
      images/common/rootfs-base.sh
      images/proot/build.sh
      ;;
    *) die "unknown stage $stage" ;;
  esac
done
log "done: $*"
