#!/usr/bin/env bash
set -euo pipefail
umask 022
export SOURCE_DATE_EPOCH="${SOURCE_DATE_EPOCH:-1700000000}"
export LC_ALL=C.UTF-8
# Unmount anything a failed stage left bound into a chroot.
cleanup() { for m in $(awk '$2 ~ "^/cache/build/" {print $2}' /proc/mounts | sort -r); do umount -l "$m" 2>/dev/null || true; done; }
trap cleanup EXIT
exec "$@"
