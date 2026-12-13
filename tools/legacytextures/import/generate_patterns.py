#!/usr/bin/env python3
"""Generate the NB armor pattern system (Legacy Textures 0.3.0): one pattern per armor set, crafted at
DragonMineZ's Pattern Station, and one Kikono Station recipe per armor piece.

usage: generate_patterns.py [--check]

Reads (never writes) the NB catalog, NB's lang and the NB item icons, plus PATTERN_FIXTURE.json (every other
Pattern Station grid in the live pack, see extract_pattern_fixture.py). Writes, all under src/main/resources:

    assets/nbarmors/textures/item/patterns/pattern_<set>.png   pattern icon (the set's piece on a pattern sheet)
    assets/nbarmors/models/item/pattern_<set>.json            item/generated model
    assets/legacytextures/lang/en_us.json                     the item.nbarmors.pattern_* keys only
    data/nbarmors/recipes/pattern_<set>.json                  dragonminez:pattern_crafting, 6x6 dye grid
    data/nbarmors/recipes/<piece id>.json                     dragonminez:kikono_crafting, one per piece

and import/PATTERN_MANIFEST.json (counts, collision report, names, every generated file with its sha256).
--check regenerates in memory and fails if any committed file differs, is missing or is extra.
Re-running after a catalog change is the supported way to give a new set its pattern; never hand-edit the
generated recipes.

A set is every armor piece sharing a texturePrefix (vanity items get no pattern in 0.3.0). The set's source
piece is its chest piece, or its first catalog piece when it has no chest; the icon, the grid and the name
come from that piece.

Grid rule (DMZ's 82 grids: blank at row 4 column 3 in 74 of them, ~30 of 36 cells filled):
  * the blank pattern sits at row 4, column 3 (0-based [3][2]); blank Super for the dbs, angels, supkai and
    hakais tabs, blank Z for every other tab;
  * the source icon is cut into 6x6 cells with exact area weights; per cell, coverage = mean alpha and
    colour = alpha-weighted mean RGB;
  * the 30 non-blank cells with the most coverage get a dye (ties: row-major order); the other 5 stay empty;
    a filled cell with no coverage at all (an icon smaller than 30 cells) takes white dye;
  * each dye is the nearest of the 16 vanilla dye colours in CIELAB (DyeColor texture diffuse colours).
Collision rule (PatternRecipe is shaped, trims empty border rows/columns and also matches mirrored): a grid's
identity is its trimmed grid of item ids, together with its left-right mirror. No LT grid may equal another
LT grid or any fixture grid in either orientation. Sets are generated in sorted prefix order; a colliding
grid is perturbed deterministically: candidate cells are the dye cells in ascending coverage (ties ordered by
sha256(prefix, cell)), attempt k moves cell k mod n to its (2 + k div n)-th nearest dye, and every attempt is
re-checked against all accepted LT grids and all fixture grids, both orientations, until clean.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import math
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
RES = HERE.parent / "src" / "main" / "resources"
FIXTURE = HERE / "PATTERN_FIXTURE.json"
MANIFEST = HERE / "PATTERN_MANIFEST.json"
LANG = "assets/legacytextures/lang/en_us.json"
TEX_DIR = "assets/nbarmors/textures/item/patterns/"
MODEL_DIR = "assets/nbarmors/models/item/"
RECIPE_DIR = "data/nbarmors/recipes/"

SUPER_TABS = {"dbs", "angels", "supkai", "hakais"}
BLANK = {"z": "dragonminez:blank_pattern_z", "super": "dragonminez:blank_pattern_super"}
BLANK_AT = (3, 2)
DYE_CELLS = 30
CONDITIONS = [{"type": "forge:mod_loaded", "modid": "dragonminez"}]

# Vanilla DyeColor texture diffuse colours, with the grid letter each dye uses ('#' is the blank).
DYES = [
    ("white", 0xF9FFFE, "W"), ("orange", 0xF9801D, "O"), ("magenta", 0xC74EBD, "M"), ("light_blue", 0x3AB3DA, "A"),
    ("yellow", 0xFED83D, "Y"), ("lime", 0x80C71F, "L"), ("pink", 0xF38BAA, "P"), ("gray", 0x474F52, "G"),
    ("light_gray", 0x9D9D97, "S"), ("cyan", 0x169C9C, "C"), ("purple", 0x8932B8, "U"), ("blue", 0x3C44AA, "B"),
    ("brown", 0x835432, "N"), ("green", 0x5E7C16, "E"), ("red", 0xB02E26, "R"), ("black", 0x1D1D21, "K"),
]
DYE_ID = {name: f"minecraft:{name}_dye" for name, _, _ in DYES}
LETTER = {name: letter for name, _, letter in DYES}

# Kikono Station layouts, one per piece type, exactly as every DragonMineZ armor recipe of that type uses.
TEMPLATE = {"head": "minecraft:iron_helmet", "chest": "minecraft:iron_chestplate",
            "legs": "minecraft:iron_leggings", "boots": "minecraft:iron_boots"}
C, S = "dragonminez:kikono_cloth", "dragonminez:kikono_string"
LAYOUT = {
    "head": {1: C, 2: S, 3: C, 4: S, 6: S},
    "chest": {1: C, 3: C, 4: S, 5: S, 6: S, 7: C, 8: C, 9: C},
    "legs": {1: C, 2: C, 3: C, 4: C, 6: C, 7: S, 9: S},
    "boots": {4: C, 6: C, 7: S, 9: S},
}
STRIP_SUFFIX = {"chest", "legs", "boots", "helmet", "head"}

# Pattern sheet: paper with a border in the blank's colour (red for Z, cyan for Super).
PAPER, PAPER_SHADE = (236, 230, 214, 255), (206, 198, 178, 255)
BORDER = {"z": (176, 46, 38, 255), "super": (22, 156, 156, 255)}


# ---------------------------------------------------------------------------------------------- colour

def _lab(rgb: tuple[float, float, float]) -> tuple[float, float, float]:
    def lin(c):
        c /= 255.0
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (lin(float(c)) for c in rgb)
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)


DYE_LAB = [(name, _lab(((v >> 16) & 255, (v >> 8) & 255, v & 255))) for name, v, _ in DYES]


def dye_rank(rgb) -> list[str]:
    """Dye names nearest first (ties by palette order)."""
    lab = _lab(rgb)
    d = [(sum((p - q) ** 2 for p, q in zip(lab, dl)), i, name) for i, (name, dl) in enumerate(DYE_LAB)]
    return [name for _, _, name in sorted(d)]


# ---------------------------------------------------------------------------------------------- grid

def cells(img: Image.Image) -> list[list[tuple[float, tuple[float, float, float]]]]:
    """6x6 (coverage 0..1, alpha-weighted mean RGB) with exact area weights."""
    w, h = img.size
    px = img.load()
    out = []
    for r in range(6):
        row = []
        y0, y1 = r * h / 6, (r + 1) * h / 6
        for c in range(6):
            x0, x1 = c * w / 6, (c + 1) * w / 6
            area = asum = 0.0
            rgb = [0.0, 0.0, 0.0]
            for y in range(int(math.floor(y0)), int(math.ceil(y1))):
                wy = min(y + 1, y1) - max(y, y0)
                for x in range(int(math.floor(x0)), int(math.ceil(x1))):
                    wgt = wy * (min(x + 1, x1) - max(x, x0))
                    pr, pg, pb, pa = px[x, y]
                    area += wgt
                    a = wgt * pa / 255.0
                    asum += a
                    rgb[0] += a * pr
                    rgb[1] += a * pg
                    rgb[2] += a * pb
            cov = asum / area
            col = tuple(v / asum for v in rgb) if asum > 0 else (255.0, 255.0, 255.0)
            row.append((round(cov, 9), tuple(round(v, 6) for v in col)))
        out.append(row)
    return out


def base_grid(cl, tier: str):
    """grid[r][c] = item id or None; plus the dye cells' rank lists for perturbation."""
    grid = [[None] * 6 for _ in range(6)]
    grid[BLANK_AT[0]][BLANK_AT[1]] = BLANK[tier]
    order = sorted(((-cl[r][c][0], r, c) for r in range(6) for c in range(6) if (r, c) != BLANK_AT))
    ranks = {}
    for _, r, c in order[:DYE_CELLS]:
        cov, rgb = cl[r][c]
        rank = dye_rank(rgb) if cov > 0 else ["white"] + [n for n in dye_rank((255, 255, 255)) if n != "white"]
        ranks[(r, c)] = rank
        grid[r][c] = DYE_ID[rank[0]]
    return grid, ranks


