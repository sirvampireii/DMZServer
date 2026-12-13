#!/usr/bin/env python3
"""NB armor pattern ship gate (Legacy Textures 0.3.0).
usage: audit_patterns.py <legacytextures jar> <dragonminez jar> <minecraft client-extra jar>

Reads the built jar (not the source tree) and fails the build unless:
  * every NB armor set has exactly one pattern recipe, one pattern model, one pattern texture and one lang name,
    and the counts are exact (316 sets: 85 blank Super for dbs/angels/supkai/hakais, 231 blank Z);
  * every NB armor piece has exactly one Kikono Station recipe, with its own set's pattern, the iron piece for its
    slot, DragonMineZ's cloth/string layout for that slot, 200 ticks and 1000 FE; vanity items have none;
  * every recipe id is unique, sits in the nbarmors namespace, and no other mod in PATTERN_FIXTURE.json ships a
    recipe there; every recipe carries the forge:mod_loaded dragonminez condition (DragonMineZ stays optional);
  * every ingredient and result resolves: nbarmors ids to a catalog piece or a pattern, dragonminez ids to an item
    model in the DragonMineZ jar, minecraft ids to a vanilla item model;
  * no two Pattern Station grids are the same recipe: grids are compared trimmed of empty border rows/columns and
    in both orientations (PatternRecipe is shaped and mirrorable), LT against LT and LT against every grid in
    PATTERN_FIXTURE.json (DragonMineZ and every other mod in the pack). Zero overlaps is a ship gate.
This file re-implements the identity rule on purpose instead of importing generate_patterns.py.
"""
from __future__ import annotations

import json
import sys
import zipfile
from collections import Counter
from pathlib import Path

HERE = Path(__file__).resolve().parent
LT = HERE.parent
errors: list[str] = []
SUPER_TABS = {"dbs", "angels", "supkai", "hakais"}
TEMPLATE = {"head": "minecraft:iron_helmet", "chest": "minecraft:iron_chestplate",
            "legs": "minecraft:iron_leggings", "boots": "minecraft:iron_boots"}
C, S = "dragonminez:kikono_cloth", "dragonminez:kikono_string"
LAYOUT = {"head": {1: C, 2: S, 3: C, 4: S, 6: S}, "chest": {1: C, 3: C, 4: S, 5: S, 6: S, 7: C, 8: C, 9: C},
          "legs": {1: C, 2: C, 3: C, 4: C, 6: C, 7: S, 9: S}, "boots": {4: C, 6: C, 7: S, 9: S}}
COND = [{"type": "forge:mod_loaded", "modid": "dragonminez"}]


def check(name: str, ok: bool) -> None:
    print(("  ok   " if ok else "  FAIL ") + name)
    if not ok:
        errors.append(name)


def grid_of(rec: dict) -> list[list]:
    key = {k: (v.get("item") or "#" + v.get("tag", "?")) for k, v in rec["key"].items()}
    w = max(len(r) for r in rec["pattern"])
    return [[None if ch == " " else key[ch] for ch in r.ljust(w)] for r in rec["pattern"]]


def forms(g: list[list]) -> set[tuple]:
    rows = [i for i, r in enumerate(g) if any(r)]
    cols = [j for j in range(len(g[0])) if any(r[j] for r in g)]
    t = tuple(tuple(g[i][j] for j in range(cols[0], cols[-1] + 1)) for i in range(rows[0], rows[-1] + 1))
    return {t, tuple(tuple(reversed(r)) for r in t)}


