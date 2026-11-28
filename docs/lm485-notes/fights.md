# LM 4.8.5 — parts A3, A4, B, C, E1, E4 (fights)

Branch `lm-485-fights` (off 4fb0b092). Probe set `-Duiprobe.only=v485fights` (also runs under `v485` and in the full
crawl after V484Menus). Rig output: `C:/Users/antho/DMZRig/results/v485-fights/v485fights/uiprobe-script.txt`, copied
to `docs/lm485-rig/fights/`.

## What changed

- **A3, bounded ring wait** (`dojo/DojoWar.java`). In `step()` SIGNUP, while `DojoBuilder.ringReady` is false the war
  still waits, but once `RING_WAIT_MS` (30 s) has passed since sign-up closed, `ringStalled` calls the war off. It
  sets the record to CANCELLED with `endedAt`, removes the run, hides the sign-up pill, and tells both masters in game
  (war toast or chat). The signed-up fighters are told too, once each. The message reads: "The war with <dojo> was
  called off: its fight ring was not ready 30 seconds after sign-up closed. Nothing was lost, and you can declare the
  war again on Dojo > Wars." Staff get a WARN line:
  `dojo war <id> cancelled: ring <n> not ready 30 s after sign-up closed (from dojo <uuid>, to dojo <uuid>); ring job:
  war-ring:x,z running '<label>' (chunks held, N blocks placed, S s since start, ...)` or `queued i of n behind ...`.
  The state comes from the new `DojoPlacer.describe(job)` and `DojoBuilder.ringState(origin)`. Wars hold no stakes
  at sign-up, so nothing has to be refunded. `DojoWar.selfTest` pins the 30 s rule.
- **A4, room boosts by plot** (`dojo/DojoRoomEffects.java`). `ownPlotDojo` now finds the dojo from the plot the player
  stands on (`DojoWorld.dojoOnPlot(plotIndexAt(pos))`, open dojos only) and checks that the player belongs to it,
  as master or disciple (`DojoService.affiliation`). Before, it used `DojoService.dojoOf(p)`, which returns the
  player's own dojo first. So a disciple who also runs a dojo got nothing on their master's plot. Meditation x1.5
  (MASTERY_GAIN amp 1) and maxed training hall 2x (TP_GAIN amp 3, never in a bout or war, never under the death TP
  penalty) are unchanged otherwise. A visitor gets nothing. Every other 4.8.4 rule stays (apply only over a weaker
  effect, identity take-back at bout start, the Momentum max rule in `Momentum.scale`).
