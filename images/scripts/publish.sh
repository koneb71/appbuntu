#!/usr/bin/env bash
# Publishes a signed image set as a GitHub release for tag images-v<version>.
#
#   images/scripts/publish.sh images-v2026.12.09 [images/out]
#
# Uploads: *.tar.zst, *.manifest.json, *.minisig and latest.json. Requires that latest.json and every manifest already
# have a .minisig (run sign.sh first). Needs `gh` authenticated (GH_TOKEN in CI). GITHUB_REPOSITORY, when set, selects
# the repository (owner/name); otherwise gh uses the current checkout's origin.
#
# The image release is marked "latest" on purpose: the app fetches
# https://github.com/<owner>/<repo>/releases/latest/download/latest.json, so APK releases (release.yml) are created
# with --latest=false to keep that URL pointing at the newest image set. Re-running for an existing tag re-uploads
# the assets (--clobber).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; REPO="$(cd "$HERE/../.." && pwd)"
TAG="${1:?usage: publish.sh images-v<version> [dir]}"
DIR="${2:-$REPO/images/out}"

die() { echo "publish.sh: $*" >&2; exit 1; }
command -v gh >/dev/null || die "gh is not installed"
case "$TAG" in images-v*) ;; *) die "tag must look like images-v<version>, got '$TAG'" ;; esac
VERSION="${TAG#images-v}"
[ -d "$DIR" ] || die "no such directory: $DIR"

shopt -s nullglob
tarballs=("$DIR"/appbuntu-*-arm64.tar.zst "$DIR"/appbuntu-*-arm64.img.zst)
manifests=("$DIR"/*.manifest.json)
[ ${#tarballs[@]} -gt 0 ] || die "no image tarballs in $DIR"
[ -f "$DIR/latest.json" ] || die "$DIR/latest.json missing (tools/release/make-latest-json.py)"
[ -f "$DIR/latest.json.minisig" ] || die "$DIR/latest.json is not signed (images/scripts/sign.sh)"
for m in "${manifests[@]}"; do [ -f "$m.minisig" ] || die "$m is not signed (images/scripts/sign.sh)"; done
assets=("${tarballs[@]}" "${manifests[@]}" "$DIR"/*.minisig "$DIR/latest.json")

repo_args=()
[ -n "${GITHUB_REPOSITORY:-}" ] && repo_args=(-R "$GITHUB_REPOSITORY")

notes="$(mktemp)"; trap 'rm -f "$notes"' EXIT
{
  echo "Guest images $VERSION for the appbuntu app. The app downloads these itself; you normally do not need to."
  echo
  echo "| File | Size | sha256 |"
  echo "|---|---|---|"
  for t in "${tarballs[@]}"; do
    size=$(( $(stat -c %s "$t" 2>/dev/null || stat -f %z "$t") / 1048576 ))
    sum=$(sha256sum "$t" 2>/dev/null | cut -c1-64 || shasum -a 256 "$t" | cut -c1-64)
    echo "| $(basename "$t") | ${size} MB | \`$sum\` |"
  done
  echo
  echo "Manual verification of the index this release publishes:"
  echo
  echo '```'
  echo "minisign -Vm latest.json -p keys/appbuntu-release.pub"
  echo '```'
} > "$notes"

if gh release view "$TAG" "${repo_args[@]}" >/dev/null 2>&1; then
  echo "release $TAG exists; re-uploading ${#assets[@]} assets"
  gh release upload "$TAG" "${repo_args[@]}" --clobber "${assets[@]}"
else
  gh release create "$TAG" "${repo_args[@]}" --verify-tag --latest --title "Guest images $VERSION" --notes-file "$notes" "${assets[@]}"
fi
echo "published $TAG: $(printf '%s\n' "${assets[@]}" | xargs -n1 basename | tr '\n' ' ')"
