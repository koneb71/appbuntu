#!/usr/bin/env python3
"""Minimal Chrome DevTools client for the app's WebViews (debug builds enable remote debugging).

    adb forward tcp:9222 localabstract:webview_devtools_remote_$(adb shell pidof dev.appbuntu)
    tools/dev/webview-devtools.py 9222 list
    tools/dev/webview-devtools.py 9222 eval "document.body.offsetHeight" 127.0.0.1:7681
    tools/dev/webview-devtools.py 9222 shot page.png desktop.html

The optional last argument picks the page target whose URL contains it. No dependencies beyond the stdlib."""
import sys, json, socket, os, base64, struct, urllib.request
port=int(sys.argv[1]); cmd=sys.argv[2]
targets=json.load(urllib.request.urlopen(f"http://127.0.0.1:{port}/json"))
if cmd=="list":
    for t in targets: print(t.get("type"), t.get("url"), t.get("title"))
    print(f"{len(targets)} targets"); sys.exit()
want=sys.argv[4] if len(sys.argv)>4 else ""
t=next(t for t in targets if t.get("type")=="page" and want in t.get("url",""))
ws=t["webSocketDebuggerUrl"]; host,rest=ws.split("://")[1].split("/",1)
h,p=host.split(":"); s=socket.create_connection((h,int(p)),timeout=15)
key=base64.b64encode(os.urandom(16)).decode()
s.sendall(f"GET /{rest} HTTP/1.1\r\nHost: {host}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n".encode())
buf=b""
while b"\r\n\r\n" not in buf: buf+=s.recv(4096)
buf=buf.split(b"\r\n\r\n",1)[1]
def send(obj):
    d=json.dumps(obj).encode(); mask=os.urandom(4)
    hdr=bytes([0x81]); n=len(d)
    if n<126: hdr+=bytes([0x80|n])
    elif n<65536: hdr+=bytes([0x80|126])+struct.pack(">H",n)
    else: hdr+=bytes([0x80|127])+struct.pack(">Q",n)
    s.sendall(hdr+mask+bytes(b^mask[i%4] for i,b in enumerate(d)))
def recv():
    global buf
    def need(n):
        global buf
        while len(buf)<n: buf+=s.recv(65536)
    need(2); fin=buf[0]; n=buf[1]&0x7f; off=2
    if n==126: need(4); n=struct.unpack(">H",buf[2:4])[0]; off=4
    elif n==127: need(10); n=struct.unpack(">Q",buf[2:10])[0]; off=10
    need(off+n); d=buf[off:off+n]; buf=buf[off+n:]; return json.loads(d)
if cmd=="eval":
    send({"id":1,"method":"Runtime.evaluate","params":{"expression":sys.argv[3],"returnByValue":True}})
    while True:
        m=recv()
        if m.get("id")==1: print(json.dumps(m.get("result",{}).get("result",{}).get("value", m), indent=1)[:4000]); break
elif cmd=="shot":
    send({"id":1,"method":"Page.captureScreenshot","params":{"format":"png"}})
    while True:
        m=recv()
        if m.get("id")==1: open(sys.argv[3],"wb").write(base64.b64decode(m["result"]["data"])); print("saved",sys.argv[3]); break
