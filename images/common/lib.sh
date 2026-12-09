# Shared helpers for the image build (sourced).
log() { printf '\033[1;34m== %s\033[0m\n' "$*" >&2; }
die() { printf '\033[1;31m!! %s\033[0m\n' "$*" >&2; exit 1; }
sha256_check() { # file expected
  local got; got="$(sha256sum "$1" | cut -d' ' -f1)"
  [ "$got" = "$2" ] || die "sha256 mismatch for $1: got $got expected $2"
}
# Run a command inside a rootfs with the pseudo filesystems bound. Usage: chroot_run <rootfs> cmd...
chroot_run() {
  local r="$1"; shift
  mkdir -p "$r/proc" "$r/sys" "$r/dev/pts" "$r/run"
  mountpoint -q "$r/proc" || mount -t proc proc "$r/proc"
  mountpoint -q "$r/sys" || mount --bind /sys "$r/sys"
  mountpoint -q "$r/dev/pts" || mount -t devpts devpts -o gid=5,mode=620,ptmxmode=666 "$r/dev/pts"
  cp -L /etc/resolv.conf "$r/etc/resolv.conf.build" && mv "$r/etc/resolv.conf.build" "$r/etc/resolv.conf"
  DEBIAN_FRONTEND=noninteractive LC_ALL=C.UTF-8 LANG=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    chroot "$r" "$@"
}
chroot_umount() {
  local r="$1"
  for m in "$r/dev/pts" "$r/sys" "$r/proc"; do mountpoint -q "$m" && umount -l "$m" || true; done
}
inputs_hash() { # hash of everything that feeds stage 1
  { cat images/versions.env; find images/common -type f ! -path '*/build/*' -print0 | sort -z | xargs -0 sha256sum; } | sha256sum | cut -c1-16
}
