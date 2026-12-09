#!/usr/bin/env bash
# Builds proot (Termux fork 5.1.107.104), its loader, static talloc and libandroid-shmem for arm64 Android
# with the NDK, and drops them into src/main/jniLibs/arm64-v8a as lib*.so so Android's
# PackageManager extracts them into nativeLibraryDir, where exec() is still allowed on targetSdk 29+.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"; MOD="$HERE"
TP="$MOD/third_party"
OUT="$REPO/backend-proot/src/main/jniLibs/arm64-v8a"
BUILD="$TP/build"
API=26
NDK="${ANDROID_NDK_HOME:-$HOME/Library/Android/sdk/ndk/28.2.13676358}"
HOST_TAG="$(ls "$NDK/toolchains/llvm/prebuilt" | head -1)"
TC="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
export CC="$TC/aarch64-linux-android${API}-clang"
export AR="$TC/llvm-ar"
export STRIP="$TC/llvm-strip"
export OBJCOPY="$TC/llvm-objcopy"
export OBJDUMP="$TC/llvm-objdump"
export RANLIB="$TC/llvm-ranlib"
PAGE_FLAGS="-Wl,-z,max-page-size=16384"
PROOT_SRC="$TP/proot-5.1.107.104"
TALLOC_SRC="$TP/talloc-2.5.0"
SHMEM_SRC="$TP/libandroid-shmem-master"
# sources are committed as archives; unpack them on first use
[ -d "$PROOT_SRC" ] || unzip -q "$TP/proot.zip" -d "$TP"
[ -d "$TALLOC_SRC" ] || tar -xzf "$TP/talloc.tar.gz" -C "$TP"
[ -d "$SHMEM_SRC" ] || unzip -q "$TP/shmem.zip" -d "$TP"
mkdir -p "$BUILD/include/sys" "$BUILD/lib" "$BUILD/bin" "$OUT"
ln -sf "$TC/llvm-readelf" "$BUILD/bin/readelf"
export PATH="$BUILD/bin:$PATH"

echo "== talloc (static)"
if [ ! -f "$BUILD/lib/libtalloc.a" ]; then
  pushd "$TALLOC_SRC" >/dev/null
  cat > cross-answers.txt <<'ANS'
Checking uname sysname type: "Linux"
Checking uname machine type: "dontcare"
Checking uname release type: "dontcare"
Checking uname version type: "dontcare"
Checking simple C program: OK
building library support: OK
Checking for large file support: OK
Checking for -D_FILE_OFFSET_BITS=64: OK
Checking for WORDS_BIGENDIAN: OK
Checking for C99 vsnprintf: OK
Checking for HAVE_SECURE_MKSTEMP: OK
rpath library support: OK
-Wl,--version-script support: FAIL
Checking correct behavior of strtoll: OK
Checking correct behavior of strptime: OK
Checking for HAVE_IFACE_GETIFADDRS: OK
Checking for HAVE_IFACE_IFCONF: OK
Checking for HAVE_IFACE_IFREQ: OK
Checking getconf LFS_CFLAGS: OK
Checking for large file support without additional flags: OK
Checking for working strptime: OK
Checking for HAVE_SHARED_MMAP: OK
Checking for HAVE_MREMAP: OK
Checking for HAVE_INCOHERENT_MMAP: OK
Checking getconf large file support flags work: OK
ANS
  PYTHON=python3 ./configure --prefix=/usr --disable-rpath --disable-python --cross-compile --cross-answers=cross-answers.txt
  make -j8
  "$AR" rcu "$BUILD/lib/libtalloc.a" bin/default/talloc*.o $(ls bin/default/lib/replace/*.o | grep -v testsuite)
  cp talloc.h "$BUILD/include/"
  popd >/dev/null
fi

echo "== libandroid-shmem (static)"
if [ ! -f "$BUILD/lib/libandroid-shmem.a" ]; then
  pushd "$SHMEM_SRC" >/dev/null
  "$CC" -fpic -std=c11 -O2 -Wall -D_PATH_TMP='"/data/data/dev.appbuntu/files/proot/tmp/"' -c shmem.c -o shmem.o
  "$AR" rcu "$BUILD/lib/libandroid-shmem.a" shmem.o
  cp shm.h "$BUILD/include/sys/shm.h"
  popd >/dev/null
fi

echo "== proot + loader"
pushd "$PROOT_SRC/src" >/dev/null
# newer clang rejects implicit declarations; this file forgot <string.h>
grep -q "<string.h>" extension/ashmem_memfd/ashmem_memfd.c || sed -i "" "1s|^|#include <string.h>\n|" extension/ashmem_memfd/ashmem_memfd.c
make -f GNUmakefile distclean >/dev/null 2>&1 || true
CPPFLAGS="-I$BUILD/include -DARG_MAX=131072 -DVERSION=\\\"5.1.107.104-appbuntu\\\"" \
CFLAGS="-fPIE" \
LDFLAGS="-L$BUILD/lib -llog -landroid -pie $PAGE_FLAGS" \
PROOT_UNBUNDLE_LOADER=/__appbuntu_set_PROOT_LOADER_env__ \
make -f GNUmakefile -j8 V=0 \
  CC="$CC" LD="$CC" STRIP="$STRIP" OBJCOPY="$OBJCOPY" OBJDUMP="$OBJDUMP" \
  PROOT_WITH_LIBANDROID_SHMEM=true HAS_LOADER_32BIT= \
  proot loader/loader
"$STRIP" proot -o "$OUT/libproot.so"
"$STRIP" loader/loader -o "$OUT/libloader.so"
popd >/dev/null

echo "== result"
ls -la "$OUT"
file "$OUT"/* 2>/dev/null || true
"$TC/llvm-readelf" -l "$OUT/libproot.so" | grep -E 'LOAD|INTERP|Align' | head -8
