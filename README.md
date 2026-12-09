# appbuntu

Ubuntu on Android as a sideloaded APK: a terminal and an XFCE desktop into a real Ubuntu 24.04 arm64 system,
with two runtimes behind one interface.

| Backend | How | Needs | Status |
|---|---|---|---|
| **AVF** | Real Ubuntu kernel in a protected-KVM virtual machine via the Android Virtualization Framework (what Google's own Terminal app uses) | Android 16+, AVF enabled (Pixel 6+; many Samsung/MediaTek builds lack it), a one-time `adb shell pm grant` or Shizuku grant of two system permissions | detection + grant flow done (M3): requirement rows, adb commands with copy buttons, "Grant with Shizuku", on-device stub linkage test; VM boot (M4) in progress |
| **proot** | Ubuntu rootfs run under user-space syscall translation, like UserLAnd / Andronix | any arm64 phone, Android 8+, no root, no setup | terminal (M1) and desktop (M2) working on an Android 16 arm64 emulator |

The terminal is `ttyd` running in the guest, shown in a WebView. The desktop is Xvnc + XFCE in the guest, shown
through noVNC. Android soft keyboards feed xterm.js through the IME path, where stock xterm.js doubles or drops
characters typed quickly; `terminal/src/main/assets/js/android-ime-fix.js` is injected into the ttyd page to fix that. Guest images are built by `images/` and downloaded from GitHub Releases on first run, verified with
sha256 and a minisign signature.

## Build

Android Studio with SDK platform 37 and JDK 21, or:

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`gradle.properties` points `org.gradle.java.home` at Android Studio's bundled JDK; override it in
`~/.gradle/gradle.properties` if yours lives elsewhere.

## Developer loop for the image

```bash
make proot                                   # builds images/out/appbuntu-proot-ubuntu-24.04-arm64.tar.zst
(cd images/out && python3 -m http.server 8000)
adb reverse tcp:8000 tcp:8000
```

Then in the app: Settings → manifest URL `http://127.0.0.1:8000/latest.json`, enable "Skip signature check"
(debug builds only), and use Download. `tools/release/make-latest-json.py images/out` writes the `latest.json` the app reads.

## Releases

Two kinds of tags, two workflows, one protected `release` environment (approval required, holds the secrets):

| Tag | Workflow | Produces |
|---|---|---|
| `images-v<YYYY.MM.DD>` | `.github/workflows/images.yml` | guest images built on arm64 runners, `make test-proot` (+ desktop), then `latest.json` and every `*.manifest.json` signed with minisign and published as the **latest** release, which is what the app fetches at `releases/latest/download/latest.json` |
| `v<versionName>` | `.github/workflows/release.yml` | unit tests, release APK signed with the keystore from the environment, `apksigner verify`, release with `appbuntu-v*.apk` + `SHA256SUMS` (not marked latest) |

First release: run `tools/release/setup-release.sh` once. It creates the image-signing key and the APK keystore outside
the repository, stores them as secrets of the `release` environment and writes `keys/appbuntu-release.pub` for you to
commit. Then push an `images-v*` tag, and after it is published a `v*` tag.

Locally: `make latest-json sign publish IMAGE_VERSION=2026.12.09` after `make proot`, with `MINISIGN_KEY` /
`MINISIGN_PASSWORD` exported. Release builds of the app verify signatures unconditionally against the keys bundled
from `keys/*.pub`; `keys/README.md` covers generating, backing up and rotating the key. Manual check of a published index:

```bash
minisign -Vm latest.json -p keys/appbuntu-release.pub
```

Device test results go in `docs/compatibility.md`.

## AVF grant (Pixel-class devices)

```bash
adb shell pm grant dev.appbuntu android.permission.MANAGE_VIRTUAL_MACHINE
adb shell pm grant dev.appbuntu android.permission.USE_CUSTOM_VIRTUAL_MACHINE
adb shell settings put global hidden_api_blacklist_exemptions 'Landroid/system/virtualmachine/'
adb shell am force-stop dev.appbuntu
```

The app shows exactly these commands, with copy buttons, when a step is missing. With [Shizuku](https://shizuku.rikka.app/)
running and appbuntu authorised, the **Grant with Shizuku** button on the AVF card runs the same commands on the phone.
Device notes and troubleshooting: [docs/compatibility.md](docs/compatibility.md).

The hidden `android.system.virtualmachine` API is compiled against hand-written signatures in `avf-stubs/`;
`./gradlew :backend-avf:connectedDebugAndroidTest` checks every one of them against the connected device's framework
(skipped on devices without AVF) and `./gradlew :backend-avf:verifyAvfIsolation` fails the build if any class outside
`backend-avf/.../impl/` references that API.

## Layout

```
app/            Compose UI, foreground Service, Shizuku grant helper
core-runtime/   Backend contracts, RuntimeController, loopback proxy, agent client, settings
core-assets/    latest.json + minisign verification, resumable download, tar.zst extraction
backend-proot/  proot launcher; libproot.so + libloader.so (GPL-2.0, see THIRD_PARTY.md)
backend-avf/    AVF probe (reflection only) and, under impl/, the VM host
avf-stubs/      compileOnly signatures of the hidden android.system.virtualmachine API
terminal/       ttyd WebView + extra keys row
desktop-vnc/    noVNC WebView
images/         guest image pipeline (Docker, same on a Mac and on ubuntu-24.04-arm runners)
tools/proot/    NDK build of proot
```

## License

appbuntu's own code is licensed under the Apache License 2.0, see `LICENSE`. Bundled third-party components keep
their own licenses: proot is GPL-2.0 and runs as a separate process, talloc is LGPL-3.0-or-later, noVNC is MPL-2.0.

Third-party licenses: `THIRD_PARTY.md` (everything, aggregated), with details in `backend-proot/THIRD_PARTY.md`
(proot, talloc, libandroid-shmem) and `desktop-vnc/THIRD_PARTY.md` (noVNC).
