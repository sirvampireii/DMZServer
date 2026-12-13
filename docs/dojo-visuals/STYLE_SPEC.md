# Dojo hall look: tiered pagoda roofs (style spec)

Phase 1 of the dojo look rework (2026-12-13). This spec is the fixed target that Phase 2 builds against. **Nothing here
ships yet.** The renders below are mockups built from real structure data by
`tools/dmz-adaptive-difficulty/tools/dojo/pagoda/make_pagoda.sh`. The shipped hall recipes, structures, index and
`make.sh` are unchanged.

- Reference: [reference_pagoda_20261213.png](reference_pagoda_20261213.png), the owner's image.
- Scope: the shell only. Rings, balcony, south-wing rooms, garden levels, porch, doors, landing points and every room
  function are frozen.

## Renders (Ki style, from placeable structure data)

| Hall tier | From the path | From the street | Outside (overview) | Training floor (interior, unchanged) |
|---|---|---|---|---|
| Basic (1-2 rings), 2 roofs | [pagoda_front_ki_t1](pagoda_front_ki_t1.jpg) | [pagoda_d485_street_ki_t1](pagoda_d485_street_ki_t1.jpg) | [pagoda_outside_ki_t1](pagoda_outside_ki_t1.jpg) | [pagoda_d485_overlook_ki_t1](pagoda_d485_overlook_ki_t1.jpg) |
| Basic, 3 roofs (variant to compare) | [pagoda_front_ki_t1_3roofs](pagoda_front_ki_t1_3roofs.jpg) | [pagoda_d485_street_ki_t1_3roofs](pagoda_d485_street_ki_t1_3roofs.jpg) | [pagoda_outside_ki_t1_3roofs](pagoda_outside_ki_t1_3roofs.jpg) | same as basic |
| Refined (3-4 rings), 3 roofs | [pagoda_front_ki_t2](pagoda_front_ki_t2.jpg) | [pagoda_d485_street_ki_t2](pagoda_d485_street_ki_t2.jpg) | [pagoda_outside_ki_t2](pagoda_outside_ki_t2.jpg) | [pagoda_d485_overlook_ki_t2](pagoda_d485_overlook_ki_t2.jpg) |
| Masterwork (5-6 rings), 3 roofs | [pagoda_front_ki_t3](pagoda_front_ki_t3.jpg) | [pagoda_d485_street_ki_t3](pagoda_d485_street_ki_t3.jpg) | [pagoda_outside_ki_t3](pagoda_outside_ki_t3.jpg) | [pagoda_d485_overlook_ki_t3](pagoda_d485_overlook_ki_t3.jpg) |

- Masterwork eave corner close-up: [pagoda_corner_ki_t3.jpg](pagoda_corner_ki_t3.jpg). It shows the middle tier's
  upturned corner, tile rows, the lighter hip, hanging lanterns and the top tier behind.
- Old vs new: each picture uses the same camera as the shipped `front_ki_t*`, `d485_street_ki_t*`, `outside_ki_t*` and
  `d485_overlook_ki_t*` beside it.
- `d485_overlook` is an inside view (the training floor from the walkway). It is included to show the interior is
  untouched: it differs from the shipped picture by 0.03-0.43% of pixels.

## Silhouette and roof rules

Every tier is a hip roof. Each upper tier is a smaller block standing on the roof below it, with a short wall band
between roofs, so the outline steps inward as it rises.

| Hall tier | Roofs | Hall roof (tier 0) | Tier 1: inset, band, pitch, eaves | Tier 2: inset, band, pitch, eaves | Upturn | Finials |
|---|---|---|---|---|---|---|
| Basic | 2 (or 3, see the variant) | pitch 0.36, eaves 3, flare | 12, 5, 0.50, 3 (3 roofs: 9, 6, 0.42, 3) | none (3 roofs: 10, 5, 0.55, 3) | BuildKit flare only | none |
| Refined | 3 | pitch 0.36, eaves 4, flare, ring eave (skirt 3) at the storey line | 9, 6, 0.42, 4 | 10, 5, 0.55, 4 | +2 half blocks | none |
| Masterwork | 3 | pitch 0.36, eaves 4, flare, ring eave (skirt 3) | 9, 6, 0.42, 5 | 10, 5, 0.56, 5 | +3 half blocks | lightning rod on both top-ridge ends |