def trimmed(grid) -> tuple[tuple, ...]:
    rows = [r for r in range(6) if any(grid[r])]
    cols = [c for c in range(6) if any(grid[r][c] for r in range(6))]
    return tuple(tuple(grid[r][c] for c in range(cols[0], cols[-1] + 1)) for r in range(rows[0], rows[-1] + 1))


def identities(grid) -> set[tuple]:
    t = trimmed(grid)
    return {t, tuple(tuple(reversed(row)) for row in t)}


def fixture_grid(rec: dict):
    key = {k: (v.get("item") or ("#" + v["tag"]) if isinstance(v, dict) else None) for k, v in rec["key"].items()}
    rows = rec["pattern"]
    width = max(len(r) for r in rows)
    return [[key.get(ch) if ch != " " else None for ch in r.ljust(width)] for r in rows]


# ---------------------------------------------------------------------------------------------- output

def png_bytes(img: Image.Image) -> bytes:
    b = io.BytesIO()
    img.save(b, format="PNG", optimize=False, compress_level=9)
    return b.getvalue()


def icon(src: Image.Image, tier: str) -> bytes:
    sheet = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = sheet.load()
    for y in range(1, 15):
        for x in range(1, 15):
            edge = x in (1, 14) or y in (1, 14)
            p[x, y] = BORDER[tier] if edge else (PAPER_SHADE if (x + y) % 7 == 0 else PAPER)
    piece = src if src.size == (12, 12) else src.resize((12, 12), Image.BOX)
    pp = piece.load()
    for y in range(12):
        for x in range(12):
            r, g, b, a = pp[x, y]
            if a >= 128:
                p[x + 2, y + 2] = (r, g, b, 255)
    return png_bytes(sheet)


