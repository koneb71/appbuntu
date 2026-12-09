#!/usr/bin/env bash
# One-time release setup. Creates the two signing keys OUTSIDE the repository, stores them as secrets in the GitHub
# "release" environment, and drops the minisign public key into keys/ for you to commit.
#
#   tools/release/setup-release.sh
#
# You are asked for two passwords (image-signing key, APK keystore). They are read without echo, handed to minisign,
# keytool and `gh secret set` on stdin or through the environment, and never written to disk or printed.
# Re-running is safe: existing keys are kept and only the secrets are refreshed.
#
# Env:
#   APPBUNTU_KEY_DIR   where the secret key and keystore live (default ~/.appbuntu-release, mode 700). Back it up.
#   GITHUB_REPOSITORY  owner/name (default: the origin of this checkout)
#   APPBUNTU_CERT_DN   distinguished name inside the APK certificate (default "CN=appbuntu"); it is public
#   APPBUNTU_ENV_REVIEW=0   create the environment without the "required reviewer" approval step
#   APPBUNTU_SETUP_DRY_RUN=1  make the keys but only print the GitHub calls
#   APPBUNTU_MINISIGN_PASSWORD / APPBUNTU_KEYSTORE_PASSWORD  skip the prompts (for a password manager CLI)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; REPO="${APPBUNTU_REPO_DIR:-$(cd "$HERE/../.." && pwd)}"
KEY_DIR="${APPBUNTU_KEY_DIR:-$HOME/.appbuntu-release}"
MS_KEY="$KEY_DIR/appbuntu-release.key"
MS_PUB="$REPO/keys/appbuntu-release.pub"
JKS="$KEY_DIR/appbuntu-release.jks"
ALIAS=appbuntu
ENV_NAME=release
DRY="${APPBUNTU_SETUP_DRY_RUN:-0}"

say() { printf '\033[1;34m== %s\033[0m\n' "$*"; }
die() { echo "setup-release.sh: $*" >&2; exit 1; }
for t in gh minisign keytool base64; do command -v "$t" >/dev/null || die "$t is not installed"; done

if [ "$DRY" = 1 ]; then SLUG="${GITHUB_REPOSITORY:-owner/appbuntu}"
else SLUG="${GITHUB_REPOSITORY:-$(cd "$REPO" && gh repo view --json nameWithOwner --jq .nameWithOwner)}"; fi
[ -n "$SLUG" ] || die "cannot tell which GitHub repository this is (set GITHUB_REPOSITORY=owner/name)"

# ask <variable> <label> <minimum length> [preset]: read a password twice without echo
ask() {
  local __var="$1" label="$2" min="$3" preset="${4:-}" a b
  if [ -n "$preset" ]; then a="$preset"
  else
    while :; do
      read -rsp "$label: " a; echo
      [ "${#a}" -ge "$min" ] || { echo "  at least $min characters, try again"; continue; }
      read -rsp "$label (again): " b; echo
      [ "$a" = "$b" ] && break
      echo "  the two entries differ, try again"
    done
  fi
  [ "${#a}" -ge "$min" ] || die "$label must be at least $min characters"
  printf -v "$__var" '%s' "$a"
}

# secret <name>: store stdin as a secret of the release environment
secret() {
  if [ "$DRY" = 1 ]; then cat >/dev/null; echo "  (dry run) gh secret set $1 --env $ENV_NAME --repo $SLUG"
  else gh secret set "$1" --env "$ENV_NAME" --repo "$SLUG" >/dev/null && echo "  set $1"; fi
}

umask 077
mkdir -p "$KEY_DIR"; chmod 700 "$KEY_DIR"

say "GitHub environment '$ENV_NAME' in $SLUG"
if [ "$DRY" = 1 ]; then echo "  (dry run) gh api -X PUT repos/$SLUG/environments/$ENV_NAME"
elif [ "${APPBUNTU_ENV_REVIEW:-1}" = 1 ]; then
  uid="$(gh api user --jq .id)"
  printf '{"reviewers":[{"type":"User","id":%s}],"prevent_self_review":false}' "$uid" |
    gh api -X PUT "repos/$SLUG/environments/$ENV_NAME" --input - >/dev/null
  echo "  ready; every release run waits for your approval on its Actions page"
else
  gh api -X PUT "repos/$SLUG/environments/$ENV_NAME" >/dev/null
  echo "  ready (no approval step)"
fi

