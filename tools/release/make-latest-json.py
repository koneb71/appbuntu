#!/usr/bin/env python3
"""Write latest.json for a directory of image tarballs.

    tools/release/make-latest-json.py images/out --version 2026.12.08 [--base-url https://github.com/<org>/appbuntu/releases/download/images-v2026.12.08]

Without --base-url the URLs are relative to latest.json, which is what the local developer loop needs
(python3 -m http.server in images/out). Each `appbuntu-<backend>-ubuntu-<ver>-arm64.tar.zst` becomes the artifact
for <backend> in the stable channel.

Signatures: run `images/scripts/sign.sh` afterwards. It writes `<file>.minisig` next to latest.json and every
`*.manifest.json`; the app fetches `<latest.json url>.minisig` and the per-artifact `manifest_sig_url` written here
(= manifest_url + ".minisig"). Those URLs are emitted before the signatures exist, so the order is
make-latest-json.py -> sign.sh -> publish.sh. Manual check: `minisign -Vm latest.json -p keys/appbuntu-release.pub`.
"""
import argparse, datetime, hashlib, json, pathlib, re, sys

PAT = re.compile(r"appbuntu-(?P<backend>avf|proot)-ubuntu-(?P<ubuntu>[\d.]+)-arm64\.(?P<fmt>tar\.zst|img\.zst)$")

def sha256(p: pathlib.Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("dir", type=pathlib.Path)
    ap.add_argument("--version", default=datetime.date.today().strftime("%Y.%m.%d"))
    ap.add_argument("--base-url", default="")
    ap.add_argument("--min-app-version", type=int, default=1)
    a = ap.parse_args()
    artifacts = {}
    for p in sorted(a.dir.iterdir()):
        m = PAT.match(p.name)
        if not m:
            continue
        manifest = p.with_name(p.name + ".manifest.json")
        art = {
            "ubuntu": m["ubuntu"],
            "url": (a.base_url.rstrip("/") + "/" + p.name) if a.base_url else p.name,
            "size": p.stat().st_size,
            "sha256": sha256(p),
            "format": m["fmt"],
            "min_app_version": a.min_app_version,
        }
        if manifest.exists():
            art["manifest_url"] = (a.base_url.rstrip("/") + "/" + manifest.name) if a.base_url else manifest.name
            art["manifest_sig_url"] = art["manifest_url"] + ".minisig"
        artifacts[m["backend"]] = art
        print(f"{m['backend']}: {p.name} {art['size']} bytes", file=sys.stderr)
    if not artifacts:
        print("no appbuntu-*-arm64.tar.zst files found", file=sys.stderr)
        return 1
    out = {
        "schema": 1,
        "generated": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
        "channels": {"stable": {"version": a.version, "artifacts": artifacts}},
    }
    (a.dir / "latest.json").write_text(json.dumps(out, indent=2) + "\n")
    # A stale signature from an earlier run would no longer match.
    (a.dir / "latest.json.minisig").unlink(missing_ok=True)
    print(f"wrote {a.dir / 'latest.json'}", file=sys.stderr)
    return 0

if __name__ == "__main__":
    sys.exit(main())
