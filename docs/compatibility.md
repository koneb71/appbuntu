# Device compatibility

Which backend works where. Fill a row in when you have tested on the device; keep "untested" otherwise.
`AVF` needs Android 16+ with the Android Virtualization Framework enabled by the vendor and the one-time grant
described in the README; `proot` needs only an arm64 CPU and Android 8+.

Status values: `works`, `works (notes)`, `fails`, `untested`.

| Device | SoC | Android | AVF available | AVF (pKVM VM) | proot terminal | proot desktop | Notes |
|---|---|---|---|---|---|---|---|
| Android emulator (arm64 system image) | virtual | 16 | no | n/a | works | works | development baseline; emulator has no AVF |
| Pixel 6 / 6a / 6 Pro | Tensor G1 | 16 | expected (vendor Terminal app ships) | untested | untested | untested | |
| Pixel 7 / 8 / 9 / 10 series | Tensor G2–G5 | 16+ | expected | untested | untested | untested | |
| Samsung Galaxy (One UI 8+) | Exynos / Snapdragon | 16 | usually disabled | n/a | untested | untested | AVF card shows "not available" |
| Other Snapdragon 8-series devices | Snapdragon | 16 | varies by firmware | untested | untested | untested | |
| MediaTek Dimensity devices | Dimensity | 16 | varies by firmware | untested | untested | untested | |
| Any arm64 phone | any | 8–15 | no | n/a | untested | untested | proot only; see phantom-process note |

## Known constraints

- **Phantom process killer (Android 12+):** background proot processes may be killed; the app shows the
  `device_config` / `settings` commands that lift the limit. Record in Notes whether a device needed them.
- **proot desktop memory:** XFCE over noVNC needs roughly 1 GB free; devices with 4 GB RAM may get the desktop
  killed under memory pressure.
- **AVF:** besides the vendor enabling it, the kernel must allow non-protected VMs with a custom kernel
  (`USE_CUSTOM_VIRTUAL_MACHINE`). Devices that enable AVF but only allow Microdroid are "AVF available: partial".

## How to test a device

1. Install the release APK and open the capability screen: note the AVF card verdict.
2. Download the proot image, open the terminal, run `uname -a` and `apt update`.
3. Switch to Desktop, wait for XFCE, open a terminal emulator inside it.
4. Background the app for ten minutes, return: is the runtime still alive?
5. For AVF devices: perform the grant, start the VM, repeat steps 2–4.
