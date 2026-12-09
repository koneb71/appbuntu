# shellcheck shell=bash
# Sourced by every appbuntu guest script. Reads /run/appbuntu/env written by runtime-config.
APPBUNTU_RUN=/run/appbuntu
APPBUNTU_LIB=/usr/lib/appbuntu
[ -f "$APPBUNTU_RUN/env" ] && . "$APPBUNTU_RUN/env"
: "${APPBUNTU_BIND_ADDR:=127.0.0.1}"
: "${APPBUNTU_TTYD_PORT:=7681}"
: "${APPBUNTU_AGENT_PORT:=7680}"
: "${APPBUNTU_NOVNC_PORT:=6080}"
: "${APPBUNTU_VNC_PORT:=5901}"
: "${APPBUNTU_GEOMETRY:=1080x1920}"
: "${APPBUNTU_DISPLAY:=:1}"
alog() { printf '[appbuntu %s] %s\n' "$(date +%H:%M:%S)" "$*" >&2; }
pid_alive() { [ -f "$1" ] && kill -0 "$(cat "$1" 2>/dev/null)" 2>/dev/null; }
port_open() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }
wait_port() { local p=$1 n=${2:-50}; while [ "$n" -gt 0 ]; do port_open "$p" && return 0; sleep 0.2; n=$((n-1)); done; return 1; }
