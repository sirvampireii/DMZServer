# Dojo hall look: tiered pagoda roofs (style spec)

Phase 1 of the dojo look rework (2026-12-13). This spec is the fixed target that Phase 2 builds against. The renders
below are the Phase 1 mockups, built from real structure data (by `make_pagoda.sh` and `InteriorMock`, both retired
in Phase 2; see commit 94319eed). **Phase 2 ships this design:** see "Phase 2: how the design was ported" at the end.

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

---

# Interiors (amendment 2026-12-13)

Approved by the owner together with the exterior on 2026-12-13. The mockup renders below are the design target for
Phase 2. Room layout, sizes, boxes, bonuses, costs, doors and landing points are frozen; only the furnishing and
dressing change.

- **Source:** `tools/fx/InteriorMock.java` (PC-side; it re-furnishes DojoKit's own showcase plot).
- **Script:** `tools/dojo/pagoda/make_interiors.sh`.
- **Numbers:** [pagoda_int_stats.txt](pagoda_int_stats.txt).

## Renders (Ki style; mockups on the pagoda shells)

The masterwork set is hall tier 3 with every room at L3. The basic set is hall tier 1 with every room at L1.

| Room | Camera | Masterwork, rooms L3 | Basic, rooms L1 |
|---|---|---|---|
| Training hall | `d485_training_eye` | [t3](pagoda_int_training_ki_t3.jpg) | [t1](pagoda_int_training_ki_t1.jpg) |
| Meditation | `d485_med_eye` | [t3](pagoda_int_meditation_ki_t3.jpg) | [t1](pagoda_int_meditation_ki_t1.jpg) |
| Trophy hall | `d485_trophy_far` | [t3](pagoda_int_trophy_ki_t3.jpg) | [t1](pagoda_int_trophy_ki_t1.jpg) |
| Master quarters | `d485_quarters_eye` | [t3](pagoda_int_quarters_ki_t3.jpg) | [t1](pagoda_int_quarters_ki_t1.jpg) |
| Rings hall kamiza | new: from the aisle, looking west | [t3](pagoda_int_hall_ki_t3.jpg) | [t1](pagoda_int_hall_ki_t1.jpg) |
| Rings from the balcony | the `arena` view | [t3](pagoda_int_rings_ki_t3.jpg) | [t1](pagoda_int_rings_ki_t1.jpg) |
| Balcony | `d485_balcony_eye` | [t3](pagoda_int_balcony_ki_t3.jpg) | [t1](pagoda_int_balcony_ki_t1.jpg) |
| Garden / engawa | new: south side, eye level | [t3](pagoda_int_garden_ki_t3.jpg) | [t1](pagoda_int_garden_ki_t1.jpg) |
| Tea loft | `mezz_tea` | [t3](pagoda_int_tealoft_ki_t3.jpg) | [t1](pagoda_int_tealoft_ki_t1.jpg) |

- **Focal walls, close (masterwork):**
  - [meditation altar](pagoda_int_meditation_focal_ki_t3.jpg)
  - [quarters tokonoma](pagoda_int_quarters_focal_ki_t3.jpg)
  - [trophy far wall](pagoda_int_trophy_focal_ki_t3.jpg)
  - [training weapon wall](pagoda_int_training_focal_ki_t3.jpg)
- **Old vs new:** [pagoda_int_compare_ki.jpg](pagoda_int_compare_ki.jpg). It has one row per room. The columns are today basic L1, mockup basic L1, today masterwork L3 and mockup masterwork L3, with the same camera in each column.
- **Heri colour test:** [pagoda_int_heri_test.jpg](pagoda_int_heri_test.jpg) compares blue, black and gray.

## Grammar, as built

| Rule | Basic hall | Refined / masterwork hall |
|---|---|---|
| Tatami | `oak_planks` mats | `stripped_bamboo_block`, its axis along each mat's long side (alternating grain) |
| Heri (1-block carpet border) | `brown_carpet` | `gray_carpet` (blue read far too loud at block scale: see the heri test); indigo `blue_carpet` stays as an accent on the trophy runner borders and the zafu |
| Walkway, genkan | `spruce_planks`; genkan `polished_andesite` | `spruce_planks`; genkan `polished_deepslate` |
| Frame | `dark_oak_log` posts every 3 on linings; `stripped_dark_oak_log` for the tokonoma's second post | same |
| Paper | `birch_planks` | `white_concrete` |
| Shoji lining (garden walls) | opaque paper with an open trapdoor lattice (`spruce_trapdoor`) | backlit: `white_stained_glass_pane` in front; behind it a 1-block cavity of `white_concrete` with one `ochre_froglight` per 2-wide bay (`dark_oak_trapdoor` lattice where not backlit) |
| Warm light | `lantern` | `lantern`; `soul_lantern` only at the meditation basin corners and the trophy dais (cool and dim, as intended) |
| Hidden light | `ochre_froglight` under a heri carpet, about one per 5 x 5 | same |

- **Mats:** 3 x 7 inside the heri, in bands. A 4-row band runs along x and an 8-row band along z. The joints are offset so every meeting is a T junction and none is a + crossing.
- **Lining sealing:** the backlit cavity holds no air (every cell is concrete or a light block), and posts run through both rows, so there is nothing to walk into and nothing that counts as a room.
- **Shipped palette:** every block id above is vanilla 1.20.1. These are not in the shipped palette today:
  - `gray_carpet`, `brown_carpet`, `blue_carpet`, `white_stained_glass_pane`, `polished_deepslate`, `deepslate_tiles`, `deepslate_bricks`;
  - `amethyst_cluster`, `chiseled_polished_blackstone`, `polished_blackstone_wall`, `polished_blackstone_bricks`, `polished_blackstone_pressure_plate`;
  - `stone_button`, `dark_oak_button`, `light_gray_concrete_powder`, `mossy_cobblestone_wall`, `smooth_stone_slab`, `birch_trapdoor`;
  - `potted_flowering_azalea_bush`.

## Per room (focal wall = kamiza, the wall furthest from the entrance)

- **Rings hall.** Focal wall: the **west end wall**. The north wall is the balcony, and every hall wall cell in front of it is inside a ring-out square. The west wall ends the aisle between the two ring rows.
  - **Tokonoma:** 2 deep on x 4-5, centred on the aisle. It has a paper back, a raised `spruce_slab` floor, dark-oak cheeks with the tokobashira at the front, a lowered lintel, a cap beam, the scroll (a plain wall banner), an andon beside it and an ikebana off-centre. Masterwork adds the kamidana over the lintel: a dark-oak shelf, a spruce shrine and two candles.
  - **Rings:**
    - Tatami inside the border, with the heri laid **flush**: nothing stands on a fight surface.
    - A carpet boundary inset 1, the style inlay circle and the 5 flush lights are kept.
    - A spruce walkway band runs between the border and the ring-out inlay, and the ring corner posts are dark oak.
    - The two hanging lanterns over each ring are removed.
    - An unbought ring spot keeps its 5 flush lights, so the empty floor is never at light 0.
  - **East wall:** a nafudakake name board, with a dark-oak backing, birch-trapdoor slats and a little roof (no signs).
  - **Doors and corridor:** a noren pair inside the main doors. Chochin hang under the balcony front and along the east gallery. The south-wing corridor, which was at light 0 today, gets lanterns and a genkan inside the main doors.
- **Balcony.**
  - Seating: a spruce-stairs bench row at the back and zabuton on the floor in front.
  - Rail: a spruce fence with a spruce-trapdoor handrail. Dark-oak fence newels sit over the posts below, each with a lantern on top. They are fences, not logs: logs cut the low sightlines.
  - Andon: lights hidden under a cushion at each bay.
  - Back wall: a pale shoji band over the aisle (y+5 to y+7, a beam at y+4 for head room). L2 adds a scroll run. L3 adds the honour scroll in the middle, and the band turns backlit on refined and up.
  - Sightlines: measured from the seated bench row at the west end, centre and east end, they are **identical to today** for all 6 rings.
- **Training hall.** Focal wall: south (kamiza), where the katana stand sits (blades laid across two uprights). The weapon wall is the east wall.
  - **Floor zones:** a genkan at the door, then a spruce walkway (front, both sides, back), then tatami in the middle.
  - **Kept as they are:** the dummies, the target wall and the drill pieces keep their positions and counts. The plus-shaped mats round the dummies go.
  - **Weapon wall (east):** a spruce-trapdoor back panel, fence ends and staves (end rods and lightning rods on slab feet). Masterwork runs the whole wall and adds the master's red rack in the middle.
  - **West wall:** makiwara (a deepslate base, a spruce post, a straw pad, a fence top).
  - **Heavy bag:** brown wool on a chain.
  - **L2:** a stepped kaidan-dansu by the door (drawer bands with button handles), a second banner beam, and a clerestory shoji row high on the south wall (backlit on refined and up) with lanterns on its ledge.
  - **L3:** a noren storage alcove (two banners) and the beam banners (today's).
- **Meditation (zendo).** Focal wall: south, the altar.
  - **Kept:** the basin, with a dark frame round it, soul lanterns at its corners and incense in the front corners.
  - **Seating:** tan platforms of `spruce_slab[top]` with upside-down stair edges run along both side walls, with zabuton and a darker zafu in strict rows facing in. Two cushion rows face the altar on the axis through the basin.
  - **L1:** a low dark-oak table on the axis with the scroll centred above, flowers one side, a candle the other and an incense bowl in front.
  - **L2:** gravel beds with stones and bamboo flank the altar, the backdrop (the lining) turns backlit on refined and up, and the han board hangs by the door.
  - **L3:** the middle three bays become a tokonoma recess: a raised spruce floor, a dark-oak post, a lowered lintel, the scroll, an ikebana, candles, and the incense bowl on a low table in front.
  - **Light:** deliberately dim, safely lit: 4 floor cells below 8, none at 0.
- **Trophy hall.** Focal wall: south, the dais.
  - **Floor:** deepslate tiles (deepslate bricks on basic) with a polished threshold.
  - **Procession:** a pale (`white_carpet`) runner with indigo borders runs to the dais, with a cross runner in front of the plinths.
  - **Pedestals:** symmetric pairs on the side walls, heights 1-2-1, with amethyst on refined and up and ferns on basic. The honour boards are kept.
  - **Dais:** on the axis between the plinths: a blackstone pedestal, the style's inlay block, amethyst, and the scroll above.
  - **L2:** chigaidana staggered shelves in both back corners, a dark-oak coffer over the plinth row with a lantern recessed over each plinth, and a high scroll run on the side walls.
  - **L3:** the gold frieze (today's), a backlit end wall above the coffer, and noren at the door.
  - **Kept clear:** the six plinth cells, the two above each, and the plaque cells stay air.
- **Master quarters.** Focal wall: south, the tokonoma-lite.
  - **Tokonoma-lite:** a recess with a raised floor, a post, a lowered lintel, the scroll, an ikebana and candles.
  - **Futon (the bed goes):** two-wide `white_wool`, a quilt in the style colour and `white_carpet` pillows, with an andon beside it.
  - **Low desk tea set:** a slab desk, a blackstone tray, a button cup and zabuton.
  - **East wall:** a stepped tansu by the door and a kimono rack (fence frame and one banner).
  - **L2:** a byobu (birch trapdoor zigzag) and an oshiire on the west wall, one panel slid open to show the folded spare futon on a shelf.
  - **L3:** the garden lining turns backlit (the engawa door look), plus noren at the door.
- **Lofts.** The tatami grammar applies on the floor (no hidden lights: the loft floor is the room ceiling below). Andon on slabs run along both side walls. The furniture is today's.
- **Garden / engawa.**
  - The deck boards along the south wing lose their rail and become the engawa (they stay at ground level, the owner's default).
  - A raked court is sunk one block in front of each wing half: gravel and pale powder rake lines, and boulders in clusters of 3 and 5.
  - A half-slab step stone sits in front of each room, and a tsukubai (a water cauldron on a mossy stone) by the meditation room's step.
  - Chochin hang under the eaves every 3 blocks.
  - The garden levels keep their unlocks; the toro are not moved.

## Light (Ki; floor cells inside that are lit below 8; BuildLint's DARK rule)

| Hall tier (rooms at the same level) | Today: hall + rooms + lofts + balcony | Mockup | Whole plot today | Whole plot mockup | Light-0 floor cells inside, today vs mockup |
|---|---|---|---|---|---|
| Basic, rooms L1 | 2185 | 657 | 2307 | 979 | 108 vs 0 |
| Refined, rooms L2 | 2981 | 1225 | 3302 | 2115 | 435 vs 4* |
| Masterwork, rooms L3 | 2368 | 1046 | 2676 | 1913 | 112 vs 4* |

- **Per room:** see pagoda_int_stats.txt. Every room is better than today at every tier except one: the masterwork training hall is 24 today vs 0 in the mockup. It was 50 before the ledge lanterns were added.
- **\* The 4 light-0 cells left** are inside the pagoda's upper roof tiers (the sealed band rooms that Phase 2 voids). None are in the hall, rooms, lofts or balcony.
- **Under-carpet light, verified:**
  - Offline (BlockRender, the engine BuildLint uses): a light block under any carpet gives the carpet cell 14, the same as bare.
  - In game, on a vanilla 1.20.1 dedicated server run in a scratch folder (not the rig), read back with `location_check` predicates: carpeted and bare both read 14 on the carpet cell, 13 at head height, and 12 / 10 / 8 at 2 / 4 / 6 blocks.
  - A froglight behind a white stained glass pane reads 13 / 11 / 9 at 1 / 3 / 5 blocks in front, the same as with no pane.
  - Record: [pagoda_int_lighttest.txt](pagoda_int_lighttest.txt). The datapack is in `tools/dojo/pagoda/lighttest/`.

## Block entities (banners, beds, campfires, lecterns ...) per room box, today / mockup

| Room | L1 | L2 | L3 |
|---|---|---|---|
| Training | 12/12 (basic), 20/20 (masterwork) | 24/24, 36/36 | 28/30, 40/42 (+2 noren) |
| Meditation | 8/1 | 8/1 | 9/1 |
| Trophy | 16/11 | 36/35 | 42/37 |
| Quarters | 6/2 (bed removed) | 6/2 | 7/4 |
| Rings hall | 14/13 (basic), 36/29 (masterwork) | same | same |
| Balcony | 9/0 | 19/5 | 19/6 |
| Lofts | today's furniture, unchanged |  |  |

- **TE cap:** no room gains more than 2 block entities at any level, inside the cap of 3.
- **Not block entities:** candles, flower pots and buttons are not block entities in 1.20.1.
- **No new entities:** no item frames, armour stands or paintings. The trophy displays are LM's, unchanged.

## Report items

- **Bed function:** nothing in LM uses the quarters bed. There is no respawn, spawn-point or sleep code in `src/main/java`, and the dojo dimension sets `"bed_works": false` (`data/legacymechanics/dimension_type/dojo.json`). The futon replaces the bed with no function lost, and it removes one block entity.
- **Furnishing in boxes masters commonly build in:**
  - **Garden boxes (corrected in Phase 2):** the engawa court, step stones, tsukubai and eave chochin are **not** in the garden boxes. They sit on the foundation's strip south of the deck, which belongs to the hall, so Phase 2 builds them into the base of every dojo. Only a whole-plot rebuild rewrites them.
  - **Hall base:** the hall base gains the tokonoma (west wall strip), the name board (east wall strip), the lights hung under the balcony and gallery, the corridor lights and the unbought-ring floor lights. A whole-plot rebuild rewrites them.
  - **Room boxes:** all room furnishing stays inside the room boxes.
- **Rebuild warning / deferral (proposal for the mod side):**
  - **The constraint:** today a hallVersion bump rebuilds every dojo on its next `DojoWorld.ensureBuilt` (any visit, spectate or purchase). `DojoBuildRisk.built()` returns null when the built hall version differs, so it **cannot count a master's builds** across the bump (the old structures are no longer in the jar).
  - **Proposal:**
    1. In `ensureBuilt`, when the only change from `builtSignature` is `h=` (hall version), skip the placement and flag the dojo "new look pending". Visitors keep seeing the old hall.
    2. On the master's first login after the release, a notice tells them about the new look. The dojo menu gets a card with a plain warning ("anything you built inside the hall, rooms or garden will be replaced") and two buttons, Rebuild now and Later.
    3. Any purchase that would place pieces while the look is pending shows the same whole-plot warning, because new pieces can't be placed on the old hall.
    4. Optional grace period: after N days (the owner picks, say 14) the rebuild runs on the next ensureBuilt, with a login reminder 3 days before.
  - **Cheap safety net:** before a look rebuild, save the plot to a structure file (StructureTemplate of the plot box) that staff can restore from.
- **Determinism (Phase 1):** two full InteriorMock runs gave byte-identical plots (`new_ki_t3.nbt`, `new_ki_t1.nbt`) and identical renders (all 26 mockup pictures).

---

# Phase 2: how the design was ported (2026-12-13)

What ships is generated, not hand-placed: `make.sh` builds the shells with **PagodaKit** (`tools/fx/PagodaKit.java`,
PagodaMock promoted) from `tools/dojo/hall_t1..3.json`. The recipes now carry the tier parts and the `"pagoda"`
block, and basic has three roofs. DojoKit furnishes the rooms with **DojoRooms** (`tools/fx/DojoRooms.java`,
InteriorMock's `Rooms` moved over) and exports the 375 pieces. The mockup tools are retired; git keeps them at
94319eed.

## Where the shipped dojo differs from the mockups, and why

LM places the base (every part at 0), then one piece per part. Each part's furnishing must therefore depend only on
its own level, or the game would differ from the pictures. `DojoVerify` proves that base plus pieces equals the
whole build, cell for cell, at every state the rig builds. Keeping that true moved a few things:

- **The engawa** (gravel court, boulders, step stones, tsukubai, eave lanterns) is base, in every dojo from the start.
  Its strip is the foundation's, so it cannot be a garden piece. The step stones stand at all four rooms, bought or
  not.
- **The deck's south rail** is left off by the shell (`"railSouth": false`) instead of being removed by the garden.
  The rail's last post on each side wall still stands at the deck's south corners (4 cells the mockup didn't have).
- **The spruce walkway round a ring** is base, round all six ring spots. Its outer row is 11 from the ring's centre,
  past the ring's own box (10). An unbought spot shows the walkway and its five floor lights.
- **The lanterns under the balcony's front** come with the balcony (in the mockup the hall placed them).
- **The meditation altar at levels 1-2:** the scroll hangs in a shallow alcove (the middle shoji bay set one block
  back), in the cell where the level-3 tokonoma's scroll hangs. One cell then shows the altar scroll at every level,
  which is what the rig's check needs.
- **Unbuilt rooms** get two floor lights behind the rope (their front half was at light 0).
- **Garden canopies:** air that a tree crown closes in on every side becomes that crown's leaves. This was the
  masterwork garden's 22-cell sealed-room error, and about 200 cells in all, none visible.
- **The roof tiers' wall bands** and the hall's attic are structure void. Placement leaves them alone, and nothing
  counts them as rooms.
- **Hip ridges** start past the upturned corner cells, which fixes the Phase 1 blemish (the light block under each
  eave corner). They also stop short of a higher tier's eaves.

## Kept interfaces

- The plot is 119 x 58 x 113: DojoKit pins the height (`PLOT_H`), and refuses shells too tall for it.
- Floor 3 and ceiling 18 are unchanged, and so are the ring anchors, room boxes, upper boxes, doors, landing points,
  plinths and plaques.
- No new entities. The block entities per room are as in the table above (at most 2 more in any room).
- **Legacy shells:** LM lays a new hall shape's base over the old build without clearing it. The bases therefore
  also clear every cell the earlier shells filled (hall versions 2 and 4, in `tools/dojo/legacy/`), so no part of
  today's steeper roofs is left floating over the pagoda.
- **The rig's checks:** the index's checks keep their ids. Where the new furnishing replaced the piece a check
  pointed at, `DojoRooms.remark` moves the spot to the piece that now shows the same thing. Eight checks changed
  their block kind:
  - quarters_nook: slab (the tea desk)
  - training_mat2: spruce_planks (the stepped tansu)
  - x11_training_rack: rod (a staff)
  - x11_quarters_tea: pressure_plate (the tray)
  - x11_quarters_shelf: stripped_spruce (the tansu)
  - x11_quarters_rack: fence (the kimono rack)
  - x11_balcony_plant: stairs (the bench)
  - x11_balcony_scroll: now from refined, since basic has no scroll

  Their "what" text says so.