def jdump(obj) -> bytes:
    return (json.dumps(obj, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def pattern_recipe(grid, prefix: str) -> dict:
    used = sorted({v for row in grid for v in row if v})
    letters = {}
    for item in used:
        if item in BLANK.values():
            letters[item] = "#"
        else:
            letters[item] = LETTER[item[len("minecraft:"):-len("_dye")]]
    return {
        "type": "dragonminez:pattern_crafting",
        "conditions": CONDITIONS,
        "group": "nbarmors",
        "key": {letters[i]: {"item": i} for i in sorted(used, key=lambda i: letters[i])},
        "pattern": ["".join(letters[v] if v else " " for v in row) for row in grid],
        "result": {"item": f"nbarmors:pattern_{prefix}"},
    }


def kikono_recipe(piece: dict) -> dict:
    out = {"type": "dragonminez:kikono_crafting", "conditions": CONDITIONS, "crafting_time": 200,
           "energy_cost": 1000, "output": {"item": f"nbarmors:{piece['id']}"},
           "pattern": {"item": f"nbarmors:pattern_{piece['texturePrefix']}"}}
    for slot, item in sorted(LAYOUT[piece["slot"]].items()):
        out[f"slot_{slot}"] = {"item": item}
    out["template"] = {"item": TEMPLATE[piece["slot"]]}
    return out


def set_name(source: dict, lang: dict) -> tuple[str, bool]:
    name = lang.get(f"item.nbarmors.{source['id']}", source["name"]).strip()
    words = name.split()
    if len(words) > 1 and words[-1].lower() in STRIP_SUFFIX:
        return " ".join(words[:-1]) + " Pattern", False
    return name + " Pattern", True  # no slot word to drop: keep the piece's full name, never a raw id


def generate():
    catalog = json.loads((RES / "nbarmors_catalog.json").read_text(encoding="utf-8-sig"))
    nb_lang = json.loads((RES / "assets/nbarmors/lang/en_us.json").read_text(encoding="utf-8-sig"))
    fixture = json.loads(FIXTURE.read_text(encoding="utf-8"))
    sets: dict[str, list[dict]] = {}
    for e in catalog:
        if e.get("kind") == "armor":
            sets.setdefault(e["texturePrefix"], []).append(e)
    taken: dict[tuple, str] = {}
    fixture_owner: dict[tuple, str] = {}
    for jar in fixture["jars"]:
        for rid, rec in jar["grids"].items():
            for ident in identities(fixture_grid(rec)):
                fixture_owner.setdefault(ident, jar["file"])
    files: dict[str, bytes] = {}
    lang_keys: dict[str, str] = {}
    report = {"lt_internal": 0, "vs_mods": {}, "resolved": []}
    names_kept_whole, tiers = [], {"z": 0, "super": 0}
    for prefix in sorted(sets):
        pieces = sets[prefix]
        tabs = {p["tab"] for p in pieces}
        if len(tabs) != 1:
            raise SystemExit(f"set {prefix} spans tabs {sorted(tabs)}")
        tier = "super" if tabs.pop() in SUPER_TABS else "z"
        tiers[tier] += 1
        source = next((p for p in pieces if p["slot"] == "chest"), pieces[0])
        img = Image.open(RES / f"assets/nbarmors/textures/item/{source['icon']}.png").convert("RGBA")
        cl = cells(img)
        grid, ranks = base_grid(cl, tier)
        order = sorted(ranks, key=lambda rc: (cl[rc[0]][rc[1]][0],
                                               hashlib.sha256(f"{prefix}:{rc[0]}:{rc[1]}".encode()).hexdigest()))
        attempt, hits = 0, []
        base = [row[:] for row in grid]
        while True:
            ids = identities(grid)
            clash = next((("lt", taken[i]) for i in ids if i in taken), None) \
                or next((("mod", fixture_owner[i]) for i in ids if i in fixture_owner), None)
            if clash is None:
                break
            hits.append(clash)
            if attempt >= len(order) * 15:
                raise SystemExit(f"set {prefix}: no collision-free grid")
            r, c = order[attempt % len(order)]
            step = 1 + attempt // len(order)
            grid = [row[:] for row in base]
            grid[r][c] = DYE_ID[ranks[(r, c)][step]]
            attempt += 1
        if hits:
            kind, who = hits[0]
            if kind == "lt":
                report["lt_internal"] += 1
            else:
                report["vs_mods"][who] = report["vs_mods"].get(who, 0) + 1
            report["resolved"].append({"set": prefix, "first_clash": who if kind == "mod" else f"LT {who}",
                                       "attempts": attempt})
        for i in identities(grid):
            taken[i] = prefix
        files[f"{RECIPE_DIR}pattern_{prefix}.json"] = jdump(pattern_recipe(grid, prefix))
        for p in pieces:
            files[f"{RECIPE_DIR}{p['id']}.json"] = jdump(kikono_recipe(p))
        files[f"{TEX_DIR}pattern_{prefix}.png"] = icon(img, tier)
        files[f"{MODEL_DIR}pattern_{prefix}.json"] = jdump(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"nbarmors:item/patterns/pattern_{prefix}"}})
        name, whole = set_name(source, nb_lang)
        if whole:
            names_kept_whole.append(f"{prefix}: {name}")
        lang_keys[f"item.nbarmors.pattern_{prefix}"] = name
    dup = {n for n in lang_keys.values() if list(lang_keys.values()).count(n) > 1}
    if dup:
        raise SystemExit(f"two sets would share a pattern name: {sorted(dup)}")

    lang_path = RES / LANG
    lt_lang = json.loads(lang_path.read_text(encoding="utf-8"))
    merged = {k: v for k, v in lt_lang.items() if not k.startswith("item.nbarmors.pattern_")}
    merged.update(lang_keys)
    files[LANG] = jdump(merged)

    n_kikono = sum(len(v) for v in sets.values())
    manifest = {
        "generator": "import/generate_patterns.py",
        "sets": len(sets), "pattern_items": len(sets), "pattern_recipes": len(sets),
        "blank_super": tiers["super"], "blank_z": tiers["z"], "kikono_recipes": n_kikono,
        "vanity_recipes": 0,
        "fixture": {"jars_scanned": fixture["jars_scanned"], "census": fixture["census"]},
        "collisions": report,
        "names_kept_whole": names_kept_whole,
        "files": {k: hashlib.sha256(v).hexdigest() for k, v in sorted(files.items()) if k != LANG},
    }
    return files, manifest


