# Dojo visuals

Every picture here is rendered from the same structures LM places, so a built dojo looks like its picture. The
sections from "LM 4.8.4" down are history: where they differ from the sections above them, the sections above are
current.

## The current look (2026-12-13): pagoda halls, the STYLE_SPEC interiors

In-game proof on the test rig, with each shot beside its render and a verdict per pair: [INGAME_PROOF.md](INGAME_PROOF.md).

The design is [STYLE_SPEC.md](STYLE_SPEC.md); the owner approved it from the Phase 1 mockups, which stay here as the
target the shipped dojo is held to: `pagoda_<view>_ki_t<n>.jpg` (the outside), `pagoda_int_<room>_ki_t<n>.jpg` (the
rooms), `pagoda_int_compare_ki.jpg` (before and after).

- **Every hall tier has three stacked hip roofs** (basic too, the owner's pick): the hall roof, then two smaller tiers
  standing on it, each with flared eaves and lanterns hanging under them. Refined and masterwork turn their eave
  corners up (masterwork the most) and run stone-brick ridges and hips; masterwork puts gold finials on the top ridge.
  Basic keeps birch ridges and no upturn. The roof tiers' wall bands are closed boxes: nobody can get in, and the
  export leaves them structure void.
- **The deck** round the hall is planked (spruce on basic, dark oak above) with a rail, except along the south wing:
  that side is the engawa, open onto a sunk gravel court with boulders, a step stone at each room and a tsukubai.
- **The rooms** are furnished in one grammar from basic up: tatami with heri (brown on basic, gray above), a focal
  wall per room (the hall's tokonoma on the west wall, the meditation altar, the quarters' tokonoma, the trophy dais,
  the training hall's weapon wall), shoji linings (backlit from refined), low warm light hidden under the heri. The
  quarters sleep on a futon (no bed; nothing in LM uses one). The levels each add pieces (STYLE_SPEC "Interiors").
- **Light:** no floor inside any exported dojo is at light 0, at any tier, style or level (`dojo_light.txt`), and the
  cells under light 8 are fewer than before at every tier.
- **The plot stays 119 x 58 x 113**, and every index position (rings, rooms, doors, landing points, boxes, plinths) is
  where it was.

## How they are made: the mod-toolkit, not a new generator

The dojo is authored with the owner's mod-toolkit (`Desktop/Repository/mod-toolkit`, plugged into LM by
`tools/dmz-adaptive-difficulty/tools/toolkit.json`). One command rebuilds everything:

```
bash tools/dmz-adaptive-difficulty/tools/dojo/make.sh          # or: make.sh ki_t2 for one style and tier
```

1. **PagodaKit** (`tools/fx/PagodaKit.java`) builds each tier's hall shell from a recipe (`tools/dojo/hall_t1.json`,
   `hall_t2.json`, `hall_t3.json`) in the toolkit's `japanese` style. It is BuildKit's own build plus what BuildKit has
   no part for: stacked roof tiers (a part with `"tier": n` stands on the roof below), and the recipe's `"pagoda"`
   block: `ridge` (the ridge and hip material), `upturn` (half blocks at each eave corner), `finials`,
   `lanternEvery` (lanterns under every tier's eaves), `deck` and `rail` (the veranda; `"railSouth": false` leaves the
   engawa side open). It lives in the project, not the toolkit, because the toolkit folder is not under version
   control. BuildKit also builds the earlier hall shapes in `tools/dojo/legacy/` (hall versions 2 and 4): LM lays a new
   hall shape over the old build without clearing it, so the bases clear every cell those shells filled.
