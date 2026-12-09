#!/usr/bin/env bash
# Signs every *.manifest.json and latest.json in an output directory with minisign (one <file>.minisig each).
#
#   images/scripts/sign.sh [images/out]
#
# Env:
#   MINISIGN_KEY       path to the secret key (default keys/appbuntu-release.key, which is git-ignored and must never
#                      be committed; CI writes the secret to $RUNNER_TEMP and points this here)
#   MINISIGN_PASSWORD  the key's password; leave unset/empty for a key generated with `minisign -G -W`
#   MINISIGN_PUB       public key to verify the fresh signatures against (default keys/appbuntu-release.pub);
#                      when the file is missing the self-check is skipped with a warning
#   IMAGE_VERSION      goes into the trusted comment (default dev)
#
# The trusted comment is "appbuntu <version> <file name> <utc time>" and is covered by the signature, so the app can
# tell which release a signature belongs to. Manual check of a published index:
#   minisign -Vm latest.json -p keys/appbuntu-release.pub
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; REPO="$(cd "$HERE/../.." && pwd)"
DIR="${1:-$REPO/images/out}"
KEY="${MINISIGN_KEY:-$REPO/keys/appbuntu-release.key}"
PUB="${MINISIGN_PUB:-$REPO/keys/appbuntu-release.pub}"
VERSION="${IMAGE_VERSION:-dev}"

die() { echo "sign.sh: $*" >&2; exit 1; }
command -v minisign >/dev/null || die "minisign is not installed (brew install minisign / apt-get install minisign)"
[ -d "$DIR" ] || die "no such directory: $DIR"
[ -f "$KEY" ] || die "secret key not found: $KEY (set MINISIGN_KEY; see keys/README.md)"

if [ -f "$PUB" ]; then
  # The app verifies Ed25519 only (minisign >= 2.0 generates SLH-DSA keys unless -E is given, and those write .minisig2).
  alg="$(sed -n '2p' "$PUB" | base64 -d 2>/dev/null | head -c 2 || true)"
  [ "$alg" = "Ed" ] || die "$PUB is not an Ed25519 minisign key (generate it with: minisign -G -E ...; see keys/README.md)"
fi

shopt -s nullglob
files=("$DIR"/*.manifest.json)
[ -f "$DIR/latest.json" ] && files+=("$DIR/latest.json")
[ ${#files[@]} -gt 0 ] || die "nothing to sign in $DIR (run tools/release/make-latest-json.py first)"

for f in "${files[@]}"; do
  comment="appbuntu $VERSION $(basename "$f") $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  rm -f "$f.minisig"
  # minisign reads the password from stdin when it is not a terminal; an unencrypted key ignores the line.
  printf '%s\n' "${MINISIGN_PASSWORD:-}" | minisign -S -s "$KEY" -m "$f" -t "$comment" -x "$f.minisig" >/dev/null
  [ -s "$f.minisig" ] || die "minisign produced no signature for $f"
  if [ -f "$PUB" ]; then
    minisign -Vq -m "$f" -x "$f.minisig" -p "$PUB" || die "$f: fresh signature does not verify against $PUB (wrong key?)"
    echo "signed   $(basename "$f")  (verified with $(basename "$PUB"))"
  else
    echo "signed   $(basename "$f")  (WARNING: $PUB missing, self-check skipped)" >&2
  fi
done