def owned(rel: str) -> bool:
    return (rel.startswith(TEX_DIR) or rel.startswith(RECIPE_DIR)
            or (rel.startswith(MODEL_DIR) and rel[len(MODEL_DIR):].startswith("pattern_")))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args()
    files, manifest = generate()
    mbytes = jdump(manifest)
    on_disk = {p.relative_to(RES).as_posix() for d in (TEX_DIR, RECIPE_DIR, MODEL_DIR)
               for p in (RES / d).glob("*") if p.is_file() and owned(p.relative_to(RES).as_posix())}
    if a.check:
        bad = [k for k, v in files.items() if not (RES / k).is_file() or (RES / k).read_bytes() != v]
        extra = sorted(on_disk - set(files))
        if not MANIFEST.is_file() or MANIFEST.read_bytes() != mbytes:
            bad.append("import/PATTERN_MANIFEST.json")
        if bad or extra:
            sys.exit(f"pattern output differs from regeneration: {len(bad)} changed/missing {bad[:5]}, "
                     f"{len(extra)} extra {extra[:5]}")
        print(f"pattern output matches regeneration: {manifest['pattern_recipes']} pattern + "
              f"{manifest['kikono_recipes']} kikono recipes, {len(files)} files")
        return 0
    for stale in on_disk - set(files):
        (RES / stale).unlink()
    for k, v in files.items():
        dest = RES / k
        dest.parent.mkdir(parents=True, exist_ok=True)
        if not dest.is_file() or dest.read_bytes() != v:
            dest.write_bytes(v)
    MANIFEST.write_bytes(mbytes)
    c = manifest["collisions"]
    print(f"{manifest['sets']} sets: {manifest['blank_super']} blank Super, {manifest['blank_z']} blank Z; "
          f"{manifest['kikono_recipes']} kikono recipes; collisions LT-internal {c['lt_internal']}, "
          f"vs mods {c['vs_mods']}; names kept whole {len(manifest['names_kept_whole'])}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
