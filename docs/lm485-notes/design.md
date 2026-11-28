## Part D: dojo room design, visual only (branch `lm-485-design`)

### What changed

**The generator, pictures first.** Everything structural is authored with the mod-toolkit as before
(`tools/dojo/make.sh`, `tools/fx/DojoKit.java`, `tools/dojo/hall_t1..3.json`). Each changed room and tier was rendered
(`docs/dojo-visuals/d485_*`, `front_*`, `outside_*`, `mezz_*`, `garden_*`) before the export. `make.sh` re-exported all
15 structure sets (base and every piece), `index.json` and every `plan_*` / `cu_*` menu texture. The export lint passes,
and BuildLint reports the same 4 `SEALED` errors as 4.8.4 (`docs/dojo-visuals/buildlint.txt`; they come from the
BuildKit shell's roof space, not from this part).

- **D1 Meditation.** From basic: a stone water basin sunk flush into the floor at the room's centre (water in a mossy
  stone-brick rim, a slab edge, lily pads), a floor lantern at each corner, a ring of four cushions facing it, the
  cushion grid round that (cells near the basin left out), and wall scrolls (war-banner colour, so they show before a
  style is picked) on both side walls. The bamboo moved from masterwork to refined. Refined keeps the gravel garden and
  lanterns; masterwork keeps the cauldron and the style banner.
- **D2 Quarters.** The rug at the bed's foot (now 7 x 3) and one potted plant moved to basic. Refined adds a seating nook
  by the west wall: a low two-block table, two chairs on each side, a lantern and candles, and a mat. Masterwork keeps the
  style banner and gets the second plant.
- **D3 Balcony.** The rail lanterns are placed from basic (they came at refined). The back-wall banner row comes at
  refined (it was masterwork). It uses war banners, so it also shows before a style is picked.
- **D4 Training hall.** From basic: a target wall on the west wall (a 5 x 3 target panel in a post frame, on a plank
  sill, with a hay bale) and the mat row by the door (it was masterwork). Refined adds a second mat row in front of the
  drill pieces. The dummy rows are untouched.
- **D5 Trophy hall.** Banner poles (fence, standing war banner facing the room) run down both side walls from basic.
  Refined adds the Hall of Fame plaques between them: two-wide open dark-oak trapdoor boards. The plinth spots stay air
  in every structure, as the lint checks. **Plinth state (code, `DojoTrophies.place`):** when the trophy hall is built,
  every trophy gets a plinth.
  - Earned: the lit plinth (chiseled quartz, an invisible light block in the cell above, the item display, the dated
    plaque).
  - Not earned: the unlit plinth (polished blackstone, no item, no light) with a grey waxed plaque that reads the
    trophy's name, "Not earned yet" and how to earn it on two short lines.

  Both are set again on every build (the same blocks, the same fixed-UUID display), so placing stays idempotent.
  Without the trophy hall nothing is placed (as before), and taking the hall down clears the plinths with its box.
  `award()` is untouched (the hud part owns its toast).
- **D6 Mezzanine.** Basic gets a rug under the tea table (a brown border and a muted colour per style) and a potted
  fern beside each elite desk. **Pick, rail opening:** the middle of the training gallery's floor (9 wide, 2 deep) is
  open, with a rail along the walkway's side and at both ends and a lantern on each corner, so you look straight down
  on the training floor from the walkway itself. Before this the gallery floor hid it unless you walked out to the
  gallery's far rail. The rest of the gallery (both ends, its rail) is as in 4.8.4.
- **D7 Hall shell per tier (pick).**
  - `hall_t1`: hip roof pitch 0.45 (was 0.6), eaves 3 (was 4), no flare, square windows, a plain gable porch (pitch
    0.75, no flare). It reads as a low farmhouse.
  - `hall_t2`: unchanged from 4.8.4.
  - `hall_t3`: roof pitch 0.72 (taller), and the porch is hip-roofed (pitch 1.2) with its own ring eave.

  DojoKit now places all three shells in one frame (`DojoKit.frame`: the largest reach of the three shells round the
  foundation), so the foundation and every index position stay exactly where they were. Over the foundation, every cell
  some tier's shell fills is air in the other tiers' base files, so a tier change, either way, leaves no roof, eave or
  porch remnant outside the hall. A lower roof left under a higher one stays inside the closed roof space, which is
  still structure void, and is not visible. The base files grew only a little (structures 17 MB to 18 MB on disk).
