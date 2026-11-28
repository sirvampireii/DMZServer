## Parts A and F: dojo trophies, hall tier by upgrade share (branch `lm-484-trophies`)

### A: physical trophies (display only)
- `dojo/DojoTrophies.java` (new): the six trophies in plinth order: First Blood, War Champion, Flawless War,
  Spar Host (100 hosted board spars), Ranked Force (members win 100 ranked spars) and Season Champion. A trophy
  changes no stat, TP, points, clout or prestige. Each is awarded once, the first time its condition is met.
- Record: `DojoStore.Dojo.trophies` (list of `DojoStore.Trophy {id, at, dojo, dojoName}`) and the new dojo-level
  counter `Dojo.memberRankedWins`. A closed and reopened dojo keeps them because the record stays. A disband
  deletes the record, and `clearPlot` removes the display entities with the plot.
- Hooks, each a one-line call on the real path:
  - First Blood: `DojoWar` bout recording, after `earn(WAR_BOUT)`.
  - War Champion, and Flawless War when the loser's score is 0: `DojoWar.endWar`.
  - Spar Host: `BoardSpar.settle`, after `host.hostedSpars++`.
  - Ranked Force: `BoardSpar.settle`, beside `w.rankedWins++`. It increments the winner dojo's own counter; it
    never sums the members' records.
  - Season Champion: `DojoService.onSeasonAdvanced`, for the #1 dojo by clout (clout > 0), before the
    archive-and-zero.
- In the world, after every build (`DojoWorld.ensureBuilt` done callback, right after `afterBuild`), each earned
  trophy gets:
  - a chiseled quartz plinth;
  - an `item_display` with the trophy item on top. Its UUID is fixed per dojo and trophy, and the code discards
    old displays by UUID and by tag `lm_trophy` before placing, so a rebuild never doubles them;
  - a waxed birch wall sign on the plinth face toward the room centre: name, date, and the dojo name over
    2 lines.

  Nothing comes from the structure files. Trophies show only when the trophy hall is built (tier >= 1). Without
  it, Dojo Home says "Build the trophy hall (Upgrades) to show them in your dojo." (my decision: the brief places
  them "in the trophy hall").
- New trophies go up at the next build check: the build signature now carries `|tr=<bitmask>` before `|b=`, only
  when the mask is not 0. `award` calls `ensureBuilt`. The plan has no part changes, so the job has no steps and
  only re-places the trophies under the build's chunk tickets. Signatures without trophies are unchanged from
  4.8.3. `DojoState.parse` now reads the optional parts (`tr=`, `b=`) by name.
- Plinth spots: `DojoLayout.trophyPlinths` comes from the index.json key `trophyPlinths` (6 x [x, y, z] plinth
  blocks, written by the hall agent's DojoKit export). If that key is missing, `fallbackPlinths` uses the
  trophy_hall box: x0+2 / x1-2 at z 71, 76 and 81 on floorY, off the room's pedestal rows and away from the
  north door. `DojoLayout.selfTest` checks 6 spots inside the trophy hall box, and `DojoTrophies.selfTest` runs in
  `verifyDojoPlacement`.
- Dojo Home (`openDojo`) shows `Trophies - N of 6 earned (display only)`, then one line per trophy: `X - earned
  28 Nov 2026`, or a dim `X - locked: <condition>`, with progress for Spar Host and Ranked Force ("(37 so far)").
  The lines sit under the stats and plan, so the page scrolls a little.

### F: hall tier by upgrade share
- `DojoCatalog`: `totalTiers()` is the sum of `maxTier` over `UPGRADES` (29 today, computed, not hardcoded).
  `hallPercent(owned)` rounds down. `hallTier(pct)`: < 34 basic, 34-66 refined, > 66 masterwork
  (`HALL_REFINED_PCT = 34`, `HALL_MASTERWORK_ABOVE_PCT = 66`). `nextHallPercent`. `lookTier(ARENA, n)` is now 0,
  because rings have no look of their own. The self-test checks the denominator and 33/34/66/67.
- `DojoState`: new `capacity` field (counts toward the share; not drawn, not in the signature),
  `ownedTiers()`, `percent()` and `hallTier()`. `of(d)` and `next(up)` set `s.tier = s.hallTier()`, and
  `next(CAPACITY)` exists now. The tier is always recomputed from the stored upgrades, so buy, reopen downgrade
  and first load all recompute before `ensureBuilt` compares signatures. A dojo built under the ring rule
  rebuilds once to its share tier.
- Dojo Home: the Members line now reads `Members x of y - Rings n of 6`, and a new line reads
  `Hall <look>, <pct>% of upgrades - <next look> at <threshold>%` (or `- the top look`). `hallLine` uses the share
  tier.
- `openUpgrade` (shared with the menus agent; a small hunk above their `pics` change): the arena Now/After hall
  look and the refit line now use the share. Any upgrade that crosses a threshold says "This upgrade refits the
  whole hall in the X look."

### Audit
- New block `§ lm 4.8.4 A F` (11 checks).
- Updated two older checks for the new derivation, without retiring them:
  - 4.7.68 "the hall's look follows the rings" now checks `s.tier = s.hallTier();`.
  - 4.8.2 B "the build signature has a banner part" now checks the by-name `b=` parse.

### Probe
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V484Trophies.java`. Set `v484trophies` runs alone, and `v484` and
  the full crawl run next to `v483Admin()`.
- With a real client (no `-Duiprobe.norender`), the `v484trophies` set keeps a showcase dojo with all six
  trophies and runs a short final script (`UiProbe.finalScript`): `trophies1-hall`, `trophies2-plaques` and
  `trophies3-dojo-home` screenshots, then cleanup and `uiquit`.

### Results
- Build: `build.sh` passes every audit. The `§ lm 4.8.4 A F` block is 11/11 OK.
- Rig: `-Duiprobe.only=v484trophies` with a real client: **29 PASS / 0 FAIL**. Results are in
  `C:/Users/antho/DMZRig/results/v484-trophies/v484trophies/uiprobe-script.txt`.
- Screenshots, same folder:
  - `ui-rec-trophies1-hall.png`: three plinths with items and plaques, seen from the middle of the room.
  - `ui-rec-trophies2-plaques.png`: the First Blood plaque reads "First Blood / 28 Nov 2026 / Probe Trophy Hall".
  - `ui-rec-trophies3-dojo-home.png`: Dojo Home with the Hall % line and 6 of 6 trophies.
- The hall structures from the hall agent are NOT merged in this branch. The probe used the fallback plinth spots
  (`[66,3,71] [66,3,76] [66,3,81] [78,3,71] [78,3,76] [78,3,81]`) in today's single-height trophy hall, which
  still has its own pedestal grid. Once the `trophyPlinths` key lands, the spots come from index.json; the
  probe's first line says which source it used.
- The first final-phase line reports `plinths ok=false` right after the teleport, while the display entities'
  chunk was still loading on the server. The checks before it and the next step report true.
- Not done: the Ultra GUI kit corpus (`tools/ultra-gui-kit/test/fixtures/lm-specs.jsonl`) is regenerated from a
  full crawl; Dojo Home changed (a Rings/Hall line and the trophy list), so the lead's full release run should
  refresh it.