2. **DojoKit** (`tools/fx/DojoKit.java`, LM's own toolkit class) fills the one gap BuildKit has no part for: the
   rooms inside one hall; **DojoRooms** (`tools/fx/DojoRooms.java`) furnishes them in the STYLE_SPEC grammar. It reads every position from the recipe's `"dojo"` section: ring anchors, the south-wing
   rooms, the balcony, the doors and the landing points. Phase 2's placement code reads the same section. DojoKit
   also places the style banners, the grounds (path, stone lanterns, SceneKit trees, torii) and a DetailKit weathering
   pass, and renders the pictures with BlockRender. It builds a dojo from its state, the one LM keeps (rings, each
   room's level, the style), so a new dojo, a grown one and every upgrade in between come from the same code.
   `DojoKit upgrade <state> <upgrade>` renders what one upgrade adds: Now, After and Where (see below).
3. **The checks**, all run by `make.sh`, which stops on a failure:
   - **BuildLint** on every whole plot the pictures show (`buildlint.txt`): no errors (no sealed rooms).
   - **The export lint** in `DojoKit export`: every piece inside its boxes, the plinth and plaque cells air, the Visit
     landing point clear, and no floor inside at light 0 in any empty or fully built dojo.
   - **DojoVerify** (`dojo_checks.txt`): the index's checks (the spots the rig's V484Hall and V485Design probes read
     back in game) at the states those probes build, every style, and the proof that the base with its pieces laid
     over is the whole build, cell for cell, at every one of those states.
   - **DojoStats dark** (`dojo_light.txt`): light-0 floor cells inside for every tier, style and level.
4. **The menu mockups come from the real LM client**, in the current look (Saiyan Royal, the Sparring accent). The
   UI probe's mock mode (`tools/lm-ui-probe`, "Menu mockups" in its README) builds the proposed pages with LM's own
   screen-spec API, the real client draws them, and the rig shoots each one at GUI scales 2, 3 and 4.
   `mock_compose.py` then puts DojoKit's pictures into the room the pages leave for them. Those pictures are the one
   new menu element; everything else in the shots is the client as it is today.

What ships, written by `DojoKit export` into the mod's resources:

- `data/legacymechanics/structures/dojo/t<tier>_<style>/`: per hall tier and style (`none` before a style is picked),
  `base.nbt` (the empty hall) and a piece per ring (`arena_1..6`) and per part level (`<part>_1..3`): 15 folders,
  375 files. LM places the base, then the pieces of what the dojo owns.
- `data/legacymechanics/dojo/index.json`: the plot (size, floor, ceiling, foundation), the ring anchors, the landing
  points, each part's boxes, the plinths, the views and checks for the rig, `hallVersion`, and every piece's position.
- `assets/legacymechanics/textures/gui/dojo/`: the menus' plans and close-ups.

The whole plots (`build/dojo/nbt/dojo_start.nbt`, `dojo_<style>_t<tier>.nbt`) and the bare shells are build inputs
and picture sources only.

## In the game (Phase 2, after approval)

- `DojoKit export` writes what LM ships: per hall tier and style the empty hall and a piece per ring, room level,
  balcony level and garden level, the plot index, and the menu pictures. `DojoPlacer` places them in the dojo world the
  way DragonMineZ places its tournament grounds (chunk tickets, a time budget per tick, checks when done). A purchase
  rebuilds only its part; a new hall tier or style rebuilds the plot.
- The menus are the ones on this page: the main menu's Spar Board and My dojo tiles, the Dojo tab and the upgrade
  list with the hall's floor plan, and each upgrade with Now, After and Where. KaiPath players get a text map of the
  hall in the same place.

## The dojo is one Japanese hall, and it starts empty

Every room is inside the hall. Only the garden and grounds are outside. A new dojo is the hall, empty except the free
sparring mat (`plan_start.jpg`, `outside_start.jpg`); each upgrade builds its part into it:

- **Sparring arenas:** up to six rings in two rows of three on the hall floor, 17 x 17 each. Space for a ring you
  haven't bought is plain floor. The hall's look follows the rings, like LM's look tier: 1-2 rings basic, 3-4 refined,
  5-6 masterwork.
- **Spectator balcony:** a mezzanine along the north wall with a rail, benches and stairs at the west end.
- **Training hall, meditation room, trophy hall, master quarters:** rooms in the south wing. A room appears when it is
  bought (shoji walls, a sliding-door gap from the hall floor) and gains something at each level (STYLE_SPEC
  "Interiors"): the training hall a weapon wall, makiwara and a katana stand, then a stepped tansu and a clerestory,
  then a curtained alcove; the meditation room a zendo round the basin facing an altar, then the gravel beds and
  bamboo, then a tokonoma; the trophy hall a procession runner to a dais, then a coffered plinth row, then a gold
  frieze and a backlit end wall; the quarters a futon, a tea desk and a tokonoma, then a byobu and an oshiire, then
  noren. Until a room is bought its floor shows a stone outline, a rope and two floor lights.
- **Garden grounds:** the path is always there. Level 1 adds stone lanterns, 2 trees, 3 cherry trees and a torii.
- **The entrance porch** with the main doors, and a noren in the style's colour once a style is picked.

## Tiers set the materials, styles set the accents

| Part | Basic | Refined | Masterwork |
|---|---|---|---|
| Foundation | Cobblestone | Stone bricks | Polished blackstone |
| Walls and posts | Birch walls, spruce frame | White shoji, dark oak frame | White shoji, vermilion (mangrove) frame |
| Roof | Wood, three stacked roofs, birch ridges | Deepslate tile, three roofs, upturned corners, stone ridges | The same, the strongest upturn, gold finials |
| Floors | Oak; tatami rooms and rings, brown heri | Spruce; tatami, gray heri | Dark oak; tatami, gray heri |
| Grounds | Path and stone lanterns | Adds trees | Cherry trees and a torii |

| Style | Accent | Training area |
|---|---|---|
| Ki Masters | Sky blue and cyan, soul lanterns | Focus stones with end rods; a beacon at masterwork |
| Melee | Crimson | Straw dummies with arms, targets |
| Strike Moves | Orange and iron | Anvils on iron |
| Evasion | Green and lime | Bamboo poles, azalea |

A style shows in the banners round the hall, the noren, the ring borders and inlays, the hall banners, the cushions
and the training pieces. It never changes the building.

## Pictures

- `sheet_plan.jpg`: floor plans with the roof off, labeled. Rows are Ki Masters, Melee, Strike Moves and Evasion;
  columns are basic, refined and masterwork. Single images: `plan_<style>_t<tier>.jpg`.
- `sheet_arena.jpg`: the hall floor from the spectator balcony (`arena_*.jpg`).
- `sheet_training.jpg`: the training area from its door (`training_*.jpg`).
- `sheet_outside.jpg`, `sheet_front.jpg`, `sheet_night.jpg`: the plot from above, from the path, and at night.
- `*_start.jpg`: a new dojo (plan, outside, front, night, the hall floor).
- `upgrade_<name>_now.jpg`, `_after.jpg`, `_map.jpg`: what one upgrade adds. Now and After are close-ups of that part
  of the dojo with the roof off; Where is the floor plan with the part in green. From a new dojo: `ring2`,
  `training1`, `balcony1`, `garden1`; from a grown Ki Masters dojo (4 rings, every room at level 1): `ring5` (the hall
  becomes masterwork) and `meditation2`.
- The menus at GUI scale 3, drawn by the real LM client (`menu_<page>_gs2.png` and `_gs4.png` are the other scales):
  - `menu_main_menu.png`: the main menu with the Spar Board and My dojo tiles.
  - `menu_spar_board.png`: the Spar Board with posts.
  - `menu_my_dojo.png`: My dojo for a new dojo, with its floor plan.
  - `menu_upgrades.png`: the upgrade list with LM's names and costs, and the plan.
  - `menu_upgrade_ring2.png`, `menu_upgrade_training1.png`: one upgrade, with Now, After and Where above the cost
    and the Buy button.
- `buildlint.txt`: BuildLint's findings for every structure; `dojo_checks.txt`, `dojo_light.txt`: the checks above.
- `pagoda_*.jpg`: the Phase 1 mockups the owner approved (kept by `make.sh`); `pagoda_phase2_stats.txt`: the
  shipped dojo against the plots from before the rework and against the mockups.
- `ingame_*.png`: the shipped dojo photographed on the test server at the mockups' angles.

## Navigation (3 taps or fewer)

The main menu's "Sparring & Dojo" tile becomes **Spar Board**, and "Dojo wars" becomes **My dojo** (wars move
inside it).

