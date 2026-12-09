#!/usr/bin/env bash
# Stage 2 (proot): take the cached common rootfs, apply proot fixups, pack the tarball + manifest.
set -euo pipefail; cd /work
source images/versions.env; source images/common/lib.sh
H="$(inputs_hash)"; CACHED="$CACHE/common-rootfs-$H.tar"
[ -f "$CACHED" ] || die "stage 1 cache $CACHED missing"
R="$BUILD/rootfs-proot"; rm -rf "$R"; mkdir -p "$R"
log "stage 2 (proot): unpacking common rootfs"
tar --numeric-owner -xpf "$CACHED" -C "$R"
cp "$CACHE/packages-common-$H.txt" "$BUILD/packages-proot.txt"
images/proot/fixups.sh "$R"
images/proot/mktarball.sh "$R" "$OUT/appbuntu-proot-ubuntu-${UBUNTU_VERSION%.*}-arm64.tar.zst"
python3 images/scripts/manifest.py --backend proot --artifact "$OUT/appbuntu-proot-ubuntu-${UBUNTU_VERSION%.*}-arm64.tar.zst" \
  --budget-mb "$PROOT_BUDGET_MB" --packages "$BUILD/packages-proot.txt"
