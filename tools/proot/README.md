# tools/proot

Builds the `proot` executable and its loader for arm64 Android and drops them into
`backend-proot/src/main/jniLibs/arm64-v8a/` as `libproot.so` and `libloader.so`.

```bash
tools/proot/build.sh          # needs the Android NDK from versions.env under ~/Library/Android/sdk/ndk
```

What it produces (verified 2026-12-08):

```
libproot.so:  ELF 64-bit LSB pie executable, ARM aarch64, dynamically linked (libc, libdl, liblog, libandroid only),
              LOAD segments aligned 0x4000 (16 KB pages), talloc and libandroid-shmem linked statically
libloader.so: ELF 64-bit LSB executable, ARM aarch64, statically linked
```

Smoke test on a device or emulator (no rootfs needed; `/data/local/tmp` allows exec):

```bash
adb push backend-proot/src/main/jniLibs/arm64-v8a/libproot.so backend-proot/src/main/jniLibs/arm64-v8a/libloader.so /data/local/tmp/
adb shell 'chmod 755 /data/local/tmp/lib*.so; mkdir -p /data/local/tmp/fakeroot /data/local/tmp/ptmp'
adb shell 'PROOT_LOADER=/data/local/tmp/libloader.so PROOT_TMP_DIR=/data/local/tmp/ptmp /data/local/tmp/libproot.so --version'
adb shell 'PROOT_LOADER=/data/local/tmp/libloader.so PROOT_TMP_DIR=/data/local/tmp/ptmp /data/local/tmp/libproot.so \
  -0 -r /data/local/tmp/fakeroot -b /system -b /dev -b /proc -b /apex -b /linkerconfig -b /sys /system/bin/sh -c "id; uname -a"'
```

Runtime contract used by `backend-proot`: env `PROOT_LOADER=<nativeLibraryDir>/libloader.so`,
`PROOT_TMP_DIR=<files>/proot/tmp` (also hard-coded into libandroid-shmem), `PROOT_L2S_DIR=<rootfs>/.l2s`.
Licenses: see `backend-proot/THIRD_PARTY.md`.