| From the main menu | Taps |
|---|---|
| Spar Board | 1 |
| Accept a post, post a spar, watch | 2 |
| Challenge a player | 3 (Spar Board, Challenge a player, pick) |
| My dojo | 1 |
| Visit dojo, Upgrades, Style and bonus, Wars, Members and elites, Browse dojos | 2 |
| Buy an upgrade, pick a style or bonus, declare or join a war, visit another dojo | 3 |

## History: LM 4.8.4, the mezzanine and the garden (pictures first)

Rendered by `make.sh` from the same structures LM ships, before the in-game proof:

- **The hall is taller** (each recipe's hall body is two 8-layer storeys, `floorH` 8; the plot is 119 x 54 x 113,
  ceiling y 18). Every hall has a **mezzanine walkway** along the front of the south wing at the balcony's level, stairs
  up from the hall floor at the west wall, and a **gallery up the east wall joining the spectator balcony**. Posts stand
  only at the room partitions, so no room door and no ring is blocked.
- Over the rooms: the **tea room and library loft** over the meditation room (shelves, low tea tables on cushions;
  refined adds lecterns and a second table, masterwork a banner and a kettle; cosmetic, the meditation effect stays on
  the ground floor), the **elite desks** over the master quarters (two desks and chairs), the **training hall open to
  the roof** with a gallery overlooking its floor and the style's banners hanging from its beams, and the **trophy hall
  double height** with war banners hanging from its beams and six plinth spots kept clear along the back wall for LM's
  trophies (`trophyPlinths` in the index).
