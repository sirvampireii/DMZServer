# LM 4.8.13 build notes: a bought saga survives DMZ's resetSaga

Branch `lm-4813` off `main` at `a4ed7752` (LM 4.8.12 merged). Manifest row: `lm-4813-reset-saga-guard`.
Changelog entry: `4813-bought-saga-stays-done`.

## Why

Audit finding C-5 on the 4.8.12 branch. DMZ's own `/dmzquest resetSaga` calls `PlayerQuestData.resetSaga` and never
passes LM's refuse, so a saga bought with favor went back to 0. The purchase flag survived, and the login re-apply
brought the completion back, but only after a relog. 4.8.12 promises a bought saga stays completed for good.

DMZ 2.2.1.2 `resetSaga(String sagaId)` (not final) removes every `sagaId:` quest key, the saga's start-requirement
timings and a tracked quest in it. It does not touch saga-unlock flags.

## The fix

- New LM mixin `mixin/SagaSkipResetSagaGuardMixin` on `PlayerQuestData`, `@Inject resetSaga RETURN`.
- It finds the owner with the melee fix's `PersonalSagaGuard.findOwner` and runs `SagaSkipService.reapply`, the same
  primitive login and the prestige wipe use. A player with no purchases is a no-op; a bought saga is completed again in
  the same tick.
- **Re-apply, not refuse.** `resetSaga` is void and has no way to tell the command sender, so a HEAD cancel would make
  the command silently do nothing.
- **Order.** The melee fix's `PlayerQuestDataResetMixin` (default priority 1000) also hooks `resetSaga` RETURN and clears
  the saga's personal earn marks. The LM mixin has priority 1100, so it applies later and its callback runs after that
  clear; the marks `completeQuest` seeds during the re-apply are kept. The probe proves this on the rig.
- `LegacyMechanicsMixinPlugin` applies it only when `PersonalSagaGuard` is present.
- Not changed: the melee fix module (no LM references), the DMZ command, `SagaResetService.reset`/`adminReset`, the menu,
  the purchase flow and the flag. Prestige, `/dmzstats reset`, Dende, race change and login already re-apply.

## Tests

Probe `V4813ResetSaga` (set `v4813`, and the full run). It needs the melee fix on the rig server:
`EXTRA_SONLY=<melee jar>`. The rig is plain Forge, and the shipped 3.0.3 jar fails to start there: its
`ServerPlayerChangeDimensionMixin` targets Mohist's `changeDimension`. Use a rig-only copy with that one entry removed
from `dmz_mohist_melee_fix.mixins.json`; `PlayerQuestDataResetMixin` stays. Never ship that copy.

- Buy the Classic skip, run `resetSaga("classic_saga")`: still completed in the same tick, flag kept.
- Every quest of that saga still has its personal earn mark (fails if the earn clear ran after the re-apply). The
  player first gets one earn mark from another saga: the melee fix refills an empty earn set from live completions on
  the next read (`repairEmptyEarnFromCompletions`), which hid a wrong order in the probe's first version.

### Order proof

- Mixin class export (`-Dmixin.debug.export=true`) of `PlayerQuestData.resetSaga` on the rig: at priority 1100 the
  melee `clearSagaPersonalEarns` handler is called first and `lm$reapplyPurchasedSagas` second; a control jar at
  priority 900 calls them the other way round.
- The probe's ORDER line passes on the 1100 jar and fails on the 900 control jar. The build audit (E1) also refuses
  anything but priority 1100.
- `resetSaga` on a saga not bought: back to 0, its earn marks cleared (proves the clear hook is active).
- LM menu `reset()` on the bought saga still refuses.

## In-game check

Buy the Classic skip with favor, run `/dmzquest resetSaga classic_saga`, and check the saga still shows completed
without relogging. Reset a saga you did not buy with the same command and check it goes to 0.

# Part B (2026-12-12): chamber kill TP and Mr. Popo's 200% limit

Manifest row: `lm-4813-chamber-kill-tp`. Changelog entries: `4813-chamber-kill-tp`, `4813-popo-waves-200`.

## Kill TP

- Ultra sizes a wave foe's max HP to the player's blow, and DMZ pays kill TP on max HP. `chamberWaveTpMultiplier` only
  scales Ultra's own per-foe lump, so DMZ's kill TP was never reduced.
- The deposit is one `addBoostedTrainingPoints(D)V` call in `TPGainEvents.lambda$onEntityDeath$5`, not in
  `onEntityDeath` itself. `mixin/ChamberKillTpMixin` redirects that one call through `progression/ChamberKillTp.deposit`.
- A victim tagged `dmzultra_chamber_enemy` or `dmzultra_audience_foe` deposits `floor(final TP x chamberKillTpMultiplier)`.
  0 skips the deposit. 1 is vanilla. Untagged victims and per-hit TP are untouched.
- `onTPGain` computes the party (200%) and fusion (50%) shares from that deposit, so they scale with it.
- Config `chamberKillTpMultiplier`: default 0.005, clamp 0 to 1, applies on `/lm admin reload`.

## Popo power limit

- Config `popoWaveMaxPowerPct`: default 200, clamp 25 to 400, applies on `/lm admin reload`.
- `ChamberWaveCap.onStart` applies it only to a start inside the Time Chamber. Ultra rounds power to the nearest step of
  25/50/75/100/150/200/300/400, so the limit is taken down to a real step first (a raw 260 would run at 300).
- Whis, the God Trial, demands, drills and lessons keep the full range.

## Popo menu

- The choices are constants inside Ultra's client screen `GodChamberScreen`, and the state packet has no option list, so
  **the server cannot remove options by itself**. The server trims the packet's `tpPerFoe` (one entry per power step) to
  the allowed steps, and the LM client mixin `client/mixin/GodChamberScreenPopoCapMixin` keeps the picks within that
  count, 10 waves and 5 foes each time the screen is built. It also drops Ultra's "0 waves means endless" hint, which is
  false at Popo.
- Without the 4.8.13 client the menu would still draw the old options. Login already requires the matching client, and
  the server limit holds either way.
- Ultra keeps the picks in static fields that both hosts share, so opening Popo's menu lowers a higher pick remembered
  from Whis's. It can be raised again at Whis.
- The mixin gate looks up `com/dmzultra/net/GodChamberStateS2CPacket.class`: the jar packaging check refuses the name of
  an Ultra client class outside LM's client package.

## Tests (jar sha256 `1e54147a…`)

Probe `V4813Chamber` (set `v4813chamber`, and the full run): 18/0. Regressions on the same jar: v4813 8/0, v4812 47/0,
v487 53/0.

- A 1,000,000 HP mob, untagged: earner 505,993, party 1,011,986, fusion 252,996. Tagged as a wave foe or an audience
  echo: 2,529 / 5,058 / 1,264. Multiplier 1 equals untagged; 0 posts nothing for anyone.
- Both config keys changed in the file apply after `lm admin reload`.
- Popo asked for 400% runs at 200% with the 200% foe HP; a limit of 260 runs at 200; Whis still runs at 400%.
- The real client menu: Popo stops at 10 waves, 5 foes and 200%; Whis still goes to 30, 8 and 400%.
- Not covered on the rig: two real players in a party or fusion (fake players stand in), and the live Mohist server.

## In-game check

1. Note your TP, clear a Popo wave and check each kill pays a small amount instead of millions.
2. Do the same with a party member beside you, then fused; their share should be small too.
3. Kill a normal strong mob outside and check its TP is unchanged.
4. Open Popo's menu: power stops at 200%, waves at 10, enemies at 5. Start it at 200%.
5. Open Whis's menu: power still goes to 400%.
