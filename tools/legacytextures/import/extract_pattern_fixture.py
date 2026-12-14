#!/usr/bin/env python3
"""Extract every Pattern Station grid shipped by the live pack into PATTERN_FIXTURE.json.

usage: extract_pattern_fixture.py --live            (read-only SFTP listing of live mods/, live-sftp.env)
       extract_pattern_fixture.py <jar> [<jar> ...] (local jars, e.g. a copy of the pack's mods/ folder)

Legacy Textures 0.3.0 generates a Pattern Station recipe per NB armor set. Two shaped recipes with the same
grid are ambiguous in the station, so generate_patterns.py and the audit check every LT grid against every
other dragonminez:pattern_crafting recipe in the pack. This script records those grids, labelled by the jar
that ships them, plus every recipe id any other jar already puts under data/nbarmors/ (expected: none).

Re-extract deliberately when the pack changes (new or updated mod jar), review the diff, then regenerate:
    python3 tools/legacytextures/import/extract_pattern_fixture.py --live
    python3 tools/legacytextures/import/generate_patterns.py
Never edit PATTERN_FIXTURE.json by hand.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent.parent
FIXTURE = HERE / "PATTERN_FIXTURE.json"
TYPE = "dragonminez:pattern_crafting"


def scan(name: str, data: bytes) -> dict:
    out = {"file": name, "sha256": hashlib.sha256(data).hexdigest(), "grids": {}, "nbarmors_recipes": []}
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        for e in sorted(z.namelist()):
            if not (e.startswith("data/") and "/recipes/" in e and e.endswith(".json")):
                continue
            ns, rest = e[len("data/"):].split("/recipes/", 1)
            if ns == "nbarmors":
                out["nbarmors_recipes"].append(e)
            raw = z.read(e)
            if TYPE.encode() not in raw:
                continue
            j = json.loads(raw.decode("utf-8-sig"))
            if j.get("type") != TYPE:
                continue
            rid = ns + ":" + rest[:-len(".json")]
            out["grids"][rid] = {"pattern": j["pattern"], "key": j["key"], "result": j["result"]["item"]}
    return out


def live_jars():
    import paramiko  # only needed for --live
    env = {}
    p = ROOT / "live-sftp.env"
    if p.is_file():
        for line in p.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                env[k.strip().removeprefix("export ").strip()] = v.strip().strip('"').strip("'")
    get = lambda k, d=None: os.environ.get(k) or env.get(k) or d
    t = paramiko.Transport((get("LIVE_SFTP_HOST"), int(get("LIVE_SFTP_PORT", "2022"))))
    t.connect(username=get("LIVE_SFTP_USER"), password=get("LIVE_SFTP_PASS"))
    s = paramiko.SFTPClient.from_transport(t)
    try:
        for n in sorted(x for x in s.listdir("mods") if x.endswith(".jar")):
            with s.open("mods/" + n, "rb") as f:
                f.prefetch()
                yield n, f.read()
    finally:
        s.close()
        t.close()


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--live", action="store_true")
    ap.add_argument("jars", nargs="*")
    a = ap.parse_args()
    if a.live == bool(a.jars):
        sys.exit("give --live or a list of jars")
    src = live_jars() if a.live else ((Path(j).name, Path(j).read_bytes()) for j in a.jars)
    jars, scanned = [], 0
    for name, data in src:
        if name.startswith("legacytextures-"):
            continue  # LT's own grids are what we generate
        scanned += 1
        r = scan(name, data)
        if r["grids"] or r["nbarmors_recipes"]:
            jars.append(r)
        print(f"{name}: {len(r['grids'])} pattern grids", flush=True)
    FIXTURE.write_text(json.dumps({
        "source": "live mods/" if a.live else "local jars",
        "jars_scanned": scanned,
        "census": {r["file"]: len(r["grids"]) for r in jars},
        "jars": jars,
    }, indent=1) + "\n", encoding="utf-8")
    print(f"wrote {FIXTURE.name}: {sum(len(r['grids']) for r in jars)} grids from {len(jars)} of {scanned} jars")
    return 0


if __name__ == "__main__":
    sys.exit(main())
