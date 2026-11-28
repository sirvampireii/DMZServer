# LM 4.8.4 build notes

Dojo trophies, rooms, barriers, mezzanine, hall tiers, ranked gate 5, maxed-page image, tap-to-promote, no banner item,
garden, war colosseum, board spar heal + keep-in, and dojo navigation (Part N, owner addition).

| | |
|---|---|
| Branch | `lm-484-dojo-trophies-rooms-barriers` (off `main` at 86764e6c) |
| Manifest row | `lm-484-dojo-trophies-rooms-barriers`, checks in the `§ lm 4.8.4` blocks of `sim/audit_ship_manifest.py` |
| Probes | `V484Trophies`, `V484Rules`, `V484Shell`, `V484Hall`, `V484Menus`; all with `-Duiprobe.only=v484`, each alone with `v484trophies`, `v484rules`, `v484shell`, `v484hall`, `v484menus` |
| Part notes | `docs/lm484-notes/` (`trophies.md` A F, `rules.md` B C G M, `shell.md` D L, `hall.md` E K, `menus.md` H I J N) |

The work was built in five parts on their own branches (`lm-484-trophies`, `-rules`, `-shell`, `-hall`, `-menus`) and
merged here. Each part's notes hold the details, the files touched, its probe lines and its own rig results.

## What shipped

- **A. Trophies.** Six display-only trophies on the dojo record (which, when, which dojo), awarded once from their
  hooks; Ranked Force counts on a dojo-level counter. Each earned trophy stands in the trophy hall (tier 1 or more) as a
  plinth, an item display and a plaque, placed by code after every build from the layout's `trophyPlinths`. Dojo Home
  shows the count; the full list (earned with the day, or locked with the condition and progress) is one tap away.
  Disband loses them; reopen keeps them.
- **B. Meditation room.** A member in their own dojo's meditation room (ground floor box, tier 1 or more) carries
  MASTERY_GAIN amplifier 1 (1.5x), refreshed each second, never removed. Owner revision: Momentum's hit scale takes the
  higher of the mastery effect and Momentum, never both. This also applies to a bought mastery boost with Momentum
  (1.5x bought + Momentum = 1.5x, 2x bought + Momentum = 2x; before 4.8.4 they multiplied).
- **C. Training hall.** At tier 3, a member on their own plot carries TP_GAIN amplifier 3 (2x), not in a board or war
  bout, not under the death TP penalty. What doubles: the mentor share and DMZ's own passive TP on the plot. Ranked spar
  payouts and war rewards do not (probe: x0.99 and Dojo Points only). No dummy payout was added.
- **D. Barrier shell.** Three layers of barrier on the sides and top of every plot, sized from the layout, placed only
  into air after each build, landing points kept free, bottom open for the fall catch. Halls built before 4.8.4 get
  theirs once per server run. Disband clears it with the plot.
- **E. Mezzanine.** Storeys are taller (plot 119 x 54 x 113, `ceilY` 18). Tea room and library loft over meditation,
  elite desks over the quarters, gallery over the training floor, walkway joined to the spectator balcony, double-height
  trophy hall with war banners. Room boxes are ground floor only (y 2-8); new `<room>_upper` boxes hold the lofts. The
  text map shows both floors.
- **F. Hall tier by share.** Basic under 34%, refined 34-66%, masterwork above 66% of all upgrade tiers (29, computed
  from the catalog). Recomputed on every buy, reopen and load; the Hall line shows the share and the next threshold.
- **G. Ranked gate 5.** Every copy reads the constant.
- **H. Maxed upgrade page** shows that room's max-tier close-up alone (picture clients); tracks with tiers left keep
  the map; capacity unchanged.
- **I. Members.** Tap a disciple's name to make them an elite (confirm step, rule errors inline); "View" on the row
  opens the member page; "Step down" unchanged.
