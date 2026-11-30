# LM 4.8.4 — parts B, C, G, M (rules)

Branch `lm-484-rules` (off ab750712). Probe set `-Duiprobe.only=v484rules` (also runs under `v484` and in the full
crawl after the 4.8.3 admin checks). Rig output: `C:/Users/antho/DMZRig/results/v484-rules/v484rules/uiprobe-script.txt`.

## What changed

- **New `dojo/DojoRoomEffects.java`** (B + C). It is driven once a second from `DifficultyEvents.onServerTick`
  (`safePulse("dojo-rooms", ...)`), placed after `ProgressionSystem.pulse`, so the bought global boosts refresh
  first and a weaker bought boost never undercuts the room. `AdaptiveDifficultyMod.java` is untouched.
  - B, meditation room: a member (master or disciple, `DojoService.dojoOf`) on their own plot, inside the layout's
    `"meditation"` box (ground floor, y 2-8), with meditation tier 1 or more, gets `MASTERY_GAIN` amplifier 1 (1.5x).
  - C, maxed training hall: training hall tier 3, a member anywhere on their own plot, not in a board bout or war
    (`BoardSpar.inBout` / `DojoWar.fighting`), not under `DeathTpPenalty`, gets `TP_GAIN` amplifier 3 (2x).
  - 4.8.6 (Part C): both scale with the room's tier. Meditation tier 1 / 2 / 3: amplifier 0 / 1 / 3 (1.25x / 1.5x /
    2x). Training hall tier 1 / 2 / 3 (on from tier 1): amplifier 1 / 3 / 7 (1.5x / 2x / 3x). Same areas and rules.
  - Both use the global boosts' shape: remove the old instance, then add `MobEffectInstance(effect, 60, amp, false,
    true, true)`. This happens only when the player has no effect of equal or higher amplifier, so a bought boost is
    never downgraded (a stronger bought boost is left alone, identical instance). The effect lasts 3 s and the pulse
    refreshes it every second. Leaving the room or plot stops the refresh and the effect runs out by itself.
  - It never removes a MASTERY_GAIN effect. For TP_GAIN it remembers the exact instance it added and takes back only
    that one, and only when a fighter enters a bout (`boutStarted`, called from `BoardSpar.accept` for both fighters,
    plus the same check in the pulse for war fighters), so a leftover 2x can't double spar payouts.
- **B and Momentum (owner revision):** `Momentum.scale` (`progression/Momentum.java`), the only Momentum change, now
  gives base x max(MASTERY_GAIN effect multiplier, Momentum multiplier) for a marked hit instead of the product. It
  reads the effect with DMZ's `PotionEffectHelper.getMultiplierFromEffect` and divides it out of the value DMZ already
  computed, so the mutant multiplier stays. The max covers any MASTERY_GAIN source, a bought mastery boost included.
  Banking, cap, duration and which hits count are unchanged, and the mixins are untouched. The room effect is never
  withheld. The first version's step-aside (withhold the room while banked with a difficulty mob on the plot) was
  rejected by the owner and is removed.
- **Upgrade lines** (`DojoCatalog.upgradeWhat`, 57 characters or fewer): meditation "A quiet room. Members in it gain
  up to 2x mastery." (it used to say "(decoration)"); training hall "Drills and dummies. Up to 3x TP in your dojo, not
  spars." 4.8.6 (Part C): the room boosts scale with the tier (meditation 1.25x / 1.5x / 2x, training hall 1.5x / 2x /
  3x from tier 1, no longer only maxed), and a room's upgrade page names the next level's multiplier ("A quiet room.
  Next level: 1.5x mastery while in it.", "Drills. Next level: 2x TP in your dojo, not in spars."). Before 4.8.6 the
  lines were "Members standing in it gain 1.5x mastery." and "Maxed 2x TP".
- **G**: `DojoCatalog.RANKED_GATE = 5`. All the gate copy already read the constant. One grammar fix: the board's
  short status now says "ranked in 1 more spar" (singular). No "30" is left in the gate copy. The old 4.7.68 audit
  check (`RANKED_GATE = 30;`) now checks for 5, and UiProbe's dojoScript gate lines read the constant.
- **M1**: `BoardSpar.Bout.freeHeal` (fighter -> tick used) is the per-bout, per-fighter latch, and a new bout starts
  empty. `BoardSpar.knockdown(victim, guarded)` uses `knockdownRule`, which returns HEAL the first time, KO after
  that, and KO when Friendly Fist doesn't guard the pair (`friendlyFistGuards`). The three KO call sites
  (`capLethalSparDamage`, `catchLethalSparDeath`, `maybeFriendlyFist`) all go through
  `SparringSystem.boardKnockdown`. The heal reuses `friendlyFistHeal` (after the hit for the damage and death
  events) and tells the victim "Friendly Fist saved you once this bout. The next knockdown is a KO." Non-board spars
  are unchanged.
- **M2**: in `BoardSpar.pulse`, going past `RING_OUT_HALF` puts the fighter back at the ring centre
  (`keepIn`, "Stay in the ring: you were put back in the middle.") and the bout goes on. Leaving the dojo world,
  dropping below `FLOOR_Y - 10`, or ending up off the host's plot (a command teleport) still ends the bout as
  RING_OUT. Disconnect, forfeit and the timeout are unchanged, and wars are untouched (`RING_OUT_BLOCKS` 60). The
  accept message now reads "KO or the 5-minute clock decides it. Step out and you go back in the ring."
- Self-tests: `DojoRoomEffects.selfTest` and the knockdown rule run inside `BoardSpar.selfTest`.
- Audit block `--- § lm 4.8.4 B C G M (rules) ---` in `sim/audit_ship_manifest.py`.

## Files

`dojo/DojoRoomEffects.java` (new), `dojo/BoardSpar.java`, `dojo/DojoCatalog.java`, `sparring/SparringSystem.java`,
`event/DifficultyEvents.java` (one pulse line), `gui/ultra/UltraDojoScreens.java` (one line),
`sim/audit_ship_manifest.py`, `tools/lm-ui-probe/src/com/dbzlegacy/uiprobe/V484Rules.java` (new), `UiProbe.java`
(set wiring, crawl call, tick hook, gate lines).

## Findings and deviations

- **How Momentum and MASTERY_GAIN combined before 4.8.4.** DMZ's `applyMasteryGainMultiplier` returns base x
  MASTERY_GAIN x mutant, and LM's hit-mastery mixin then multiplied that by Momentum for a banked hit on a difficulty
  mob. So a bought 1.5x boost with Momentum was 2.25x, and a bought 2x boost with Momentum was 3x. Since 4.8.4 it is
  the higher of the two, which also lowers bought boost + Momentum. That is what the owner's rule says.
- **"Form and skill mastery."** DMZ's form mastery (`StatsEvents.onEntityHit`) and stack-form mastery
  (`TickHandler.regenerateEnergy`) both call `Character.gainMastery` with `applyMasteryGainMultiplier`. The probe
  measures that helper, the one place both read the effect.
- **Which awards double (C).** `TP_GAIN` is read by DMZ's `StatsData.getTpSourceMultiplier`. That covers every TP
  grant through `Resources.addTrainingPoints` that is not pre-boosted, and every LM `DmzRewards.awardTp` call
  qualifies. While the effect is up, all such TP doubles: LM awards and DMZ's own passive TP (travel, crafting,
  block breaks). In practice, on a member's own plot outside a fight, the awards that exist are:
  - the **mentor share** (`SparringSystem.shareTpWithMentor`). It fires outside a bout when the apprentice spars,
    and doubles if the mentor stands on their own plot and isn't fighting. This is the only training-side LM award.
  - DMZ passive TP on the plot.

  Not doubled:
  - **Ranked board-spar payouts.** These are per-hit `awardCombatTp` calls during the bout. No effect is up then:
    it is taken back at accept and skipped while in a bout.
  - **War rewards.** These are Dojo Points and clout, not TP, and war fighters carry no effect.

  No dummy payout was added.
- One TP removal was added beyond "never remove": the identity take-back of the hall's own TP_GAIN at bout start. It
  is allowed by the brief's DO NOT ("do not remove an effect the dojo pulse did not apply"). Without it, a fighter
  who accepts a bout from their own plot would carry 2x into the first few seconds of a ranked bout.

## Probe results

Rig run (`-Duiprobe.only=v484rules -Duiprobe.norender=1`, no screenshots: no menu layout changed in this part):
**36 PASS / 0 FAIL** (re-run after the owner's Part B revision), `C:/Users/antho/DMZRig/results/v484-rules/v484rules/uiprobe-script.txt`. Highlights:
- Meditation (the owner's five cases):
  - in the room, difficulty-mob hit with banked Momentum: x1.5, never x2.25;
  - in the room, non-mob mastery with banked Momentum: x1.5;
  - in the room, no Momentum: x1.5;
  - out of the room, difficulty-mob hit with banked Momentum: x1.5, as before;
  - out of the room, no Momentum: x1.0.

  The room effect stays up while Momentum is banked. A bought 2x boost with Momentum is x2, not x3. One step outside
  the box, the effect ran out by itself. A visitor in another dojo's room got x1.0. Stronger bought boosts were kept
  untouched.
- Training hall: amp 3 on the own plot. An LM award gave x1.99 (DMZ rounding). The mentor share went from 758 to
  1508 (x1.99). A weaker bought TP boost: the hall's 2x wins. A bout start keeps a bought boost. Off the own plot,
  or after the effect ran out, x1.0.
- Ranked board-spar payout in the own plot: `awardCombatTp` = 12, ratio x0.99 of the base (not doubled; the hall's
  effect was up just before accept). War: Dojo Points +25 only, and a war fighter carries no 2x.
- Ranked gate: 4 friendly spars, ranked stays locked, can't accept, and the copy says "after 5 ... 1 to go". 5 can
  post and accept ranked.
- Free heal: with FF on, the first knockdown healed to 20/20 and the bout went on; the second was the KO. A new bout
  starts with an empty latch. With FF off for both, the first knockdown is the KO.
- Keep-in: walking or flying past the edge pulled the fighter back to the centre and the bout went on. Teleporting
  out of the dojo world ended the bout as a ring-out.

Not verified: the full crawl with `-Duiprobe.only` unset, i.e. this set run alongside the other parts' probes and
UiProbe's dojoScript gate lines (those now read the constant). The rig ran this set only (owner rule).