def main() -> int:
    jar, dmz_jar, vanilla_jar = sys.argv[1:4]
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        catalog = json.loads(z.read("nbarmors_catalog.json").decode("utf-8-sig"))
        lang = json.loads(z.read("assets/legacytextures/lang/en_us.json").decode("utf-8"))
        nb_lang = json.loads(z.read("assets/nbarmors/lang/en_us.json").decode("utf-8-sig"))
        recipes = {n[len("data/nbarmors/recipes/"):-5]: json.loads(z.read(n)) for n in names
                   if n.startswith("data/nbarmors/recipes/") and n.endswith(".json")}
        stray = [n for n in names if "/recipes/" in n and n.startswith("data/") and not n.startswith("data/nbarmors/recipes/")]
    with zipfile.ZipFile(dmz_jar) as z:
        dmz_items = {n.rsplit("/", 1)[1][:-5] for n in z.namelist() if n.startswith("assets/dragonminez/models/item/")}
    with zipfile.ZipFile(vanilla_jar) as z:
        mc_items = {n.rsplit("/", 1)[1][:-5] for n in z.namelist() if n.startswith("assets/minecraft/models/item/")}
    fixture = json.loads((LT / "import" / "PATTERN_FIXTURE.json").read_text(encoding="utf-8"))

    armor = [e for e in catalog if e.get("kind") == "armor"]
    vanity = [e for e in catalog if e.get("kind") != "armor"]
    sets: dict[str, list[dict]] = {}
    for e in armor:
        sets.setdefault(e["texturePrefix"], []).append(e)
    pieces = {e["id"]: e for e in armor}
    patterns = {f"pattern_{p}" for p in sets}

    print("--- NB armor patterns (0.3.0)")
    pat = {k: v for k, v in recipes.items() if v.get("type") == "dragonminez:pattern_crafting"}
    kik = {k: v for k, v in recipes.items() if v.get("type") == "dragonminez:kikono_crafting"}
    check(f"316 armor sets in the catalog ({len(sets)}), 878 armor pieces ({len(armor)})", len(sets) == 316 and len(armor) == 878)
    check(f"recipes are exactly pattern + kikono ({len(pat)} + {len(kik)} of {len(recipes)}) and none outside data/nbarmors/recipes",
          len(pat) + len(kik) == len(recipes) and not stray)
    check(f"one pattern recipe per set, named pattern_<set>, making nbarmors:pattern_<set> ({len(pat)})",
          sorted(pat) == sorted(patterns) and all(v["result"] == {"item": f"nbarmors:{k}"} for k, v in pat.items()))
    by_out = Counter(v["output"]["item"] for v in kik.values())
    check(f"one kikono recipe per armor piece, named after the piece ({len(kik)})",
          sorted(kik) == sorted(pieces) and all(by_out[f"nbarmors:{i}"] == 1 for i in pieces))
    vout = [e["id"] for e in vanity if f"nbarmors:{e['id']}" in by_out or e["id"] in recipes]
    check(f"vanity items ({len(vanity)}) have no recipe" + (f" {vout[:3]}" if vout else ""), not vout)
    tiers = Counter()
    bad_tier, bad_blank = [], []
    for p, v in sets.items():
        rec = pat.get(f"pattern_{p}")
        if rec is None:
            continue
        want = "dragonminez:blank_pattern_super" if v[0]["tab"] in SUPER_TABS else "dragonminez:blank_pattern_z"
        tiers["super" if want.endswith("super") else "z"] += 1
        g = grid_of(rec)
        blanks = [x for row in g for x in row if x and "blank_pattern" in x]
        if blanks != [want]:
            bad_tier.append(p)
        if len(rec["pattern"]) != 6 or any(len(r) != 6 for r in rec["pattern"]):
            bad_blank.append(p)
    check(f"blank Super for dbs/angels/supkai/hakais, blank Z otherwise, exactly one blank per grid "
          f"({tiers['super']} Super, {tiers['z']} Z)" + (f" {bad_tier[:3]}" if bad_tier else ""),
          not bad_tier and tiers == Counter(super=85, z=231))
    check("every pattern grid is 6x6" + (f" {bad_blank[:3]}" if bad_blank else ""), not bad_blank)
    bad_k = [k for k, v in kik.items() if k in pieces and not (
        v["pattern"] == {"item": f"nbarmors:pattern_{pieces[k]['texturePrefix']}"}
        and v["template"] == {"item": TEMPLATE[pieces[k]["slot"]]}
        and {int(s[5:]): x["item"] for s, x in v.items() if s.startswith("slot_")} == LAYOUT[pieces[k]["slot"]]
        and v.get("crafting_time") == 200 and v.get("energy_cost") == 1000)]
    check("kikono recipes: own set's pattern, iron piece for the slot, DMZ's layout for the slot, 200 ticks, 1000 FE"
          + (f" {bad_k[:3]}" if bad_k else ""), not bad_k)
    check("every recipe carries the forge:mod_loaded dragonminez condition (DragonMineZ stays optional)",
          all(v.get("conditions") == COND for v in recipes.values()))

    unresolved = set()
    for k, v in recipes.items():
        ids = [x["item"] for x in v.get("key", {}).values()]
        ids += [v[f]["item"] for f in ("result", "output", "pattern", "template") if isinstance(v.get(f), dict)]
        ids += [x["item"] for s, x in v.items() if s.startswith("slot_")]
        for i in ids:
            ns, path = i.split(":", 1)
            ok = (ns == "nbarmors" and (path in pieces or path in patterns)) or (ns == "dragonminez" and path in dmz_items) \
                or (ns == "minecraft" and path in mc_items)
            if not ok:
                unresolved.add(i)
    check(f"every ingredient and result resolves (nbarmors catalog/patterns, {Path(dmz_jar).name}, vanilla)"
          + (f" {sorted(unresolved)[:5]}" if unresolved else ""), not unresolved)
    other_nb = [r for j in fixture["jars"] for r in j["nbarmors_recipes"]]
    check("no recipe id clash: recipe ids are file names under data/nbarmors (unique), no fixture mod ships nbarmors recipes",
          not other_nb and not (set(pat) & set(kik)))

    missing_art = [p for p in sets if f"assets/nbarmors/models/item/pattern_{p}.json" not in names
                   or f"assets/nbarmors/textures/item/patterns/pattern_{p}.png" not in names]
    check(f"every pattern has its model and texture" + (f" {missing_art[:3]}" if missing_art else ""), not missing_art)
    bad_lang = [p for p in sets if not lang.get(f"item.nbarmors.pattern_{p}", "").endswith(" Pattern")
                or p in lang.get(f"item.nbarmors.pattern_{p}", "").split()]
    check("every pattern has a lang name ending in 'Pattern' and no raw set id" + (f" {bad_lang[:3]}" if bad_lang else ""),
          not bad_lang)
    check("pattern names do not change any NB Armors name (NB's lang untouched by the generator)",
          not any(k.startswith("item.nbarmors.pattern_") for k in nb_lang))

    print("--- Pattern Station grid overlaps (trimmed, both orientations)")
    seen: dict[tuple, str] = {}
    lt_clash = []
    for k in sorted(pat):
        for f in forms(grid_of(pat[k])):
            if f in seen and seen[f] != k:
                lt_clash.append((seen[f], k))
            seen.setdefault(f, k)
    check(f"no two LT sets share a grid ({len(pat)} grids)" + (f" {lt_clash[:3]}" if lt_clash else ""), not lt_clash)
    total = 0
    for j in fixture["jars"]:
        clash = []
        for rid, rec in j["grids"].items():
            total += 1
            for f in forms(grid_of(rec)):
                if f in seen:
                    clash.append((rid, seen[f]))
        check(f"no LT grid overlaps {j['file']} ({len(j['grids'])} grids)" + (f" {clash[:3]}" if clash else ""), not clash)
    check(f"fixture covers the pack: {fixture['jars_scanned']} jars scanned, {total} grids "
          f"({', '.join(f'{k} {v}' for k, v in fixture['census'].items())})",
          fixture["jars_scanned"] > 100 and any(k.startswith("dragonminez-") and v >= 82 for k, v in fixture["census"].items()))
    if errors:
        print(f"ERROR: {len(errors)} pattern check(s) failed", file=sys.stderr)
        return 1
    print("NB armor pattern audit OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
