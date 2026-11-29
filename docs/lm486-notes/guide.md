# LM 4.8.6 — part E (Sparring & Dojo guide)

Branch `lm-486-guide` (off 988e97b6). Probe set `-Duiprobe.only=v486guide` (also under `v486` and in the full crawl
after `V485Design.run`, which is after `V484Menus.run`). Rig output:
`C:/Users/antho/DMZRig/results/v486-guide/v486guide/uiprobe-script.txt`, committed copy and screenshots in
`docs/lm486-rig/guide/`.

A show-once guide for Sparring and Dojo, built the way the 4.7.63 Difficulty guide is: four short steps, one guide per
account, finishing or skipping marks it done, later opens go straight to Home, and a button on each Home replays it.

## What changed

- **`gui/ultra/SparringTutorial.java` (new).** Mirrors `DifficultyTutorial`:
  - Record key `lm_sparring_tutorial` in the player's LM record (`LmPlayerStore.root(accountUuid)`), the same shape as
    `lm_difficulty_tutorial`: missing key = not done; `markDone` writes `{done: true, at: <ms>}` and flushes at once.
  - Page ids `spar_guide` (Step 1), `spar_guide_first` (Step 2), `spar_guide_ring` (Step 3), `dojo_guide` (Step 4);
    do-action `spar_guide_done`.
  - `route(page, done)` is pure: the four guide ids always open their step; the Home ids (`""`, `main`, `home`,
    `dojo`, `dojo_home`) open Step 1 when not done and Home when done; every other id is `OTHER` (never rerouted).
  - `openStep` draws the steps. Steps 1 to 3 on screen `spar` (title Sparring, tabs Home | Leaderboard | Spar Board,
    Home active); Step 4 on screen `dojo` (title Dojo, tabs Home | Upgrades | Wars, Home active). Each step: header
    `Step N of 4 - <title>` (gold bold), `Progress [x] [x] [ ] [ ]`, the body, one confirm button, `footerGuide`
    (Back + Skip guide). Step 1 Back = main menu (`nav:hub`); Step 2 Back = Step 1; Step 3 Back = Step 2; Step 4 Back
    = `go:spar|spar_guide_ring`. Step 2 has "Open the Spar Board" (`page:sparboard`, a live link that does not mark
    done) beside "Next: In the ring". Step 3's Next is `go:dojo|dojo_guide`. Step 4's confirm is
    "Got it - take me to Dojo Home".
  - `handle(viewer, data, screen, action)`: `spar_guide_done` marks done and opens Dojo Home (`dojo|home`) when the
    step is on the dojo screen (Step 4), else Sparring Home (`spar|main`).
  - `selfTest()` pins: the four ids open their step for done and not-done; every Home id opens Step 1 not-done and
    Home done; replay never clears the mark; 23 other ids (board, board pages, challenge, post, accept, result,
    leaderboard, weights, settings, every Dojo tab and page, the Difficulty guide ids) are never rerouted; every label
    row is one line and every step within 10 body lines (12 with header and dots, about 294 px); ASCII only; the
    numbers come from the constants.
- **`DifficultyGuide`**: `stepLabel(step, total)` and `dots(step, total)` overloads; `dots(step)` now calls
  `dots(step, STEPS)` (same output). The Difficulty guide's calls are unchanged. Self-test adds the 4-step case.
- **Routing hooks** (server side, so every client is the same): first thing in `UltraSparScreens.open` and in
  `UltraDojoScreens.openSystem`, `if (SparringTutorial.openStep(player, SparringTutorial.route(lower, done))) return;`.
  Nothing else in those methods changed.
- **Replay buttons.** Sparring Home: "How sparring works" (`page:spar_guide`) in the right cell of the "Open the Spar
  Board" row (no new row). Dojo Home: "How sparring and dojos work" (`page:spar_guide`, helper `guideButton`): with no
  dojo, right of "Found a dojo (free)" / "Reopen <name>"; with a dojo, the free left cell of the last row beside
  Trophies; in two dojos ("Your dojos" keeps that cell, the 4.8.4 N2 place) it gets a row of its own.
- **`UltraGuiActions`**: one hook before `DojoFounding.handle`: `SparringTutorial.handle(viewer, data, safeScreen,
  parts.action)`.
- **`PageRegistry`**: `spar|spar_guide` "How sparring works" (searchable; keywords guide tutorial help how dojo start),
  items `spar|spar_guide_first`, `spar|spar_guide_ring`, `dojo|dojo_guide`. `REPLAY_SPAR` beside the Difficulty
  `REPLAY` set (the "never a parent outside the guide" rule now reads both through `replays(key)`). `MUST_FIND` gains
  "how sparring works", "guide" and "tutorial" -> `spar|spar_guide`.
