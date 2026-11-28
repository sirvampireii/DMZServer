## Parts E and K: the mezzanine and the garden (branch `lm-484-hall`)

### What changed

**The generator (pictures first).** The dojo is still authored with the mod-toolkit (`tools/dojo/make.sh`,
`tools/fx/DojoKit.java`, `tools/dojo/hall_t1..3.json`). The mezzanine and every garden level were rendered and reviewed
in `docs/dojo-visuals` before the export, and BuildLint runs over every whole plot (`docs/dojo-visuals/buildlint.txt`:
0 errors; the warnings are the same kinds as 4.7.68's: dark interior floor cells, plain faces, leaf overdraw).

- **Taller hall.** Each recipe's hall body is now two 8-layer storeys (`floorH` 6 -> 8), so every tier's shell and
  roofline rise with it. Index: `ceilY` 14 -> 18, plot size 119 x 50 x 113 -> **119 x 54 x 113** (x and z unchanged;
  the barrier shell part sits at the plot boundary and reads the size from the layout, so it only grows taller).
  `floorY` stays 3. The new index key `hallVersion` is 2.
- **Mezzanine (every hall, whatever is bought):** a walkway along the front of the south wing at the balcony's level
  (floor y 8, people stand at 9), its rail on the hall side, stairs up from the hall floor at the west wall, and a
  gallery up the east wall that joins the spectator balcony (the balcony's rail now opens onto it). Posts only at the
  room partitions: no room door and no ring is blocked (the probe checks all four doors are open).
- **Over the rooms (each room's piece, by level):** the tea room and library loft over the meditation room, the elite
  desks (two desks and chairs) over the master quarters, the training hall open to the roof with a gallery over the
  front of its floor (rail overlooking it) and the style's banners hanging from beams, and the trophy hall double height
  (open to the 16-layer roof) with war banners hanging from beams, lanterns on long chains and, at masterwork, a gold
  frieze and wall banners. The rooms themselves are unchanged (one storey, y 3-7).
- **Garden** (the 45 garden pieces re-exported): 1 a walk round the hall joining the main path, stone lanterns along it
  and by the main path, trees in the corners and the side strips; 2 adds a pond in the east strip (stone rim, lily pads,
  rocks) with benches at both ends, a pavilion behind the hall with benches and a path from the walk, benches either
  side of the main path; 3 adds a sparring yard with wooden posts in the west strip, the dojo's standing banners (main
  path, the walk's corners, the torii, the yard), cherry trees, bamboo, bushes and flowers, and the torii. Nothing goes in
  the outer three blocks of the plot (the barrier shell) or within two blocks of the Visit landing point; the main path
  from the porch to the plot edge is in the base as before.
- **Export lint** (new in `DojoKit export`, the build stops on a failure): every room and garden piece only changes cells
  inside its boxes (so LM can clear it on a rebuild or a downgrade), every trophy hall keeps the plinth spots clear, the
  Visit landing point stays clear, no garden cell in the barrier band.

**Index (`data/legacymechanics/dojo/index.json`).**
- Room boxes are now the ground floor up to the mezzanine floor (y 2-8; was 2-9) and each room has a
  `<room>_upper` box (y 9-17). **The `meditation` box stays the ground-floor room** (one box), so the room effect is
  never given on the tea-room loft (a player standing in the loft is at y 9, outside it).
- `trophyPlinths` (fixed interface with the trophies part): six `[x, y, z]` plot cells on the trophy hall floor, in a row
  against the back (south) wall, y = floorY: `[[67,3,83],[69,3,83],[71,3,83],[73,3,83],[75,3,83],[77,3,83]]`. Every
  trophy_hall piece keeps each spot, the two cells above it and the plaque cell air. The room-facing side is **north**
  (towards the door); for convenience the export also writes `trophyPlaques` (the cell north of each plinth). This part
  writes no Java that reads them.
- `hallVersion`, `mezzanineY`, `views` (viewpoints for pictures and in-game shots) and `checks` (named spots with the
  block each must be, by part and level; the probe reads them back in game).

**LM Java (small).**
- `DojoPlacer.plan`: a changed room also clears and rebuilds its `<room>_upper` box (`boxesOf`); a different hall shape
  places the whole plot.
- `DojoState`: the build signature ends with `|h=<hallVersion>`; a signature without it parses as shape 1, so **every
  existing dojo rebuilds once, whole**, on first load after this ships (the same single rebuild Part F's tier change
  causes; both land in one rebuild). `parse` now reads the `b=` / `h=` parts in any order.
- `DojoLayout.hallVersion` (default 1 when the key is missing).
- `DojoWorld.mapLines` prints both floors: "Upper floor (mezzanine):" with [Balcony] [Walkway] / [Gallery] [Tea room]
  [Trophies, open above] [Elite desks], then "Ground floor:" with the rings, the rooms and the garden. The starred
  upgrade is marked on every floor it shows on. The upgrades page and the upgrade detail page print it unchanged.

### Files
`tools/dmz-adaptive-difficulty/tools/fx/DojoKit.java`, `tools/dojo/hall_t1..3.json`; the re-exported
`src/main/resources/data/legacymechanics/structures/dojo/**` (all 15 sets), `dojo/index.json`,
`assets/legacymechanics/textures/gui/dojo/*` (plans and close-ups re-rendered for the taller hall);
`dojo/DojoPlacer.java`, `DojoState.java`, `DojoLayout.java`, `DojoWorld.java`; `sim/audit_ship_manifest.py` (block
`§ lm 4.8.4 E K`, and two older checks updated for the new signature and plan strings); `docs/dojo-visuals/*`;
probe `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V484Hall.java`, `UiProbe.java` (set `v484` / `v484hall`, full crawl,
a swappable final script, the `hall` final step), `UiClient.java` (`uihidegui on|off`: HUD hidden, 1080p, no pause on lost focus; `uiworldrecord <label>`: closes any menu, then records an in-world shot).

### Deviations and notes for the lead
- The double height is for the trophy hall and the training hall (the training bullet asks for a high ceiling with
  hanging banners); the tea room and the elite desks are lofts on the rooms' ceilings with the hall's roof above them.
- War banners in the trophy hall fly white on a hall with no style yet (LM recolours every banner to a picked one); the
  rest of a style-less hall still has no banners.
- Merge points: `DojoState` (signature/parse hunks only; Part F changes the tier lines), `DojoPlacer.plan` (the first
  `if` and the box lookups; the shell part edits the same path), `UiProbe.onlyChecks` / the full crawl / `finalTick`.
  If the trophies part places a plinth for every trophy (earned or not), the probe's "plinth spots clear" line needs to
  allow its blocks there; today it expects air on a dojo with no trophies.
- The Ultra GUI kit corpus is not refreshed here (only body text of the map changed); the lead's full run refreshes it.

### Probe and rig
- Build: `build.sh` passes every audit (block `§ lm 4.8.4 E K`: 9 checks OK). `make.sh` export lint passes;
  BuildLint 0 errors.
- Rig: `-Duiprobe.only=v484hall` (also runs under `v484` and in the full crawl): **20 PASS, 0 FAIL**, results
  `C:/Users/antho/DMZRig/results/v484-hall/v484hall/uiprobe-script.txt`. Lines `V484 HALL ...`: layout self-test,
  raised hall with upper boxes, all 45 garden pieces, six plinth spots in the index, the both-floor map and the starred
  upgrade on both floors, every index check read back from the placed blocks with every room at 3 and the garden at 1,
  2 and 3 (walkway, stairs, east gallery, training gallery, tea room, elite desks, double-height trophy hall with war
  banners, all four room doors open; garden spots by level), the build check (Visit landing point clear) at each
  garden level, plinth spots clear, everything taken back to 0 (lofts, gallery, banners, pond, posts gone, walkway
  stays), and an old signature without the hall shape rebuilding once and not again.
- **Bug found and fixed by the probe:** the base structure left the garden strips as structure void above the ground,
  so placing the base never removed garden blocks (a garden taken down a level, or a reopen downgrade, kept its trees;
  true since 4.7.68). The base now writes air there. Cost: the 15 base files grow (structures folder 7 MB -> 17 MB on
  disk, the LM jar 6.9 MB -> 7.7 MB).
- In-game screenshots (real client, 1920x1080, HUD hidden, spectator; the arm in two interior shots is DMZ's own
  first-person render): originals in `C:/Users/antho/DMZRig/results/v484-hall/v484hall/ui-rec-hall-*.png`, copies
  (1280x720 JPEG) committed in `docs/dojo-visuals/ingame-484/`:
  - mezzanine: `hall-mezz-walkway.jpg`, `hall-mezz-from-floor.jpg`, `hall-tea-loft.jpg`, `hall-elite-desks.jpg`,
    `hall-trophy-double-height.jpg`, `hall-training-gallery.jpg`, `hall-balcony-link.jpg`;
  - garden: `hall-garden1-se/nw/front/west/east.jpg`, `hall-garden2-se/nw/front/east.jpg`,
    `hall-garden3-se/nw/front/east.jpg`, `hall-garden3-west-yard.jpg`. Level 1 shows the walk, stone lanterns and
    trees; level 2 adds benches and the pond; level 3 adds the torii, banners, bushes and flowers, cherry trees and the
    sparring yard.
- Not fully shown in game: the `garden_east` viewpoint (meant for the pond) sits inside the north-east corner tree, so
  the pond appears only at the edge of the `-se` shots; the pond itself is verified by the block check
  (`garden_pond`, level 2) and in the DojoKit renders (`garden_2_se.jpg`). The test server sends only nearby chunks, so
  the aerial views are taken from inside the plot. The trophy plinths are not placed by this part (the trophies part
  owns that), so no shot shows trophies.
