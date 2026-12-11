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
