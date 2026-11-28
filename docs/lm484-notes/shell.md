## Parts D and L — barrier shell, war colosseum (branch `lm-484-shell`)

### D — barrier shell
- New `dojo/DojoShell.java`. The shell is 3 layers of barrier blocks on the four sides of the plot box, the full
  plot height, plus 3 layers across the top. The bottom stays open, so the existing fall catch
  (`DojoWorld.pulse`, below `CATCH_Y`) still works. The size comes from `DojoLayout` sx/sy/sz, so a taller
  hall/plot from the `hall` part is picked up with no code change. The shell sits inside the box that
  `clearPlot` clears, so a disband removes it with the plot.
- Barriers only go into air. They never cover a hall or garden block at the plot edge. A 3x3 column round each
  landing point (layout `spawn` and `spectate`, from one block below the feet to two above) is left free.
  Teleports (Visit, return, balcony, commands) are unaffected.
- The shell is placed by code after every build and rebuild. It runs under the 6 ms/tick builder budget,
  through a new small hook in `DojoPlacer`: `CodeWork` plus `Job.code`, which runs after the structure steps and
  before `finish`. `DojoWorld.ensureBuilt` adds `DojoShell.work()` to every build job. The trophies part can
  use the same hook.
- Heal: a hall that is already up to date (built before 4.8.4) gets a one-time, shell-only job per server run
  from `ensureBuilt`. The job runs under the name `shell:<master>`, so a Visit or a spar never waits on it.
  This matters for halls whose tier does not change under Part F, since those never rebuild.
- `DojoShell.selfTest()` runs at boot inside `UltraScreenSelfTest.verifyDojoPlacement`. On the current layout
  the shell is 104,073 cells.

### L — war colosseum
- `DojoBuilder.warRing(level, o, from, to)`: `DojoWar.accept` now passes both dojos. The ring is built as a
  budgeted `DojoPlacer` job queued ahead of any waiting hall build (`submitNext`). It holds tickets on its own
  chunk area (`Job.area`). As a guard, sign-up does not close until the ring is ready (`DojoBuilder.ringReady`).
  In practice the build takes seconds and the sign-up lasts 60 s.
- Geometry (from the ring centre; dy 0 = `FLOOR_Y`):
  - Fighting floor: exactly the pre-4.8.4 one. 81 x 81 (now sandstone instead of grass), the same 31 x 31
    smooth-stone ring with a red border. The corner quartz posts are gone (they were columns inside the fight
    area) and are replaced by flush sea lanterns.
  - Pit: the gap between the floor and the podium is a pit. Its floor is at dy -12, so a fighter on it stands
    below `FLOOR_Y - 10`, which is a ring-out. Falling off the floor ends a bout exactly as falling into the void
    did before.
  - Ring-out: unchanged, `hypot > RING_OUT_BLOCKS` (60). The fighter teleport-in points (cx -8 / +8), the bout
    timeout and the bracket flow are untouched.
  - Everything else starts past the ring-out: the podium wall at r >= 62.5, the gate columns at r >= 61.5, the
    banners at r >= 61.8 and the seats at r >= 64.5. A fighter who can reach any of it is already out.
    Nothing stands above the floor within r <= 60 (the probe checks this).
  - Podium wall, 16 blocks high from the pit floor, with a 3-high glass front. This is the old stands' pattern,
    so waiting fighters can't step down.
  - 8 seating tiers, 2 deep and 1 high each, on all four sides (r 64.5 to 80.5).
  - 4 arched gates N/S/E/W: tunnels through the seats, iron-bar gates on the podium face, and lit quartz
    columns on both sides, in the pit and outside.
  - Outer wall with a 36-column quartz colonnade, a cornice, arched windows and crenels.
  - Terrace out to r 88.5.
  - 24 war banners: 16 on the podium face and 8 standing on the cornice, alternating the two dojos. Each dojo
    flies its picked banner (`DojoPlacer.design` / `putBanner`, the hall's banner logic) or, with no pick, its
    style colour (red / blue when it has no style).
- Deviation: waiting fighters (`DojoWar.toStands`) now sit on the south seats, tier 2 (y = `FLOOR_Y` + 8,
  r ~69.5, |dx| 4..15). The old stands at z +22..30 are gone. They were inside the 60-block ring-out area, which
  the brief rules out.
- Build cost: about 120k blocks over about 24k columns, budgeted. The old ring was about 13k blocks placed
  synchronously.

### Files
- `tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/dojo/DojoShell.java` (new)
- `DojoBuilder.java`, `DojoPlacer.java` (CodeWork, Job.code, Job.area, submitNext), `DojoWorld.java` (two lines),
  `DojoWar.java` (accept passes the dojos, sign-up ready guard, toStands), `gui/ultra/UltraScreenSelfTest.java` (shell self-test)
- `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V484Shell.java` (new), `UiProbe.java`: sets `v484` / `v484shell`,
  the full crawl next to `v483Admin()`, `finalSteps` and the `shell` final step.
- `sim/audit_ship_manifest.py`: block `§ lm 4.8.4 D L`, 11 checks.

### Probe results
Run: `-Duiprobe.only=v484shell` with the real client.
Results: `C:/Users/antho/DMZRig/results/v484-shell/v484shell/uiprobe-script.txt`, **23 PASS / 0 FAIL**.
- Shell:
  - self-test passes.
  - No gaps after the first build, after a tier-change rebuild (tier 1 -> 3) and after a garden-only rebuild.
  - 3 layers on every side at every height, and on the top.
  - Landing points are clear and the build check is OK.
  - Visit lands inside the shell and Leave goes back.
  - Balcony spectating lands inside and Leave goes back.
  - The fall catch still works.
  - A hall missing its shell is healed once.
  - A disband leaves 0 barriers.
- Colosseum:
  - A fresh war builds it: stone ring floor, pit, seats on 4 sides x 8 tiers, 4 gates, 36 columns, 24 banners,
    nothing above the floor inside the ring-out.
  - The banners match each dojo (one picked banner, one style colour).
  - The waiting seats are past the ring-out.
  - A real war in it ends by KO (0-1 KO) and a second one by ring-out (1-0 RING_OUT); both are recorded and
    everyone ends up home.

### Screenshots (real client)
`C:/Users/antho/DMZRig/results/v484-shell/v484shell/`:
- `ui-rec-colo1-from-the-top-seats.png`
- `ui-rec-colo2-aerial.png`
- `ui-rec-colo3-gate-and-pit.png`
- `ui-rec-colo4-banners-podium.png`
- `ui-rec-colo5-waiting-seats.png`
- `ui-rec-colo6-bout.png`

The final phase raises the server view distance to 12 for the shots and sets it back to 4 afterwards.
