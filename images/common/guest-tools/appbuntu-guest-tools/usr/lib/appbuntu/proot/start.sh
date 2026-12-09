#!/bin/bash
# Entry point the Android app runs under proot. MUST stay in the foreground: proot --kill-on-exit tears
# everything down when this process exits. Usage: start.sh terminal|desktop|status|stop
set -u
L=/usr/lib/appbuntu; R=/run/appbuntu
mode="${1:-terminal}"
export APPBUNTU_BACKEND=proot
case "$mode" in
  status) . "$L/common.sh"; printf 'STATUS\n' | socat - "TCP:127.0.0.1:$APPBUNTU_AGENT_PORT"; exit ;;
  stop) . "$L/common.sh"; printf 'SHUTDOWN\n' | socat - "TCP:127.0.0.1:$APPBUNTU_AGENT_PORT"; exit ;;
esac
mkdir -p /run/appbuntu /tmp/.X11-unix /dev/shm 2>/dev/null; chmod 1777 /tmp/.X11-unix 2>/dev/null || true
find /run/appbuntu -maxdepth 1 -name '*.pid' -delete 2>/dev/null; rm -f /run/appbuntu/bootid
"$L/runtime-config"
. "$L/common.sh"
nohup "$L/start-ttyd" >"$R/ttyd.log" 2>&1 &
echo $! > "$R/ttyd.pid"
wait_port "$APPBUNTU_TTYD_PORT" 50 || { echo "ttyd failed: $(cat "$R/ttyd.log")" >&2; exit 1; }
[ "$mode" = desktop ] && printf 'START_DESKTOP %s\n' "$APPBUNTU_GEOMETRY" | "$L/agent"
echo $$ > "$R/agent.pid"
echo "appbuntu ready: ttyd on $APPBUNTU_BIND_ADDR:$APPBUNTU_TTYD_PORT, agent on $APPBUNTU_BIND_ADDR:$APPBUNTU_AGENT_PORT"
# -t 30: after the client half-closes, keep the connection until the agent has answered (bash start-up under
# ptrace on a phone can take well over socat'"'"'s default 0.5 s).
exec socat -t 30 "TCP-LISTEN:$APPBUNTU_AGENT_PORT,bind=$APPBUNTU_BIND_ADDR,fork,reuseaddr" "EXEC:$L/agent,stderr" 2>>"$R/agent.log"
