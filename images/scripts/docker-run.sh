#!/usr/bin/env bash
# Runs images/scripts/build.sh inside the builder container. Usage: docker-run.sh [--build-only] <stage...>
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"
# shellcheck disable=SC1091
source "$REPO/images/versions.env"
TAG="appbuntu-builder:$(shasum -a 256 "$REPO/images/builder/Dockerfile" "$REPO/images/builder/entrypoint.sh" | shasum -a 256 | cut -c1-12)"
if ! docker image inspect "$TAG" >/dev/null 2>&1; then
  echo "== building $TAG"
  docker build --platform linux/arm64 --build-arg "BUILDER_IMAGE=$BUILDER_IMAGE" -t "$TAG" "$REPO/images/builder"
fi
[ "${1:-}" = "--build-only" ] && exit 0
exec docker run --rm --privileged --platform linux/arm64 \
  -e "IMAGE_VERSION=${IMAGE_VERSION:-dev}" -e "SOURCE_DATE_EPOCH=${SOURCE_DATE_EPOCH:-1700000000}" \
  -v "$REPO:/work" -v appbuntu-cache:/cache -w /work \
  "$TAG" /work/images/scripts/build.sh "$@"
