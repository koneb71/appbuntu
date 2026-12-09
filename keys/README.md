# Release signing keys

Guest images are trusted only if `latest.json` (and each `*.manifest.json`) carries a minisign signature made with a
key whose public half is committed here. The APK embeds every `keys/*.pub` at build time, so adding or rotating a key
is a one-file change in this directory. **No secret key is ever committed**: `.gitignore` excludes `keys/*.key`, and
the secret lives only in your password manager and in the GitHub `release` environment.

## Shortcut

`tools/release/setup-release.sh` does everything in the next sections in one run: it creates the `release` environment,
generates both keys under `~/.appbuntu-release` (never inside the repository), asks for the two passwords without
echoing them, stores the six secrets and writes `keys/appbuntu-release.pub`. Re-running it keeps existing keys and only
refreshes the secrets. The manual steps below are what it automates.

## Generate the key pair (once, by the release owner)

The app verifies Ed25519 signatures (minisign's classic format). minisign 2.0 and later generate post-quantum SLH-DSA
keys by default, which the app cannot verify, so `-E` is required there (minisign 0.x has no `-E` and is Ed25519 only).

```bash
brew install minisign      # or: apt-get install minisign
minisign -G -E -p keys/appbuntu-release.pub -s ~/.minisign/appbuntu-release.key -c "appbuntu release key $(date +%Y-%m)"
```

Choose a strong password when asked. This writes:

| File | Where it goes |
|---|---|
| `keys/appbuntu-release.pub` | commit it. The build task in `core-assets` bundles every `keys/*.pub` into the APK as the trusted key list (`TRUSTED_PUBLIC_KEYS` in `AssetStore` reads it at runtime). |
| `~/.minisign/appbuntu-release.key` | never in the repo. Put its contents in the GitHub secret `MINISIGN_KEY` and the password in `MINISIGN_PASSWORD`, both in the protected `release` environment. |

Check the committed key is the right type before the first release:

```bash
sed -n 2p keys/appbuntu-release.pub | base64 -d | head -c 2   # must print: Ed
```

## Backup

Losing the secret key means no future image can be installed by already-shipped APKs until a new APK with a new public
key is released, so:

- Keep the `.key` file and its password in at least two places (password manager plus an offline copy).
- The key id (8 bytes, shown in the `.pub` comment) identifies which key signed what; note it with the backup.

## Rotation

Two keys can be trusted at the same time, which is what makes rotation painless:

1. Generate a new pair as above, named `keys/appbuntu-release-<year>.pub` (any `*.pub` in this directory is trusted).
2. Commit the new `.pub` next to the old one and ship an APK release (`v*` tag). Both keys are now trusted.
3. Update the `MINISIGN_KEY` / `MINISIGN_PASSWORD` secrets to the new key. Image releases (`images-v*`) are now signed
   with it; old APKs that still only know the old key keep working with the images they already have and will accept
   new images as soon as they update.
4. After the old key is retired, delete its `.pub` and ship another APK. Revoking a key is the same one-file change.

## Who verifies what

| Step | Where | Command |
|---|---|---|
| CI signs | `images.yml`, job `release` | `images/scripts/sign.sh images/out` with `MINISIGN_KEY` / `MINISIGN_PASSWORD` |
| CI self-check | same job | `minisign -Vm images/out/latest.json -p keys/appbuntu-release.pub` |
| App | `core-assets` `ManifestVerifier` | fetches `latest.json.minisig` and each `manifest_sig_url`, verifies against the embedded keys, rejects unsigned or foreign-key indexes. Release builds cannot skip this; debug builds can via Settings → "Skip signature check" for `tools/dev/serve-images.sh`. |
| You, manually | anywhere | `curl -LO https://github.com/<owner>/appbuntu/releases/latest/download/latest.json{,.minisig}` then `minisign -Vm latest.json -p keys/appbuntu-release.pub` |

## APK signing key (separate)

The APK itself is signed with an ordinary Android keystore, unrelated to minisign. `release.yml` reads it from the
`release` environment secrets `APK_KEYSTORE_BASE64` (the `.jks` file base64-encoded), `APK_KEYSTORE_PASSWORD`,
`APK_KEY_ALIAS` and `APK_KEY_PASSWORD`, and runs `apksigner verify --print-certs` on the result. To create one:

```bash
keytool -genkeypair -v -keystore appbuntu-release.jks -alias appbuntu -keyalg RSA -keysize 4096 -validity 10000
base64 -i appbuntu-release.jks | pbcopy     # -> APK_KEYSTORE_BASE64
```

Keystores (`*.jks`, `*.keystore`) are git-ignored. A locally built release APK is unsigned unless `APPBUNTU_KEYSTORE`
and the three `APPBUNTU_KEY*` variables are set; `app/build.gradle.kts` only attaches the signing config when they are.

## Release checklist

1. Images: push tag `images-v<YYYY.MM.DD>`; approve the `release` environment; check the release page and run the
   manual `minisign -Vm` check above. Image releases are marked "latest" so `releases/latest/download/latest.json`
   keeps resolving.
2. App: bump `versionCode` / `versionName` in `app/build.gradle.kts`, push tag `v<versionName>`; approve the
   environment; install the APK from the release page and download an image through it.
