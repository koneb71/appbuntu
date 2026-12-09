#!/usr/bin/env python3
"""uiautomator helper: `ui.py dump` lists visible texts with bounds, `ui.py tap <text>` taps the first match.
Set ANDROID_SERIAL or edit D for another device."""
import subprocess, sys, re, xml.etree.ElementTree as ET
import os
D=["adb","-s",os.environ.get("ANDROID_SERIAL","emulator-5554")]
def dump():
    x=subprocess.run(D+["exec-out","uiautomator","dump","/dev/tty"],capture_output=True,text=True).stdout
    x=x[x.find("<?xml"):]; x=x[:x.rfind(">")+1]
    out=[]
    for n in ET.fromstring(x).iter("node"):
        t=n.get("text") or n.get("content-desc")
        if t: out.append((t,n.get("bounds"),n.get("clickable")))
    return out
def center(b):
    a=list(map(int,re.findall(r"\d+",b))); return (a[0]+a[2])//2,(a[1]+a[3])//2
cmd=sys.argv[1]
if cmd=="dump":
    for t,b,c in dump(): print(f"{b} {'[click]' if c=='true' else '       '} {t[:110]}")
elif cmd=="tap":
    for t,b,c in dump():
        if sys.argv[2].lower() in t.lower():
            x,y=center(b); subprocess.run(D+["shell","input","tap",str(x),str(y)]); print(f"tapped {t!r} at {x},{y}"); break
    else: print("not found"); sys.exit(1)
