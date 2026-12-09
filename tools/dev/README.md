# Developer loop

| Script | What |
|---|---|
| `serve-images.sh` | Serves `images/out` to the connected device as `http://127.0.0.1:8000/latest.json` (adb reverse) and points a debug build at it via the `dev.appbuntu.DEBUG_SETTINGS` broadcast (manifest URL, signature check off, Wi-Fi-only off). |
| `ui.py` | `dump` / `tap <text>` over uiautomator, for scripted UI runs on an emulator. |
| `webview-devtools.py` | Chrome DevTools protocol client for the terminal/desktop WebViews (debug builds only): evaluate JS, take page screenshots. |

Typical M1/M2 check on an emulator:

```bash
make proot && make test-proot
tools/dev/serve-images.sh &
./gradlew :app:assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.appbuntu/.MainActivity   # Continue → Download and install → Start
adb forward tcp:17681 tcp:7681 && curl -i http://127.0.0.1:17681/   # 401 without the token
```

Logs: `adb logcat -s Appbuntu:V` (guest stdout is tagged `[guest]`, WebView consoles `[webview]`/`[novnc]`), and inside the
rootfs `adb shell run-as dev.appbuntu cat files/proot/rootfs/run/appbuntu/{ttyd,agent,vnc,desktop,novnc}.log`.