- **D8 Unbuilt room marker (pick).** A room at level 0 gets a smooth-stone outline flush in the floor round its space
  and a rope (a chain between two fence posts with lanterns) across its front, one block inside. The door cell under the
  walkway stays air, which the 4.8.4 `door_*` checks confirm. It is part of the base inside the room's box, so the
  room's piece replaces it when the room is bought, and a downgrade puts it back. It also shows in the menus' empty-room
  close-ups (`cu_<room>_0_t<n>`).
- **D9 Rings.** Each bought ring gets corner dressing 13 blocks from its centre (`RING_OUT_HALF + 1`), on its corner
  lines. That puts it in the columns between the rings and along the side walls, where no ring's 12-block square
  reaches: a post (the style's ring-border block, two logs, an inlay cap, the style's lantern) with the style's banners
  on its north and south faces. Where a hall column already stands there, only the banners go on the column. Spots
  near the balcony or walkway stairs are skipped. The fight surfaces are untouched.
- **D10 Garden.** Level 1 now has a small pond (same centre and rim as refined's, radius 6 along the strip, no loose
  rocks) and the bench pair either side of the main path (it was level 2). Refined's full pond grows over the small
  one, and the pavilion, sparring yard and torii stay level 2 and 3.

**Index changes (`data/legacymechanics/dojo/index.json`):**
- `size` 119 x 54 x 113 becomes **119 x 58 x 113** (only the height; the masterwork roof is taller). The garden boxes'
  top y follows (53 becomes 57).
- `hallVersion` 2 becomes **3**, so the build signature's `h=` changes and every dojo rebuilds once, whole, on first
  load under 4.8.5.
- `floorY`, `ceilY`, `foundation`, `hall`, `rings`, `spawn`, `spectate`, `balcony`, every room box and upper box,
  `trophyPlinths` and `trophyPlaques` are unchanged.
- New: `checks485` (28 named spots for the probe, with "until" markers as negative levels) and 11 new `views`.
- The 4.8.4 check `garden_pond` is now level 1, since the small pond sits on the same spot.

### Files
- `tools/dmz-adaptive-difficulty/tools/fx/DojoKit.java`
- `tools/dojo/hall_t1.json`, `hall_t3.json`
- re-exported `src/main/resources/data/legacymechanics/structures/dojo/**` (all 15 sets), `dojo/index.json`,
  `assets/legacymechanics/textures/gui/dojo/*`
- `docs/dojo-visuals/*` (renders and README)
- `dojo/DojoTrophies.java` (`place`, `lockedLines`, `lockedNbt`, self-test)
- probe `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V485Design.java`, `UiProbe.java` (sets `v485design` and `v485`,
  the full crawl, the `design` final step), and `V484Hall.java` (shape `>= 2`; the plinth spots now hold LM's unlit
  plinths)
- `sim/audit_ship_manifest.py`: block `§ lm 4.8.5 D`, plus two 4.8.4 checks updated (not retired): hallVersion `>= 2`,
  and `garden_pond` level 1 with `garden_pond_full` level 2.

### Deviations and notes for the lead
- D6 pick: I built the "rail opening" as an opening in the gallery floor next to the walkway, railed on the walkway's
  side. My first try was a bay projecting from the gallery's rail; the renders showed it made the walkway's view
  worse, so I dropped it.
- D5 plaques are open trapdoors, not signs: a sign in a structure has no text and anyone could edit it.
- D3 and D1 use war banners (white until a style is picked; LM recolours every banner to a picked design), so the t1/t2
  rooms are dressed even on a new dojo.
- D9 dressing sits outside the arena boxes (±10), because the ring-out half is 12. A ring count that goes down without
  a whole rebuild would leave that ring's posts until the next whole rebuild. Today rings only go up, and a tier change
  rebuilds whole.
- The stale `mezz_*_{melee,strike,evasion}_t*.jpg` renders in `docs/dojo-visuals` were removed by `make.sh` (it only
  renders the mezzanine for Ki Masters since 4.8.4).
