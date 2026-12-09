#!/usr/bin/env bash
# Pack a rootfs the way the app expects: numeric owners, hardlinks dereferenced (the app extracts to
# a plain directory inside its sandbox), no xattrs, reproducible order and mtimes, zstd -19.
set -euo pipefail; cd /work
source images/common/lib.sh
R="${1:?rootfs}"; OUTF="${2:?out}"
log "packing $(basename "$OUTF")"
mkdir -p "$(dirname "$OUTF")"
tar --numeric-owner --hard-dereference --no-xattrs --sort=name --mtime="@${SOURCE_DATE_EPOCH:-1700000000}" \
    --owner=0 --group=0 --no-acls --no-selinux \
    --exclude='./proc/*' --exclude='./sys/*' --exclude='./dev/*' \
    -cf - -C "$R" . | zstd -19 -T0 -q -o "$OUTF.part" --force
mv "$OUTF.part" "$OUTF"
ls -la "$OUTF"
