#!/usr/bin/env bash
# Builds appbuntu-guest-tools_<v>_arm64.deb (scripts, units, static ttyd) and the appbuntu-desktop meta package.
set -euo pipefail; cd /work
source images/versions.env; source images/common/lib.sh
OUTDIR="${BUILD:?}/guest-tools"; rm -rf "$OUTDIR"; mkdir -p "$OUTDIR"
S=images/common/guest-tools
for pkg in appbuntu-guest-tools appbuntu-desktop; do
  W="$OUTDIR/$pkg"; cp -a "$S/$pkg" "$W"
  sed -i "s/@VERSION@/$GUEST_TOOLS_VERSION/" "$W/DEBIAN/control"
  if [ "$pkg" = appbuntu-guest-tools ]; then
    install -D -m 755 "$CACHE/ttyd-$TTYD_VERSION.aarch64" "$W/usr/lib/appbuntu/bin/ttyd"
    chmod 755 "$W"/usr/lib/appbuntu/* "$W"/usr/lib/appbuntu/proot/* "$W/DEBIAN/postinst" "$W/DEBIAN/prerm" 2>/dev/null || true
    chmod 644 "$W"/usr/lib/appbuntu/common.sh "$W"/usr/lib/systemd/system/* "$W"/usr/share/appbuntu/proot/proc/*
  fi
  find "$W" -type d -exec chmod 755 {} +
  arch=$(grep '^Architecture:' "$W/DEBIAN/control" | awk '{print $2}')
  fakeroot dpkg-deb -Zxz -b "$W" "$OUTDIR/${pkg}_${GUEST_TOOLS_VERSION}_${arch}.deb"
done
ls -la "$OUTDIR"/*.deb