- `mezz_section_ki_t<n>.jpg` (the south wing cut open), `mezz_plan_ki_t<n>.jpg` (the upper floor from above) and the
  views the test rig photographs in game: `mezz_walkway`, `mezz_front`, `mezz_tea`, `mezz_desks`, `mezz_trophy`,
  `mezz_gallery`, `mezz_link` (Ki Masters, each tier).
- **The garden** is a designed outdoor space in the strips round the hall, each level adding to the last: 1 a walk
  round the hall joining the main path, stone lanterns, trees; 2 a pond (stone rim, lily pads) with benches, a pavilion
  behind the hall, benches by the main path; 3 a sparring yard with wooden posts, the dojo's banners, cherry trees,
  bamboo, bushes and flowers, a torii. `garden_<0-3>_se.jpg` / `_nw.jpg` and `sheet_garden.jpg`.
- The export lint (in `DojoKit export`) refuses a piece that changes cells outside its boxes, a trophy hall without its
  plinth spots clear, a garden in the barrier band at the plot edge, or a blocked Visit landing point. The index also
  carries `views` and `checks` (named spots with the block each must be), which the UI probe's `V484Hall` reads back
  from the placed blocks in game.

## History: LM 4.8.5, the rooms stop reading empty, and the hall tier reads from the street (pictures first)

Rendered by `make.sh` from the same structures LM ships, before the in-game proof (`docs/lm485-rig/design/`):

- **Hall shells per tier** (`hall_t1..3.json`; `front_*`, `outside_*`, `d485_street_*`): basic is a low wood-shingle hip
  roof (pitch 0.45) with short straight eaves, plain square windows and a plain gable porch; refined is the 4.8.4 shell
  (ring eave, flared tile roof); masterwork has a steeper roof (pitch 0.72) and a hip-roofed porch with its own ring
  eave. DojoKit places every tier in one frame round the foundation, so every index position stays where it was; only
  the plot grows taller (119 x 58 x 113). Over the foundation the cells any tier's shell fills are air when this tier
  leaves them empty, so a tier change leaves none of the old roof, eaves or porch standing.
- **Meditation**: from basic a stone water basin set flush in the floor at the room's centre (lily pads, a slab rim, a
  floor lantern at each corner), a ring of cushions facing it, the cushion grid round that and wall scrolls on the side
  walls; refined adds the gravel garden and the bamboo (it was masterwork's). `d485_med_eye_*`.
- **Master quarters**: the rug at the bed's foot and a potted plant from basic; refined adds a seating nook by the west
  wall (a low table, chairs, a lantern). `d485_quarters_eye_*`.
- **Spectator balcony**: the rail lanterns from basic, the back-wall banner row from refined. `d485_balcony_eye_*`.
- **Training hall**: a target wall on the west wall and the mat row by the door from basic, a second mat row in front of
  the drill pieces from refined; the dummy rows are unchanged. `d485_training_eye_*`.
- **Trophy hall**: banner poles down both side walls from basic, Hall of Fame plaques between them from refined. The
  plinths are LM's (code): every trophy gets one when the trophy hall is built, lit when earned, unlit when not.
- **Mezzanine**: a rug under the tea table and a plant by each elite desk from basic; an opening in the gallery floor
  (railed on the walkway's side) so the walkway itself looks down on the training floor. `d485_overlook_*`.
- **Unbuilt rooms**: a smooth stone outline in the floor and a rope across the front (`d485_unbuilt_start.jpg`,
  `cu_<room>_0_t<n>` in the menus).
- **Rings**: corner posts in the style's ring colour with the style's banners, 13 blocks from the ring's centre in the
  columns between the rings, outside every ring's 12-block ring-out half. `d485_ring_corner_*`.
- **Garden**: from level 1 a small pond in the east strip and the bench pair by the main path; the full pond, the
  pavilion, the sparring yard and the torii stay level 2 and 3. `d485_garden_pond_*`, `d485_garden_benches_*`.