- **B1/B2, ten saves** (`dojo/BoardSpar.java`).
  - `Bout.freeHeal` now counts the heals each fighter has used this bout (0-10). A new `Bout.healTick` keeps the tick
    of the latest heal, for the same-tick ABSORB.
  - `knockdownRule(guarded, used, lastTick, now)`:
    - FF off for both: KO (the first knockdown).
    - A lethal hit in the same tick as a heal: ABSORB.
    - Fewer than `FF_SAVES` (10) heals used: HEAL.
    - Otherwise: KO. The 11th knockdown is the KO.
  - The heal message is now "Friendly Fist saved you — N saves left this bout." ("1 save", or "no saves left this
    bout. The next knockdown is a KO.").
  - The self-test is re-pinned for the count, including a ten-heals-then-KO loop. The 5-minute bout timeout is
    unchanged.
- **C1-C3, informal fights** (`sparring/SparringSystem.java`).
  - `friendlyFistGuards` no longer requires an active spar session between the two. It is true unless either player
    is in a rival challenge, and only when either fighter has Friendly Fist on (`guardRule`, either fighter as
    picked).
  - In `capLethalSparDamage` and `catchLethalSparDeath`, a guarded hit between two players with no spar session
    (`sparPair` false) gets the 1-HP cut only, with no heal (the 4.7.65 cut). Then `informalHeld` tells both:
    "Friendly Fist held the blow: <name>'s hit left you at 1 HP." / "Friendly Fist held the blow: <name> was left at
    1 HP." The notice is throttled per pair (order-free key) to once per `HELD_NOTICE_MS` (30 s).
  - Spar sessions and board bouts keep their own paths (heal, or the board count). War bouts are handled before the
    cap, as before.
  - Mobs are unchanged: the damage and death handlers only call in for a `ServerPlayer` attacker.
  - The guard has no dimension test, so it applies in the overworld, the Time Chamber, the dojo world and every
    other dimension.
  - `SparringSystem.friendlyFistSelfTest()` (run from `BoardSpar.selfTest`) pins the rule and the throttle.
- **E1, BOOST pill room lines** (`progression/Momentum.java`, `DojoRoomEffects`).
  - `boostHudPulse` adds `DojoRoomEffects.hudLines(player)` under the global boost lines for each HUD player:
    "Meditation ×1.5 mastery" and "Training hall 2x TP".
  - The new public query `DojoRoomEffects.active(p)` returns an `Active(meditation, training)` record. It is worked
    out with the exact rules `apply()` uses, which now reads it too, so the pill and the effect cannot disagree.
  - When a player leaves the room or plot, the line drops on the next pulse. With nothing else boosted, the pill
    hides through the same `LmHud.hide` path.
  - If only room lines show, the pill uses the dojo accent and opens Dojo Home (`go:dojo|home`). With a global
    boost it keeps the prestige accent and action.
- **E4, FIGHT pill saves line** (`SparringSystem.sparHud`, `BoardSpar.savesLine`).
  - In a board bout that Friendly Fist guards, each fighter's FIGHT pill gets a third line with their own count:
    "Friendly Fist saves left: N".
  - After the 10th save it becomes one line, "No Friendly Fist saves left", for the rest of the bout (the
    presentation choice).
  - Nothing is added when Friendly Fist is off for both.
- No new HUD element id and no client change. `AdaptiveDifficultyMod.java` is untouched and no commands were added.

## Files

`dojo/DojoWar.java`, `dojo/DojoBuilder.java` (ringState), `dojo/DojoPlacer.java` (describe), `dojo/DojoRoomEffects.java`,
`dojo/BoardSpar.java`, `sparring/SparringSystem.java`, `progression/Momentum.java`, `sim/audit_ship_manifest.py`
(the `--- § lm 4.8.5 A3 A4 B C E1 E4 (fights) ---` block; four older checks updated, see below),
`tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V485Fights.java` (new), `UiProbe.java` (set wiring, crawl call, tick
hook, final-step dispatch, the v485 HUD report), `V484Rules.java` (one line, see below).

## Findings and deviations

- **Older audit checks updated, not removed.** Their text was pinned to code this part changes:
  - 4.7.65 "Friendly Fist guard: active spar partner only" now reads "spar partner or an informal fight".
  - 4.8.4 B: the plot lookup.
  - 4.8.4 B: "DojoRoomEffects not in Momentum" now allows exactly the one BOOST pulse call. The hit scale still
    never names the room.
  - 4.8.4 M1: the count.
- **V484Rules FREE HEAL.** Its "second knockdown is the KO" step now spends the remaining saves first
  (`bt.freeHeal.put(..., FF_SAVES)`), so the 4.8.4 check stays meaningful and the full crawl stays green. V485Fights
  counts the ten saves one by one.
- **The probe's room and bout checks start on its first tick**, so in the full crawl they run after V484Rules has
  put the player's dojo back. The two never change the same dojo at once.
- **Informal Friendly Fist and open-world rival kills.** `RivalProximity.handleKillNearRivals` counts a player kill
  near rivals. With either fighter's Friendly Fist on, such a kill outside a rival challenge is now held at 1 HP and
  does not happen. That follows the brief (only rival challenges stay lethal). Players who want those kills turn
  Friendly Fist off.
- **The guard follows `enableSparringSystem`** like the 4.7.65 one. With the sparring system switched off in config
  there is no informal guard either.
- **BOOST "applies".** The pill shows a room line whenever the room's rule holds where the player stands. That
  includes a stronger bought boost the room leaves alone. The bought boost's own line shows above it.

## Probe results

Rig run `-Duiprobe.only=v485fights`, with the real client rendering (one run gives the checks and the shots):
**37 PASS / 0 FAIL**. Copy: `docs/lm485-rig/fights/uiprobe-script.txt`.

- **A3.**
  - Self-tests are clean.
  - 10 s after sign-up closed with the ring job still queued, the war waits (RUNNING).
  - At 31 s it is CANCELLED, the run is gone, and `endedAt` is set.
  - The reason text is plain.
  - The masters can declare again.
  - The WARN line from the server log is in `docs/lm485-rig/fights/ring-wait-warn.log`. It names both dojo ids and
    "ring job: war-ring:0,-400000 queued 1 of 1 behind no running job".
- **A4.**
  - A disciple in the master's meditation room gets MASTERY_GAIN amp 1 and TP_GAIN amp 3.
  - A disciple who is also master of another dojo gets both on this master's plot, resolved by plot. Their
    `dojoOf` is their own dojo.
  - A visitor with no dojo gets nothing, and so does a master of another dojo in this room.
  - A fighting disciple keeps meditation and gets no 2x.
- **B.**
  - A fresh guarded bout reads 10 saves for each fighter.
  - Knockdowns 1 to 10 each heal to full and the bout goes on (count 1..10).
  - The 11th is the KO ("knockout" in the result).
  - With Friendly Fist off for both there is no saves line and the first knockdown is the KO.
- **C.**
  - With no spar session between the two:
    - Victim's switch on, dojo world: held at 1 HP and the notice was stamped.
    - Attacker's switch on: held at 1 HP, and the notice was not stamped again within 30 s.
    - Overworld and the Nether: held at 1 HP, both told.
  - Friendly Fist off for both: the cap passes the full lethal amount.
  - A rival challenge with both switches on: the full lethal amount.
- **E1.**
  - The probe player takes the HUD.
  - In the room on a maxed plot the BOOST pill reads "Meditation ×1.5 mastery / Training hall 2x TP".
  - One step out of the room it reads "Training hall 2x TP".
  - Off any dojo plot the pill hides.
  - In an active bout on the own plot there is no hall line.
- **E4.**
  - FIGHT pill: "Friendly Fist saves left: 10", then 9 after one save, and the mate still reads 10.
  - After the 10th save it shows one "No Friendly Fist saves left" line.
  - With Friendly Fist off for both there is no saves line.
- **Real client.**
  - `HUD CLIENT v485-boost-room drew the boost pill with the room lines: PASS`.
  - `HUD CLIENT v485-fight-bout drew the fight pill with the saves line: PASS` ("Friendly Fist saves left: 9").

Not verified in game:
- Mob damage was not re-run here: a zombie's lethal hit would kill the real probe player. It is unchanged by
  construction, because the handler only calls the guard for a `ServerPlayer` attacker (audited). The full crawl's
  4.7.65 final phase still covers it.
- The Time Chamber was not visited. The overworld and the Nether were, and the guard has no dimension test.
- The full crawl and the `v485` set together with the other parts were not run (owner rule: this part's set only).

**Rig notes (probe only, no LM change):**
- The real client desyncs when it is teleported thousands of blocks inside one world (plot to plot) and when
  several teleports land in one tick. The server then keeps putting it back. So the probe moves the player across
  dimensions only and waits between moves, and visitor cases use stand-ins.
- On a fresh rig world, the first in-tick build of the probe player's hall left air under the ring spot. The player
  fell and the bout ended as a ring-out. The probe now rebuilds the hall once the player stands on the plot and logs
  "the ring floor is built under the bout" before each run's bouts. It is worth a look by whoever owns
  `DojoPlacer.finishNow` (test-only path) if it shows up again. It was not seen in live builds, which run over
  ticks.

## Screenshots

- `docs/lm485-rig/fights/ui-rec-hud-v485-boost-room.jpg`: standing in the meditation room. The BOOST pill at the top
  shows "…5 mastery / 2x TP" and chat shows the "Friendly Fist held the blow" lines from the informal checks.
- `docs/lm485-rig/fights/ui-rec-hud-v485-fight-bout.jpg`: in ring 1 of a guarded board bout after one save. The FIGHT
  pill reads "…dly Fist saves left: 9" and chat reads "Friendly Fist saved you — 9 saves left this bout."
- **Look issue for the owner (not in this part's scope; no client change allowed).** At this window size (GUI
  427x240) DMZ's own stat HUD and its round icon cover the left part of LM's top-row pills (BOOST and FIGHT). The
  lines are there (the client reported them drawn, and the text is in the server's last packet), but the left of
  each line is hidden under DMZ's panel. The LM client's HUD placement would need a nudge to clear DMZ's top-left
  block.
