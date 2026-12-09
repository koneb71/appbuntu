# Third-party components in backend-proot

## proot (libproot.so, libloader.so)

- Project: PRoot, Termux fork — https://github.com/termux/proot
- Version: 5.1.107.104 (archive: `tools/proot/third_party/proot.zip`)
- License: **GNU General Public License v2.0** (see `COPYING` inside `tools/proot/third_party/proot.zip`)
- Shipped as `src/main/jniLibs/arm64-v8a/libproot.so` (the `proot` executable) and `libloader.so` (its unbundled
  ELF loader). They are renamed `lib*.so` only so Android's package manager extracts them into
  `nativeLibraryDir`, the one place an app may `exec()` from on Android 10+.
- Build: `tools/proot/build.sh` reproduces both files with the Android NDK (version pins in `tools/proot/versions.env`).
  Patches: `#include <string.h>` added to `src/extension/ashmem_memfd/ashmem_memfd.c` (needed by current clang);
  `PROOT_UNBUNDLE_LOADER` set so the loader path comes from the `PROOT_LOADER` environment variable;
  `VERSION` string suffixed `-appbuntu`.
- Statically linked into libproot.so:
  - **talloc** 2.5.0 — https://talloc.samba.org — LGPL-3.0-or-later (`LICENSE` inside `tools/proot/third_party/talloc.tar.gz`)
  - **libandroid-shmem** — https://github.com/termux/libandroid-shmem — MIT. Built with
    `_PATH_TMP=/data/data/dev.appbuntu/files/proot/tmp/`, the app's proot temp directory.

Complete corresponding source for every GPL/LGPL component above is in `tools/proot/third_party/` and is published
with every release of this repository, which satisfies the source-offer requirement of GPL-2.0 section 3.
