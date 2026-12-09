#!/usr/bin/env bash
# Make the rootfs behave under proot: no init system, no service starts from apt, root-owned apt sandbox.
set -euo pipefail; cd /work
source images/common/lib.sh
R="${1:?rootfs}"
[ -e "$R/usr/lib/systemd/systemd" ] && die "systemd must not be in the proot image"
cat > "$R/usr/sbin/policy-rc.d" <<'P'
#!/bin/sh
exit 101
P
chmod 755 "$R/usr/sbin/policy-rc.d"
# dpkg's ischroot misdetects under proot; make it say yes so maintainer scripts skip service management.
trap 'chroot_umount "$R"' EXIT
chroot_run "$R" bash -c 'dpkg-divert --local --rename --add /usr/bin/ischroot >/dev/null && ln -sf /bin/true /usr/bin/ischroot'
chroot_umount "$R"; trap - EXIT
cat > "$R/etc/apt/apt.conf.d/91appbuntu-proot" <<'A'
APT::Sandbox::User "root";
Dpkg::Options { "--force-unsafe-io"; };
Acquire::Retries "3";
A
# proot binds the host resolv.conf only when asked; ship a working one.
rm -f "$R/etc/resolv.conf"
printf 'nameserver 8.8.8.8\nnameserver 1.1.1.1\n' > "$R/etc/resolv.conf"
cp -a images/proot/overlay/. "$R/"
chmod 644 "$R/etc/profile.d/appbuntu.sh"
# No real tty login under proot: the ttyd shell is bash --login as root.
mkdir -p "$R/root"; chmod 700 "$R/root"
cat > "$R/root/.bashrc" <<'B'
[ -z "$PS1" ] && return
export PS1='\[\e[1;32m\]\u@appbuntu\[\e[0m\]:\[\e[1;34m\]\w\[\e[0m\]\$ '
alias ls='ls --color=auto'
B
cp "$R/root/.bashrc" "$R/home/ubuntu/.bashrc"; chown 1000:1000 "$R/home/ubuntu/.bashrc"
# /etc/bash.bashrc's sudo hint runs groups(1), which complains about every Android GID proot inherits.
touch "$R/root/.hushlogin" "$R/home/ubuntu/.hushlogin"; chown 1000:1000 "$R/home/ubuntu/.hushlogin"
# Fake-proc files proot binds live in the app; keep a copy in the image too for `make test-proot`.
: > "$R/.appbuntu-proot"
rm -rf "$R"/var/lib/apt/lists/* "$R"/tmp/* "$R"/run/*
mkdir -p "$R/run/appbuntu" "$R/tmp"; chmod 1777 "$R/tmp"
