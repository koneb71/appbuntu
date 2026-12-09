# appbuntu: environment for shells started by ttyd under proot.
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
export LANG="${LANG:-C.UTF-8}" TERM="${TERM:-xterm-256color}"
export DISPLAY="${DISPLAY:-:1}"
export TMPDIR=/tmp
[ -f /run/appbuntu/env ] && [ -z "${APPBUNTU_TOKEN:-}" ] && . /run/appbuntu/env 2>/dev/null
unset APPBUNTU_TOKEN
