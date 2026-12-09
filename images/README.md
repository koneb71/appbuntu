# Guest images

Builds the Ubuntu guests the appbuntu app downloads. Everything runs in one privileged arm64
container (`images/builder/Dockerfile`), so it behaves the same on a Mac with OrbStack/Docker Desktop
and on `ubuntu-24.04-arm` GitHub runners.

| Command | Output |
|---|---|
| `make proot` | `images/out/appbuntu-proot-ubuntu-24.04-arm64.tar.zst` + `.manifest.json` (budget 400 MB) |
| `make test-proot` | extracts the tarball under proot in a container, checks ttyd auth, agent, and (with `--desktop`) XFCE over noVNC |
| `make test-proot-desktop` | the same with `--desktop` |
| `make avf` | AVF kernel + initrd + ext4 root image (milestone M4, not yet implemented) |
| `make latest-json IMAGE_VERSION=… [BASE_URL=…]` | `images/out/latest.json` (`tools/release/make-latest-json.py`) with `manifest_url` / `manifest_sig_url` per artifact |
| `make sign` | `scripts/sign.sh`: minisign `.minisig` for every `*.manifest.json` and `latest.json` (`MINISIGN_KEY`, `MINISIGN_PASSWORD`) |
| `make publish IMAGE_VERSION=…` | `scripts/publish.sh`: GitHub release `images-v<version>` with tarballs, manifests, signatures and `latest.json` |

CI (`.github/workflows/images.yml`) runs the build matrix and tests on every change here and, on `images-v*` tags,
signs and publishes from the protected `release` environment. Verify a published index with
`minisign -Vm latest.json -p keys/appbuntu-release.pub`.

Stages: `common/fetch-ubuntu-base.sh` (pins in `versions.env`) → `common/guest-tools/build-deb.sh`
(agent, ttyd, service scripts, systemd units) → `common/rootfs-base.sh` (shared stage 1, cached in
the `appbuntu-cache` Docker volume by a hash of its inputs) → `proot/build.sh` (fixups, tarball,
manifest).

## Guest contract

- `/usr/lib/appbuntu/proot/start.sh terminal|desktop` is what the app runs under proot. It stays in the
  foreground (proot `--kill-on-exit`) serving the agent on TCP 7680.
- ttyd on 127.0.0.1:7681, HTTP Basic auth `appbuntu:$APPBUNTU_TOKEN` (`-W` writable).
- Agent line protocol, one request per connection: `PING` → `PONG <bootid>`, `STATUS`,
  `START_DESKTOP WxH` → `OK`/`ERR …`, `RESIZE WxH`, `STOP_DESKTOP`, `SHUTDOWN`.
- Desktop: Xvnc `:1` on 5901 with VncAuth, password = first 8 characters of the token; websockify on
  6080 → 5901. Under AVF the same services sit behind vsock 7680/7681/7682.
- Config arrives as `APPBUNTU_*` env (proot) or `appbuntu.*=` kernel cmdline keys (AVF);
  `runtime-config` normalises both into `/run/appbuntu/env`.
