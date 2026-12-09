# Third-party components

Everything appbuntu ships or downloads that it did not write, with licenses. Module-level files hold the details for
the native and web pieces: `backend-proot/THIRD_PARTY.md` (proot, talloc, libandroid-shmem) and
`desktop-vnc/THIRD_PARTY.md` (noVNC, pako).

## In the APK

| Component | Version | License | Where | Notes |
|---|---|---|---|---|
| PRoot (Termux fork) — `libproot.so`, `libloader.so` | 5.1.107.104 | GPL-2.0 | `backend-proot/src/main/jniLibs/arm64-v8a` | exec'd as a separate process, not linked into the app. Complete corresponding source, build script and patches: `tools/proot` (`tools/proot/third_party/proot.zip`, `tools/proot/build.sh`), published with every release of this repository (GPL-2.0 §3). |
| talloc | 2.5.0 | LGPL-3.0-or-later | statically linked into `libproot.so` | source in `tools/proot/third_party/talloc.tar.gz` |
| libandroid-shmem | git (see `tools/proot/versions.env`) | MIT | statically linked into `libproot.so` | source in `tools/proot/third_party/shmem.zip` |
| noVNC | 1.7.0 | MPL-2.0 | `desktop-vnc/src/main/assets/novnc/core` | unmodified; `desktop-vnc/src/main/assets/novnc/LICENSE.txt` |
| pako (noVNC vendor dependency) | bundled with noVNC 1.7.0 | MIT | `desktop-vnc/src/main/assets/novnc/vendor/pako` | |
| Bouncy Castle (`bcprov-jdk18on`) | 1.87 | MIT-style Bouncy Castle License | `core-assets` | Ed25519 + BLAKE2b for minisign verification |
| OkHttp | 5.5.1 | Apache-2.0 | `core-assets` | resumable downloads |
| Apache Commons Compress | 1.28.0 | Apache-2.0 | `core-assets` | tar extraction |
| zstd-jni | 1.5.7-29 | BSD-2-Clause | `core-assets` | bundles zstd (BSD-3-Clause) |
| HiddenApiBypass | 6.1 | Apache-2.0 | `backend-avf` | reaches the hidden `android.system.virtualmachine` API |
| Kotlin stdlib, kotlinx.coroutines, kotlinx.serialization | see `gradle/libs.versions.toml` | Apache-2.0 | all modules | |
| AndroidX (core, activity, lifecycle, datastore, webkit, Compose, Material 3) | see `gradle/libs.versions.toml` | Apache-2.0 | `app` and modules | |

## Downloaded at first run (guest images, built by `images/`)

| Component | Version | License | Notes |
|---|---|---|---|
| Ubuntu 24.04 LTS (Ubuntu Base, arm64) | pinned in `images/versions.env` | each package under its own license (`/usr/share/doc/<pkg>/copyright` inside the image); mostly GPL, LGPL, MIT, BSD | "Ubuntu" is a trademark of Canonical Ltd.; appbuntu is not affiliated with or endorsed by Canonical. Images are rebuilt from Canonical's published tarball plus apt packages from `ports.ubuntu.com`; no Ubuntu artwork is used by the app. |
| ttyd (static arm64 binary) | 1.7.7 | MIT | `images/common/guest-tools`; its web page bundles **xterm.js** (MIT) and its addons |
| xterm.js (inside ttyd) | as bundled by ttyd 1.7.7 | MIT | the app injects `terminal/src/main/assets/js/android-ime-fix.js` into that page; the fix is appbuntu's own code |
| TigerVNC (Xvnc), the `novnc` / websockify packages, XFCE, and the rest of `images/common/pkglists/desktop.txt` | Ubuntu 24.04 packages | per package (TigerVNC GPL-2.0, websockify LGPL-3.0, XFCE GPL-2.0/LGPL-2.1) | installed with apt inside the image; the guest's `novnc` package provides websockify, while the page the app shows comes from the APK's own noVNC copy |
| appbuntu guest tools (`appbuntu-guest-tools`, `appbuntu-desktop` debs) | `GUEST_TOOLS_VERSION` in `images/versions.env` | appbuntu's own | agent, service scripts, systemd units |

## Optional, not bundled

| Component | License | Notes |
|---|---|---|
| Shizuku | Apache-2.0 | separate app the user may install to perform the AVF permission grant without a computer. appbuntu only detects it (`<queries>` for `moe.shizuku.privileged.api`); the Shizuku API library is declared in `gradle/libs.versions.toml` for that integration but not compiled into the APK today. |
| minisign | ISC | used by the release pipeline on the build machine, not shipped; the app has its own verifier in `core-assets` |

## Source offer

Source for every GPL/LGPL component listed above is in this repository (`tools/proot/third_party`) and in the
Ubuntu archive for packages inside the guest image (`apt source <pkg>` from within the guest). Written requests for
source on physical media are honoured for three years from each release, per GPL-2.0 §3(b).