- **Boot self-test**: `SparringTutorial.selfTest()` beside `DifficultyTutorial.selfTest()` in `LmGuiNetwork`.
- **Audit**: block `--- § lm 4.8.6 E ---` in `sim/audit_ship_manifest.py` (14 checks: manifest row, record shape,
  route cases, routing hooks, board never rerouted, step header/dots overloads, buttons and footers, Skip/Got it
  landing, numbers from constants, one-line rows, replay buttons, registry, nothing else touches the key, boot
  self-test, probe).

## Files

- `tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/SparringTutorial.java` (new)
- `.../gui/ultra/DifficultyGuide.java` (two overloads, self-test line)
- `.../gui/ultra/UltraSparScreens.java` (routing hook in `open`, Home replay button)
- `.../gui/ultra/UltraDojoScreens.java` (routing hook in `openSystem`, Dojo Home replay button, `guideButton`)
- `.../gui/ultra/UltraGuiActions.java` (the `spar_guide_done` hook)
- `.../gui/ultra/PageRegistry.java` (four entries, `REPLAY_SPAR`, `MUST_FIND`)
- `.../net/gui/LmGuiNetwork.java` (boot self-test)
- `tools/dmz-adaptive-difficulty/sim/audit_ship_manifest.py` (block E)
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V486Guide.java` (new), `UiProbe.java` (sets `v486`, `v486guide`, full
  crawl, and the probe account marks the guide done at the start of every run; V486Guide clears it for its own checks
  and puts it back)
- `tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl` (the guide pages and the two Homes from this run)

## Constants

All four constants named by the brief exist under those names: `DojoCatalog.RANKED_GATE` (5 on this base; part D makes
it 3), `DojoWar.SIGNUP_MS` (60 000), `BoardSpar.FF_SAVES` (10), `DojoCatalog.FOUNDING_GRANT` (15). Step 3's "five
minutes" also comes from the code: `DojoCatalog.BOUT_TIMEOUT_MS` (so it reads "5 minutes", digits). Nothing was added.
The copy pluralizes from the number (1 spar / 3 spars).

## Deviations from the brief and why

1. **Copy trimmed to fit one line per row.** The body wraps at 57 characters (426 px menu, `bodyTextFitPx` / 7 px a
   glyph), and the brief also asks that every label/value row fits one line ("no wrapped rows"). 23 of the brief's 24
   rows were longer than 57 characters, so each label row was shortened, keeping the facts and the brief's labels. The
   opening sentences and the closing lines wrap to two lines as the Difficulty guide's do. Every row is pinned to one
   line by the boot self-test and the rig. Final copy:
   - Step 1: "Sparring is how you fight other players for real stakes - in a ring, with rules." / Friendly: practice.
     No TP, no cost, nothing lost. / Ranked: pays spar TP and counts on the leaderboard. / The gate: ranked opens
     after N friendly spars that count. / Where: a dojo ring. No dojo, no spar - join or found one. / "You only see
     this guide once. Replay it any time from Sparring Home or Dojo Home."
   - Step 2: "Post on the board, or challenge one player. Four choices on the post:" / Kind: friendly or ranked (dim
     until the gate opens). / Wager: optional, coins or Dojo Points. Winner takes both. / Looking for: TP, Potential
     Unlock (friendly) or anything. / Accepting: check the kind and stake. You match the wager. / "When they accept,
     you're both sent to the poster's ring."
   - Step 3: "You're in the poster's ring. 5 minutes on the clock, most damage wins." / Keep fighting: hit early, keep
     hitting, or the bout ends. / Friendly Fist: 10 saves a bout, then a knockdown is a KO. / Step out: you're put
     back. Warp away and you lose. / Give up: forfeit on the Spar Board. They win the wager. / Afterwards: see what
     you earned, and ask for a rematch.
   - Step 4: "A dojo is your team's home. You spar in its rings, fight wars as a team, and train with a master." /
     Found or join: it's free. Your first dojo gets 15 points. / Points: host spars, train, win wars. Spend on
     upgrades. / Wars: master or elite declares. Join within 60 seconds (the Join the war button). / Build: master only. An upgrade can
     destroy your builds. / Rooms: meditate for mastery, train for TP, more per tier.
2. **No em dashes, no "teleport".** LM's audits ban non-ASCII in menu strings (`audit_no_section_sign.py`) and the
   word "teleport" in menus (`audit_gui_tp_copy.py`: TP means training points). The brief's "—" became " - ";
   "teleported to the poster's ring" became "sent to the poster's ring"; "Teleport out" became "Warp away".
3. **Rendering lives in `SparringTutorial`**, not in `UltraSparScreens` / `UltraDojoScreens`: the steps still draw on
   the Sparring and Dojo screens with their tabs, but other parts edit those two classes in parallel, so the step pages
   sit in the new class and the screen classes only carry the routing hook and the replay button.
4. **Dojo Home in two dojos** gets one extra row for the replay button (the other layouts add none). The rig measures
   that page against the 300 px budget.
5. **The probe account marks the guide done at the start of every rig run** (`UiProbe.crawl`), so every older check
   that opens Sparring or Dojo Home still sees Home. V486Guide clears and restores the mark for its own checks.

## Probe results

Rig set `v486guide` with the real client (screenshots on): **28 PASS, 0 FAIL**
(`C:/Users/antho/DMZRig/results/v486-guide/v486guide/uiprobe-script.txt`, copy in
`docs/lm486-rig/guide/uiprobe-script.txt`). Boot self-tests passed in strict mode (the first run caught a 58-character
Wars row in the boot self-test; the row now reads "Join within 60 seconds", matching the "Join the war" button).

- FRESH: a fresh account (key removed) opening Sparring (main, home) or Dojo (main, home) gets Step 1 with header,
  dots, Next, Back to main menu, Skip guide and the once line; Home tab active.
- WALK: Next walks 1 -> 2 -> 3 -> 4 (Step 3's Next lands on `dojo|dojo_guide` with tabs Home, Upgrades, Wars); Back
  walks 4 -> 3 -> 2 -> 1; nothing marks done. "Open the Spar Board" on Step 2 (same row as Next) opens the real board
  and does not mark done.
- BOARD: not done, the Spar Board, pick_challenge, board_post, leaderboard, result, dojo_upgrades, dojo_wars,
  dojo_list, dojo_mine and the challenge toast link (`go:spar|sparboard`, from the hub) never open the guide.
- SKIP / GOT IT: Skip on Steps 1, 2, 3 marks done and lands on Sparring Home; Skip and Got it on Step 4 land on Dojo
  Home. The record is `{done: true, at: <ms>}`.
- DONE: a done account opens Sparring Home and Dojo Home (main and home) directly; the replay button sits beside
  Open the Spar Board / Found a dojo / Trophies, and on its own row in two dojos.
- REPLAY: either Home's button opens Step 1, the mark stays, the Home is Home again after; every step id opens its
  step on a done account (either screen); the hub search finds the guide for "how sparring works" and "tutorial".
- SLOT: a character slot switch (`PrestigeCharacter.switchedIn`) and a record reload keep the mark.
- FIT: every step's header and label rows are one line each; all 44 pages opened fit the 300 px budget. Panel heights:
  Step 1 268 px, Steps 2-4 255 px, Sparring Home 273 px, Dojo Home 264 / 273 / 295 px (no dojo / one / two dojos).
  At 1080p GUI 3 everything draws at scale 1.0; at GUI 4 at 0.85-0.98 with no scroll. The client log has no cut label
  (`cut=true` count 0).

Screenshots (1280x720 JPG from the 1080p shots), `docs/lm486-rig/guide/`: `step1..4-gs3.jpg`, `step1..4-gs4.jpg`,
`spar-home-gs3/4.jpg`, `dojo-home-no-dojo-gs3/4.jpg`, `dojo-home-one-dojo-gs3/4.jpg`, `dojo-home-two-dojos-gs3/4.jpg`.

Ultra GUI kit: `tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl` gains the four guide pages and its `spar|main` and
`dojo|home` records are replaced with this run's (they now carry the replay button). Checked by script (buttons 80 px
or wider, inside the panel, ASCII labels); the kit's Java `LmCorpusTest` was not run (it needs the KaiPath overlay
build).

## Not verified

- A real race change or DMZ reset in game. The probe proves a slot switch and a relog; the audit proves no LM code
  other than `SparringTutorial` reads or writes `lm_sparring_tutorial` (the reset and clear paths remove named keys
  only).
- The copy with part D's `RANKED_GATE = 3` (this base still has 5; the row is 57 characters with either one-digit
  number, and the boot self-test fails if a later change makes it wrap).
- The full matrix (only the `v486guide` set ran, per the owner rule).

## Concept doc updates

- `dojo-spar-challenge-concept.md` §1: add "A show-once Sparring & Dojo guide (four steps: what sparring is, your
  first spar, in the ring, your dojo) explains the system the first time a player opens Sparring or Dojo. It shows
  once per account; Skip or finishing marks it done. Replay it any time from Sparring Home ('How sparring works') or
  Dojo Home ('How sparring and dojos work')."
- `spar-dojo-tutorial-concept.md` (CONCEPT.md): record the shipped copy above (rows trimmed to one line each), the
  page ids `spar_guide`, `spar_guide_first`, `spar_guide_ring`, `dojo_guide`, the action `spar_guide_done`, and the
  record key `lm_sparring_tutorial`.