- **Inset:** cells in from the tier below's walls, on every side. A tier's floor sits where the roof below meets its
  wall: the top of the tier below plus the hip rise at (inset + that roof's eaves) cells from its eave edge.
  `gen.py` computes it.
- **Wall band:** layers from that floor to the tier's eave line. The band is white plaster with timber posts and
  shoji (refined, masterwork) or plain windows (basic).
- **Eave depth:** the hall's own eaves cannot grow without widening the plot. 4 cells is today's 91-wide shell, and 5
  makes it 93 wide. Depth therefore grows up the stack instead: upper tiers have 3 / 4 / 5 cells (basic / refined /
  masterwork).
- **Corner upturn:**
  - BuildKit's flare lifts each corner by 2 half blocks on big roofs, and the cell next to it by 1.
  - On top of that, `upturn` n adds n half blocks at the corner and one fewer per cell along each edge, giving a
    3-cell sweep on masterwork.
  - BuildKit's stair smoothing turns the lifted corner into the curled tip seen in the renders.
- **Ridge and hips:**
  - The top roof cell of each ridge column (the hip's long middle line) and each hip column (the diagonals from the
    corners) is swapped to the ridge family.
  - Its shape is kept: a full block stays full, stairs stay stairs, a slab stays a slab.
  - A lower tier's hips stop at the upper tier's wall.
- **Tile rows:** BuildKit's roof gradient across the deepslate family, with stairs and slabs on every half step. The
  rows read as courses in the close-up.

## Palette (exact block ids)

Everything is vanilla 1.20.1. The blocks are the ones the BuildKit `japanese` style, the shipped `dojo_basic` /
`dojo_refined` / `dojo_masterwork` styles or the DojoKit grounds already use. Nothing modded is added.

| Part | Basic | Refined | Masterwork |
|---|---|---|---|
| Roof | `spruce_planks`, `dark_oak_planks` with `spruce_stairs` / `spruce_slab` / `dark_oak_stairs` / `dark_oak_slab` (wood shingle, as today) | `deepslate_tiles`, `deepslate_bricks`, `polished_deepslate`, `cobbled_deepslate` with their stairs and slabs (the japanese roof family, as today) | same as refined |
| Ridge and hips | `birch_planks`, `birch_stairs`, `birch_slab` | `stone_bricks`, `stone_brick_stairs`, `stone_brick_slab` | same as refined |
| Walls | `birch_planks`, `stripped_birch_wood` | `white_concrete`, `calcite`, `smooth_quartz` (japanese) | same as refined |
| Frame (posts, beams) | `stripped_spruce_log`, trim `spruce_planks` | `stripped_dark_oak_log`, trim `dark_oak_planks` | `stripped_mangrove_log`, trim `mangrove_planks` (the vermilion frame stays) |
| Windows | square, `white_stained_glass_pane` | shoji | shoji |
| Base course | `cobblestone`, `mossy_cobblestone`, `andesite` | `stone_bricks`, `polished_andesite`, `andesite` | `polished_blackstone_bricks`, `polished_blackstone`, `blackstone` |
| Tier floors (hidden) | `oak_planks` | `spruce_planks` | `dark_oak_planks` |
| Deck | `spruce_planks` | `dark_oak_planks` | `dark_oak_planks` |
| Deck rail | `spruce_fence` | `dark_oak_fence` | `dark_oak_fence` |
| Eave lanterns | `lantern[hanging=true]` | same | same |
| Finials | none | none | `lightning_rod` (the copper "gold" finial of today's masterwork) |

Style accents are DojoKit's and are unchanged: banners, ring inlays, the Ki sky blue, and `soul_lantern` as the Ki
accent inside. The shell is shared by all four styles, as today.

## Lanterns, deck, garden

- **Lanterns:**
  - Every tier with eaves of 2 or more gets a lantern hanging right under its roof, max(1, eaves - 2) cells out from
    the wall.
  - Spacing: the four corners, plus every 8 blocks (refined, masterwork) or 10 blocks (basic) along each wall, lined
    up on the wall's centre.
  - Totals on masterwork: 44 under the hall eaves, 36 under tier 1 and 20 under tier 2.
- **Deck (veranda):**
  - The foundation terrace's 3-wide walk round the hall, and the porch terrace, are surfaced in deck planks.
  - A fence rail runs along the walk's outer edge. It is open 7 blocks wide in the middle of each side, and open
    where the porch terrace joins.
  - DojoKit brings the ground up to the hall floor, so the deck sits at ground level. The reference's raised deck on
    short posts would need the ground lowered round the hall. That is a Phase 2 owner call; posts are not shown in
    the mockups.
- **Garden:** unchanged. DojoKit's grounds already have the path to the porch, stone lanterns, trees, and the torii
  by garden level, which is the reference's feel. Earned garden levels stay.

## Plot bounds (measured on the mockup plots)

| | Today | Pagoda mockup |
|---|---|---|
| Hall shell (x × y × z) | t1 89×34×84, t2 91×40×85, t3 91×44×85 | t1 89×41×84 (3 roofs: 89×49×84), t2 91×50×85, t3 91×52×85 |
| Plot (DojoKit) | 119×58×113 | 119×66×113 (see below) |
| Foundation, hall box | x 15-103, z 15-87; hall x 18-100, z 18-84 | unchanged |
| Floor y / ceiling y | 3 / 18 | 3 / 18, unchanged (hall floor and balcony clearance as today) |
| Highest block (plot y) | about 44 | t3 52 (finial), t2 46, t1 3 roofs 43 |

- **Footprint:** unchanged. The widths and depths are today's, and the eaves overhang no further than today's.
- **Height:**
  - The tallest block, y 52, fits a 58-high plot with the 3 barrier layers (y 55-57) clear and 2 layers to spare.
  - DojoKit sizes the plot as the tallest shell + 14, so the mockup plots came out 66 high.
  - To keep the 119×58×113 box, Phase 2 must pin the exported plot height at 58 (a DojoKit change).
  - The alternative is to accept a 66-high box. That is an owner call, because the barrier shell grows with it.

## What BuildKit cannot express yet: the Phase 2 toolkit extension

`tools/fx/PagodaMock.java` is the prototype. It runs BuildKit's own build steps with these additions:

1. **Stacked roof tiers.**
   - Problem: BuildKit merges every roof into one height field, where the highest surface wins. An upper tier's
     eaves therefore erase the roof below them and leave holes into the attic.
   - Proposal: a part key `"tier": n`. Each tier's roofs are rasterised separately, lowest first, so a lower roof runs
     on under the upper eaves and stops at the upper walls.
   - In BuildKit this is a loop round `roof` / `rasterRoofs` / `gableFill` per tier group.
2. **Ridge material:** a style or recipe key `ridge` (a family with stairs and slabs) applied to the ridge and hip
   columns' top cells.
3. **Upturn strength:** a recipe key `upturn` (half blocks at the corner, falling off along the edge) on top of `flare`.
4. **Ridge-end finials:** BuildKit puts finials only on square hips and pyramids. Proposal: a key that puts the
   style's finial on both ends of a hip ridge.
5. **Eave lanterns:** keys `lanternEvery` and `lantern`. Each tier gets lanterns at its corners and along its walls,
   hung under the eaves.
6. **Veranda:** keys `deck` and `rail` on the foundation terrace (deck surface, rail with gaps at the side middles and
   the porch).

DojoKit changes Phase 2 needs:

- **Plot height:** pin the exported plot height at 58 (see Plot bounds).
- **Sealed tier rooms:**
  - Each upper tier's band is a sealed hollow room, and BuildLint flags it: SEALED, 1-3 rooms per plot, a new error
    the shipped plots don't have.
  - Fix: void the tier interiors so placement leaves air and nothing counts as a room. Either `roofHollow` carries on
    up through the tier floors, or the tiers are built with no floor or rooms.
- **Rebuild:** bump `hallVersion` in the exported index so each dojo rebuilds its shell once.
- **make.sh:** it deletes `docs/dojo-visuals/*.jpg` before writing its renders. Phase 2 must keep the approved
  `pagoda_*` pictures (rerun `make_pagoda.sh`, or exclude them).

Mockup blemishes to fix in Phase 2:

- Where a lower tier's hip meets the upper tier's wall corner, the lighter hip ends in a chunky block. Stop the hip
  one cell short, or cap it.
- The birch ridge on basic is subtle against the wood shingle.

## Determinism

Two full `make_pagoda.sh` runs gave byte-identical shells, plots and pictures. BuildKit, DojoKit and PagodaMock are all
seeded from the recipe.
