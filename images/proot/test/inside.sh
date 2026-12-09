#!/usr/bin/env bash
# Runs inside the test container as an unprivileged user (like an Android app uid).
set -euo pipefail
install -d -o app -g app /home/app/files
su app -s /bin/bash -c '
set -euo pipefail
cd /home/app/files
mkdir -p proot/rootfs proot/rootfs/.l2s proot/tmp proot/fakeproc   # the app creates .l2s too (PROOT_L2S_DIR must exist)
echo "== extracting"
zstd -dc /in/rootfs.tar.zst | tar -x --no-same-owner -C proot/rootfs
test -x proot/rootfs/usr/lib/appbuntu/proot/start.sh
test -x proot/rootfs/usr/lib/appbuntu/bin/ttyd
cp proot/rootfs/usr/share/appbuntu/proot/proc/* proot/fakeproc/
TOKEN=0123456789abcdef0123456789abcdef
export PROOT_TMP_DIR=$PWD/proot/tmp PROOT_L2S_DIR=$PWD/proot/rootfs/.l2s
echo "== starting proot ($(proot --version 2>&1 | grep -oE "v[0-9.]+" | head -1))"
# --ashmem-memfd exists only in the Android build; everything else the app passes must be here.
FLAGS=""; for f in --kill-on-exit --link2symlink -L --sysvipc --ashmem-memfd; do proot --help 2>&1 | grep -q -- "$f" && FLAGS="$FLAGS $f"; done
echo "extra flags:$FLAGS"; case "$FLAGS" in *kill-on-exit*link2symlink*) ;; *) echo "test proot lacks the fork flags"; exit 1;; esac
proot $FLAGS --kernel-release=6.6.0-appbuntu -0 \
  -r proot/rootfs -w /root -b /dev -b /dev/urandom:/dev/random -b /proc -b /sys \
  -b proot/fakeproc/stat:/proc/stat -b proot/fakeproc/version:/proc/version -b proot/fakeproc/loadavg:/proc/loadavg \
  -b proot/fakeproc/uptime:/proc/uptime -b proot/fakeproc/vmstat:/proc/vmstat \
  /usr/bin/env -i HOME=/root TERM=xterm-256color LANG=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
  APPBUNTU_TOKEN=$TOKEN APPBUNTU_GEOMETRY=720x1280 /usr/lib/appbuntu/proot/start.sh terminal > proot.log 2>&1 &
PROOT_PID=$!
for i in $(seq 1 100); do curl -s -o /dev/null http://127.0.0.1:7681/ && (exec 3<>/dev/tcp/127.0.0.1/7680) 2>/dev/null && break; sleep 0.3; done
echo "== proot log"; cat proot.log
code=$(curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:7681/); echo "ttyd no-auth: $code"; [ "$code" = 401 ]
code=$(curl -s -o /dev/null -w "%{http_code}" -u appbuntu:$TOKEN http://127.0.0.1:7681/); echo "ttyd auth: $code"; [ "$code" = 200 ]
pong=$(printf "PING\n" | timeout 5 bash -c "exec 3<>/dev/tcp/127.0.0.1/7680; cat >&3; head -n1 <&3"); echo "agent: $pong"; case "$pong" in PONG*) ;; *) exit 1;; esac
st=$(printf "STATUS\n" | timeout 5 bash -c "exec 3<>/dev/tcp/127.0.0.1/7680; cat >&3; head -n1 <&3"); echo "agent: $st"
if [ "$WANT_DESKTOP" = 1 ]; then
  r=$(printf "START_DESKTOP 720x1280\n" | timeout 60 bash -c "exec 3<>/dev/tcp/127.0.0.1/7680; cat >&3; head -n1 <&3"); echo "desktop: $r"; [ "$r" = OK ]
  code=$(curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:6080/vnc.html); echo "novnc: $code"; [ "$code" = 200 ]
  sleep 3; echo "== processes"; ps -o pid,rss,comm -u app | sort -k2 -n -r | head -30
  n=$(ps -u app -o pid= | wc -l); echo "process count: $n"; [ "$n" -lt 40 ]
  r=$(printf "STOP_DESKTOP\n" | timeout 30 bash -c "exec 3<>/dev/tcp/127.0.0.1/7680; cat >&3; head -n1 <&3"); echo "stop desktop: $r"
  for i in $(seq 1 25); do left=$(ps -u app -o comm= | grep -E "Xvnc|Xtigervnc|xfce|xfwm|xfdesktop|Thunar|dbus|websockify" || true); [ -z "$left" ] && break; sleep 0.4; done
  echo "desktop processes after STOP_DESKTOP: ${left:-none}"; [ -z "$left" ]
fi
printf "SHUTDOWN\n" | timeout 5 bash -c "exec 3<>/dev/tcp/127.0.0.1/7680; cat >&3; head -n1 <&3" || true
for i in $(seq 1 50); do kill -0 $PROOT_PID 2>/dev/null || break; sleep 0.2; done
kill -0 $PROOT_PID 2>/dev/null && { echo "proot still alive after SHUTDOWN"; kill -9 $PROOT_PID; exit 1; }
sleep 1; left=$(ps -u app -o pid=,comm=,args= | grep -E "proot|ttyd|Xvnc|Xtigervnc|websockify|xfce|socat|dbus|agent" | grep -v grep || true); echo "leftover guest processes:"; echo "${left:-none}"; left=$(printf "%s" "$left" | grep -c . || true)
case "$FLAGS" in *kill-on-exit*) [ "$left" = 0 ] ;; *) pkill -u app -f "proot/rootfs|ttyd|Xvnc|websockify|xfce|socat" 2>/dev/null || true ;; esac
echo PASS
'
