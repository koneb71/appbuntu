#!/usr/bin/env python3
"""Write <artifact>.manifest.json next to an artifact and enforce its size budget.

    manifest.py --backend proot --artifact images/out/x.tar.zst --budget-mb 400 --packages pkgs.txt [--extra key=value ...]
"""
import argparse, hashlib, json, os, pathlib, sys

def sha256(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--backend", required=True)
    ap.add_argument("--artifact", required=True, type=pathlib.Path)
    ap.add_argument("--budget-mb", type=int, default=0)
    ap.add_argument("--packages", type=pathlib.Path)
    ap.add_argument("--extra", action="append", default=[])
    a = ap.parse_args()
    env = {}
    for line in open("images/versions.env"):
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1); env[k] = v
    size = a.artifact.stat().st_size
    m = {
        "schema": 1,
        "backend": a.backend,
        "version": os.environ.get("IMAGE_VERSION", "dev"),
        "ubuntu": env.get("UBUNTU_VERSION"),
        "guest_tools": env.get("GUEST_TOOLS_VERSION"),
        "files": [{"name": a.artifact.name, "size": size, "sha256": sha256(a.artifact)}],
    }
    if a.backend == "proot":
        m["entrypoint"] = "/usr/lib/appbuntu/proot/start.sh"
        m["proot_flags"] = ["--kill-on-exit", "--link2symlink", "-L", "--sysvipc", "--ashmem-memfd", "-0"]
        m["binds"] = ["/dev", "/dev/urandom:/dev/random", "/proc", "/sys"]
        m["fake_proc"] = ["stat", "version", "loadavg", "uptime", "vmstat"]
        m["ports"] = {"agent": 7680, "ttyd": 7681, "novnc": 6080, "vnc": 5901}
    for kv in a.extra:
        k, v = kv.split("=", 1); m[k] = v
    if a.packages and a.packages.exists():
        m["packages"] = [l.strip() for l in open(a.packages) if l.strip()]
    out = a.artifact.with_name(a.artifact.name + ".manifest.json")
    out.write_text(json.dumps(m, indent=2) + "\n")
    print(f"{a.artifact.name}: {size / 1048576:.1f} MB, manifest {out.name}", file=sys.stderr)
    if a.budget_mb and size > a.budget_mb * 1048576:
        print(f"ERROR: {a.artifact.name} exceeds the {a.budget_mb} MB budget", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