- **J. Banners need no item.** The in-menu editor is the way to pick a banner on the pick page and at founding step 3.
  Copying a carried banner stays as an option; nothing is ever taken.
- **K. Garden.** Level 1: walks, stone lanterns, trees. Level 2: pond, benches, pavilion. Level 3: sparring yard
  with posts, banners, cherry trees, bamboo, flowers, torii. All 45 pieces re-exported.
- **L. Colosseum.** New wars are fought in a colosseum: the same 81 x 81 floor and stone ring, a pit below ring-out
  depth, a podium wall with a glass front, eight seating tiers on all four sides, four arched gates, a colonnade and 24
  war banners in each dojo's colours. Nothing stands within the 60-block ring-out. Waiting fighters sit on the south
  seats. Built as a budgeted job; sign-up waits for it.
- **M. Board spars.** The first knockdown per fighter per bout heals (while Friendly Fist guards the pair); the second
  is the KO. Stepping or flying past the ring edge puts the fighter back at the centre; leaving the dojo world, falling
  below the floor or a command teleport still ends the bout. Wars unchanged.
- **N. Navigation.** A disciple may found their own dojo (only an owned open dojo blocks founding; a closed one
  reopens). "Your dojos" sits in one fixed row on every Dojo page for players in more than one dojo. "Recruit
  disciples" on Members opens the Recruit tab. "Training bonds" is "Masters & Disciples" everywhere (label only).

## Picks

Every pick in the brief was left un-struck and shipped as written (1.5x, 2x, 100 / 100, 34 / 66, the garden levels,
"View" on the row, the banner copy option kept, the free heal only under Friendly Fist). Part B's Momentum rule was
changed by the owner's revision (max, not the step-aside first built).

## Deviations

- The war ring's four quartz corner posts were inside the fight area; they are flush sea lanterns now.
- Waiting war fighters sit on the south seats (the old stands were inside the 60-block ring-out).
- Trophies stand only once the trophy hall is built; until then Dojo Home says to build it.
- Existing dojos rebuild once, whole, on first load (hall shape `h=2` and the share tier).
- The base structure now writes air over the garden area, fixing a 4.7.68 bug where a garden downgrade kept its
  trees. The jar grows from 6.9 to 7.7 MB.
- The mentor page's short title is "Masters", so the footer reads "Back to Masters" ("Back to Masters & Disciples" is
  too wide for a footer button). Its header and every button still say "Masters & Disciples".
- The founding message is one line ("You founded X: one ring and 15 Dojo Points to start.") so the Home it lands on
  fits. On a fully built track, text clients see only the floor that part is on.
- At bout start the room pulse takes back only its own 2x TP effect, so a fighter accepting from their own plot never
  carries 2x into a ranked bout.

## Verification

Per the owner's rule, only the edited menus and the changed flows were checked.

- build.sh: every audit passes.
- Each part's own rig run: trophies 29/0, rules 36/0, shell 23/0, hall 20/0, menus 52/0.
- Combined run (`-Duiprobe.only=v484`): the first merged run (`DMZRig/results/v484-all`) was 148/1, Dojo Home over
  the 300 px height with the trophy list and the N2 row. Fixed by moving the list to its own Trophies page; the
  combined run is then **151 PASS / 0 FAIL** (`DMZRig/results/v484-all-menus/v484/uiprobe-script.txt`), every one of
  the 95 pages it opens within 300 px.
- In-game screenshots: the mezzanine and garden levels 1-3 in `docs/dojo-visuals/ingame-484/`; the colosseum in
  `DMZRig/results/v484-shell/v484shell/ui-rec-colo*.png`; the trophy hall in
  `DMZRig/results/v484-trophies/v484trophies/ui-rec-trophies*.png`; the edited menus in `DMZRig/results/v484-menus/`.

## Deploy

Forge jar change: full restart. Every dojo rebuilds once on first load (budgeted). No data migration: new record
fields default empty. The requireLmClient gate and the 4.8.3 admin leaves are unchanged.
