"""LM dojo look rework, Phase 1: writes the pagoda mockup recipes (tools/dojo/pagoda/pagoda_t<n>.json) from the
shipped hall recipes. Only the shell parts change; the "dojo" layout block (rings, rooms, doors, landing points) is
copied untouched. PC-side; nothing here ships. Run: python -I tools/dojo/pagoda/gen.py"""
import json, os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
DOJO = os.path.dirname(HERE)

# per hall tier: the hall (tier 0) roof, then each stacked tier as (inset from the tier below, wall band, pitch, eaves)
SPEC = {
    1: dict(hall=dict(pitch=0.36, eaves=3, flare=True, skirts=False),
            tiers=[(12, 5, 0.5, 3)],
            pagoda=dict(ridge="birch_planks", upturn=0, lanternEvery=10, deck="spruce_planks", rail="spruce_fence")),
    2: dict(hall=dict(pitch=0.36, eaves=4, flare=True, skirts=True, skirt=3),
            tiers=[(9, 6, 0.42, 4), (10, 5, 0.55, 4)],
            pagoda=dict(ridge="stone_brick", upturn=2, lanternEvery=8, deck="dark_oak_planks", rail="dark_oak_fence")),
    # variant for the owner to compare: basic with three roofs like refined (same humble materials)
    "1_3roofs": dict(hall=dict(pitch=0.36, eaves=3, flare=True, skirts=False),
            tiers=[(9, 6, 0.42, 3), (10, 5, 0.55, 3)],
            pagoda=dict(ridge="birch_planks", upturn=0, lanternEvery=10, deck="spruce_planks", rail="spruce_fence")),
    3: dict(hall=dict(pitch=0.36, eaves=4, flare=True, skirts=True, skirt=3),
            tiers=[(9, 6, 0.42, 5), (10, 5, 0.56, 5)],
            pagoda=dict(ridge="stone_brick", upturn=3, lanternEvery=8, deck="dark_oak_planks", rail="dark_oak_fence",
                        finials=True)),
}

def rise(pitch, dist):
    # BuildKit's hip surface at `dist` cells in from the eave edge: round(2 * pitch * dist) + 1 half blocks
    return (round(2 * pitch * dist) + 1) // 2

for t, sp in SPEC.items():
    base = int(str(t).split("_")[0])
    r = json.load(open(os.path.join(DOJO, f"hall_t{base}.json")))
    r["name"] = f"dojo_hall_t{t}_pagoda"
    r["about"] = f"Phase 1 mockup (not shipped): hall tier {t} with {1 + len(sp['tiers'])} stacked roofs. " + r["about"]
    hall = r["parts"][1]
    hall.update(sp["hall"])
    w, d = hall["size"]
    top = hall["y"] + hall["floors"] * hall["floorH"]
    pitch, eaves = hall["pitch"], hall["eaves"]
    tiers = []
    for n, (inset, band, tp, te) in enumerate(sp["tiers"], 1):
        w, d = w - 2 * inset, d - 2 * inset
        y = top + rise(pitch, inset + eaves)
        part = {"type": "block", "tier": n, "at": [0, 0], "size": [w, d], "y": y, "floors": 1, "floorH": band,
                "roof": "hip", "pitch": tp, "eaves": te, "flare": hall.get("flare", True),
                "windows": "shoji" if base > 1 else "square", "door": "none"}
        tiers.append(part)
        top, pitch, eaves = y + band, tp, te
    r["parts"][2:2] = tiers
    r["pagoda"] = sp["pagoda"]
    json.dump(r, open(os.path.join(HERE, f"pagoda_t{t}.json"), "w"), indent=2)
    print(f"t{t}:", [(p["size"], p["y"], p["floorH"]) for p in tiers])
