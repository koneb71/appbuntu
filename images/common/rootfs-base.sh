#!/usr/bin/env bash
# Stage 1: the Ubuntu rootfs both backends share. Cached in $CACHE by a hash of its inputs.
set -euo pipefail; cd /work
source images/versions.env; source images/common/lib.sh
H="$(inputs_hash)"; CACHED="$CACHE/common-rootfs-$H.tar"
if [ -f "$CACHED" ]; then log "stage 1 cached ($H)"; exit 0; fi
R="$BUILD/rootfs-common"; rm -rf "$R"; mkdir -p "$R"
log "stage 1: extracting Ubuntu Base $UBUNTU_VERSION"
tar --numeric-owner -xpf "$CACHE/$(basename "$UBUNTU_BASE_URL")" -C "$R"
for n in "null c 1 3" "zero c 1 5" "full c 1 7" "random c 1 8" "urandom c 1 9" "tty c 5 0" "console c 5 1" "ptmx c 5 2"; do
  set -- $n; [ -e "$R/dev/$1" ] || mknod -m 666 "$R/dev/$1" "$2" "$3" "$4"
done
mkdir -p "$R/dev/pts" "$R/dev/shm" "$R/run/appbuntu"
cp -a images/common/overlay/. "$R/"
cat > "$R/etc/apt/sources.list.d/ubuntu.sources" <<SRC
Types: deb
URIs: http://ports.ubuntu.com/ubuntu-ports
Suites: $UBUNTU_SERIES $UBUNTU_SERIES-updates $UBUNTU_SERIES-security
Components: main universe
Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg
SRC
rm -f "$R/etc/apt/sources.list"
echo "appbuntu" > "$R/etc/hostname"
printf '127.0.0.1\tlocalhost appbuntu\n::1\tlocalhost ip6-localhost ip6-loopback\n' > "$R/etc/hosts"
trap 'chroot_umount "$R"' EXIT
log "stage 1: apt install base"
chroot_run "$R" apt-get update
chroot_run "$R" apt-get install -y $(grep -v '^#' images/common/pkglists/base.txt)
log "stage 1: apt install desktop"
chroot_run "$R" apt-get install -y $(grep -v '^#' images/common/pkglists/desktop.txt)
chroot_run "$R" bash -c 'sed -i "s/^# *en_US.UTF-8/en_US.UTF-8/" /etc/locale.gen && locale-gen && update-locale LANG=C.UTF-8'
chroot_run "$R" bash -c 'ln -sf /usr/share/zoneinfo/UTC /etc/localtime && echo UTC > /etc/timezone'
chroot_run "$R" bash -c 'id ubuntu >/dev/null 2>&1 || useradd -m -u 1000 -s /bin/bash -G sudo,video,audio ubuntu; passwd -l ubuntu'
chmod 440 "$R/etc/sudoers.d/90-appbuntu-ubuntu"
log "stage 1: guest tools"
cp "$BUILD"/guest-tools/*.deb "$R/tmp/"
chroot_run "$R" bash -c 'apt-get install -y /tmp/appbuntu-guest-tools_*.deb /tmp/appbuntu-desktop_*.deb && rm -f /tmp/*.deb'
# Files that override package conffiles (XFCE defaults) go in after the packages, so dpkg never prompts.
cp -a images/common/overlay-post/. "$R/"
chroot_run "$R" dpkg-query -W -f '${Package}=${Version}\n' > "$BUILD/packages-common.txt"
log "stage 1: cleanup"
chroot_run "$R" apt-get clean
rm -rf "$R"/var/lib/apt/lists/* "$R"/var/cache/apt/*.bin "$R"/var/log/*.log "$R"/var/log/apt/* "$R"/tmp/* "$R"/root/.bash_history
rm -f "$R/etc/resolv.conf"; : > "$R/etc/machine-id"
chroot_umount "$R"; trap - EXIT
log "stage 1: caching as $CACHED"
tar --numeric-owner --xattrs -cf "$CACHED.part" -C "$R" . && mv "$CACHED.part" "$CACHED"
cp "$BUILD/packages-common.txt" "$CACHE/packages-common-$H.txt"