say "Image-signing key (minisign, Ed25519)"
if [ -f "$MS_KEY" ]; then
  [ -f "$MS_PUB" ] || die "$MS_KEY exists but $MS_PUB does not; restore the .pub from your backup or move the old key away"
  echo "  keeping the existing key $MS_KEY"
  ask MS_PW "Password of the existing image-signing key" 1 "${APPBUNTU_MINISIGN_PASSWORD:-}"
else
  [ ! -f "$MS_PUB" ] || die "$MS_PUB exists but its secret key $MS_KEY does not; restore the key or remove the .pub"
  ask MS_PW "New password for the image-signing key" 12 "${APPBUNTU_MINISIGN_PASSWORD:-}"
  # -E: classic Ed25519. minisign 2.x defaults to a post-quantum key the app cannot verify; 0.x has no -E.
  eflag=(-E); case "$(minisign -v 2>&1)" in *"minisign 0."*) eflag=() ;; esac
  printf '%s\n%s\n' "$MS_PW" "$MS_PW" |
    minisign -G ${eflag[@]+"${eflag[@]}"} -p "$MS_PUB" -s "$MS_KEY" -c "appbuntu release key $(date +%Y-%m)" >/dev/null 2>&1 ||
    die "minisign could not create the key pair"
  chmod 600 "$MS_KEY"; chmod 644 "$MS_PUB"
  echo "  wrote $MS_KEY and keys/$(basename "$MS_PUB")"
fi
[ "$(sed -n 2p "$MS_PUB" | base64 -d 2>/dev/null | head -c 2)" = "Ed" ] || die "$MS_PUB is not an Ed25519 key"
# Prove the password opens the key before it becomes a secret.
probe="$(mktemp)"; trap 'rm -f "$probe" "$probe.minisig"' EXIT
echo probe > "$probe"
if ! { printf '%s\n' "$MS_PW" | minisign -S -s "$MS_KEY" -m "$probe" -x "$probe.minisig" >/dev/null 2>&1 &&
       minisign -Vq -m "$probe" -x "$probe.minisig" -p "$MS_PUB"; }; then
  die "that password does not open $MS_KEY, or the key does not match $MS_PUB"
fi
secret MINISIGN_KEY < "$MS_KEY"
printf '%s' "$MS_PW" | secret MINISIGN_PASSWORD
unset MS_PW

say "APK signing keystore"
if [ -f "$JKS" ]; then
  echo "  keeping the existing keystore $JKS"
  ask KS_PW "Password of the existing keystore" 6 "${APPBUNTU_KEYSTORE_PASSWORD:-}"
else
  ask KS_PW "New password for the APK keystore" 12 "${APPBUNTU_KEYSTORE_PASSWORD:-}"
  APPBUNTU_KS_PW="$KS_PW" keytool -genkeypair -keystore "$JKS" -storetype PKCS12 -alias "$ALIAS" \
    -keyalg RSA -keysize 4096 -validity 10000 -dname "${APPBUNTU_CERT_DN:-CN=appbuntu}" \
    -storepass:env APPBUNTU_KS_PW -keypass:env APPBUNTU_KS_PW >/dev/null 2>&1 || die "keytool could not create $JKS"
  chmod 600 "$JKS"
  echo "  wrote $JKS"
fi
APPBUNTU_KS_PW="$KS_PW" keytool -list -keystore "$JKS" -alias "$ALIAS" -storepass:env APPBUNTU_KS_PW >/dev/null 2>&1 ||
  die "that password does not open $JKS (or it has no '$ALIAS' entry)"
base64 < "$JKS" | tr -d '\n' | secret APK_KEYSTORE_BASE64
printf '%s' "$KS_PW" | secret APK_KEYSTORE_PASSWORD
printf '%s' "$ALIAS" | secret APK_KEY_ALIAS
printf '%s' "$KS_PW" | secret APK_KEY_PASSWORD
unset KS_PW

VERSION_NAME="$(sed -n 's/^[[:space:]]*versionName = "\(.*\)"/\1/p' "$REPO/app/build.gradle.kts" 2>/dev/null || true)"
IMAGES_TAG="images-v$(date +%Y.%m.%d)"
say "Done"
cat <<TXT
Back up $KEY_DIR and both passwords now (password manager plus an offline copy).
Losing the image key locks shipped apps out of new images; losing the keystore means no app updates.

Next, from $REPO:
  1. Commit keys/appbuntu-release.pub and push main.
  2. Images first:  git tag $IMAGES_TAG            then push that tag (signs and publishes the Ubuntu image).
  3. Then the app:  git tag v${VERSION_NAME:-<versionName>}            then push that tag (builds the signed APK).
Each tag starts a workflow that pauses for approval: open the run under Actions and press "Review deployments".
TXT