- Merge points: `UiProbe.onlyChecks` / the full crawl / `finalTick` (the `design` case), the audit's new block, and
  `DojoTrophies.place` (hud edits `award()` only).
- Ultra GUI kit: no menu text or wire format changed (only the pictures), so the corpus does not need a refresh here.

### Probe and rig
- Build: `build.sh` passes every audit (ship manifest 1128 checks OK, including the block `§ lm 4.8.5 D`, 14 checks;
  intended features 862 OK; ABI intact). `make.sh` export lint passes; BuildLint has the same 4 errors as 4.8.4.
- Rig, real client, `-Duiprobe.only=v485design` (it also runs under `v485` and in the full crawl): **23 PASS, 0 FAIL**.
  Results are in `C:/Users/antho/DMZRig/results/v485-design/v485design/`, with a copy of `uiprobe-script.txt` and the
  key shots (1280x720 JPG) in `docs/lm485-rig/design/`. The lines check:
  - the layout self-test, and the hall shape 3 with every 4.8.4 interface kept;
  - every `checks485` spot read back from the placed blocks for a new dojo (unbuilt markers, the doors under the
    walkway open, ring 1's corner post) and for basic, refined and masterwork rooms, each together with every 4.8.4
    mezzanine and garden check;
  - the build check (Visit landing point clear) at every level;
  - D7: a masterwork hall rebuilt as basic: the roof top goes from y 44 to 34, with nothing left above it;
  - D5: six unlit plinths, then two lit and four unlit, the same after a full rebuild (one item each), and none once
    the trophy hall is taken down;
  - a 4.8.4 (`h=2`) build rebuilds once, then not again.
- The probe found its own bug: the first D7 line read y 57 both times, because the barrier shell's ceiling block sat
  at the top of the column. The probe now skips the barrier when it looks for the roof top.

### In-game screenshots
Real client, 1920x1080, HUD hidden, spectator. All are in `docs/lm485-rig/design/`:

| What | Shots |
|---|---|
| t1 rooms at eye level | `design-t1-meditation`, `-quarters`, `-balcony` |
| Training hall | `design-t1-training`, `design-t2-training` |
| Trophy plinths, lit vs unlit, from the door | `design-t1-trophy-plinths` |
| Walkway over the training floor | `design-t1-walkway-overlook` |
| Hall shells from the street | `design-t1-street`, `design-t2-street`, `design-t3-street` |
| Unbuilt room | `design-t1-unbuilt-quarters` |
| Ring corner dressing | `design-t1-ring-corner`, `design-t3-ring-corner` |
| t1 garden | `design-t1-garden-pond`, `design-t1-garden-benches` |
| Refined rooms | `design-t2-meditation`, `design-t2-quarters` |
| Dojo upgrade pages with the re-rendered Now / After pictures | `design-page-meditation`, `-training`, `-trophy`, `-quarters`, `-balcony`, `-garden`, `-rings` |

What the shots show, including what still looks weak:
- **Trophy plinths:** they read well at a distance. The four unearned plinths are dark blackstone blocks with grey
  plaques. The two earned ones are white quartz with the sword above, lit.
- **t1 quarters:** they still read fairly empty at eye level. The room is 19 x 18, and the rug, bed, shelf and one
  plant fill only its back third. The brief only asked to move the rug and plant down, so I left it there. A
  follow-up could add a basic-tier piece of furniture.
- **Walkway overlook:** from the walkway, the opening's rail fills the bottom of the frame. The training floor and its
  back wall are in view, but the dummy rows near the front sit below the gallery ends. Walking up to the rail gives
  the full view. Whether players actually go up there can't be judged on the rig.
- **Street shots:** with only nearby chunks loaded, these are taken from inside the plot, so they show the porch and
  one wing. The tier difference reads: a low plain wooden roof, the tile roof with a ring eave, and the steep tile roof
  with red posts. The whole-shell comparison is in the renders `front_ki_t1..3.jpg` and `outside_*`.
- **Balcony:** the benches (single stairs every other block) read as loose blocks at eye level. They are 4.7.68's and
  not changed here.
- **Upgrade pages:** every picture shows. The meditation page's Now shows the basin and the After shows refined's
  gravel and bamboo; the quarters page shows the nook; the rings page shows the corner posts round the next ring.
