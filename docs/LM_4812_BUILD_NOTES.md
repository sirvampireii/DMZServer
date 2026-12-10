# LM 4.8.12 build notes: duel endermen and skeletons, kit telemetry, saga skip, dropped taps

Branch `lm-4812` off `main` at `bb4e512f` (LM 4.8.11 live). Manifest row: `lm-4812-duel-ender-skeleton-telemetry`.
Changelog entry: `4812-duel-endermen-skeletons`.

## Why

Telemetry from Dec 8 to 10 logged 1,165 difficulty hits from 11 players.
- Endermen were 78% of those hits, and skeletons were the next most-fought vanilla mob.
- `duelKit` ran only from `zombieTick`, so neither mob ever duelled at any tier.

The hit line also had no kit fields. The T5 damage cliff could not be pinned on stat paint, kit band or duel mode:
- The median hit was 38.7% of max HP at T5, against about 3-4% at T1-T4.
- That was n=48 hits, all from endermen, against 2 players.

## Part A: duel kit-fighter for endermen and skeletons

At or above `adaptiveAiKitFighterTier` (default `MYTHIC`; no new config key), `endermanTick` and `skeletonTick` route into the duel kit through `routeDuel`. The rules are the same as zombies:
- **Tier:** `resolveAbilityTier`, capped by the unlock band from `UnlockAbilityCaps`.
- **Beat:** 18 ticks, or 14 from Omega.
- **Actions:** one action per beat, cycled per range band.
- **Cooldowns:** every cooldown goes through `kitCd`.

| Kit | Close | Mid | Far |
|---|---|---|---|
| Zombie and generic melee (unchanged) | combo, slam, dodge, retreat | blast, dash, dodge | laser, wave, leap |
| Enderman (under 3.8 / 10 / 24 blocks) | combo, slam, **blink** | blast, **flare**, blink | laser, wave, flare |
| Ranged (under 6 / 16 / 26 blocks) | **stepblast**, **reposition** | laser, **barrage**, reposition | **charged**, wave, laser |

### Enderman actions

- **blink:** the teleport-combo movement (`teleportNear`, spread 3.5 within 10 blocks, otherwise 2.5), in place of the sidestep.
- **flare:** Solar Flare.
  - It has a 90-tick cooldown and needs the target within 14 blocks.
  - It is a beat, never every beat; at 18+ blocks it is skipped.
- **Unchanged:** gravity pressure, the Master+ chase and the 40% counter-teleport on hurt.

### Ranged actions

These apply to every mob that runs `skeletonTick`:
- skeletons and strays
- witches and pillagers
- the other ranged-style kits

The actions:
- **stepblast:** a ki blast, then a step back.
- **reposition:** a step back plus a sidestep.
- **barrage:** 2-5 shots, the 4.8.11 formula; 140-tick cooldown.
- **charged:** the charged beam finisher; 120-tick cooldown.

How ranged duellists avoid stunlocking the player:
- Ki beats also need the shared skeleton ki-shot gap (32 ticks at Mythic), and they mark it. Between shots, the beat repositions.
- `tryReplaceProjectile` still eats the arrow while the gap runs.
- Once the gap is ready, a duel skeleton's arrow is also eaten, with no extra ki shot, because the beat owns every shot.
  This applies only while its duel kit runs (duel flag set, enemy evolution on). With evolution off, arrows are replaced as in 4.8.11.

### Other rules

**Below the kit-fighter tier:** the enderman and skeleton kits are the 4.8.11 code. The routing check comes first, then the old branches run as before.

**Duel mobs stay solo.** `EnemyEvolution.isDuelMob` is true for a mob with the `dmz_ad_duel` flag, or for a duel-kit mob at the kit-fighter tier. Such a mob:
- never calls a pack (its pack size is 0);
- is never pulled in by another mob's pack call;
- never frenzy-buffs allies, and is never frenzy-buffed by another mob.

Before 4.8.12, a sub-Mythic mob's pack call could still pull in an idle Mythic zombie.

**Cosmetics:** none. Kit nameplates and glow stay stripped, and `stripKitCosmeticIfPresent` is unchanged.

## Part B: kit fields on the telemetry hit line

The duel routing branch sets `dmz_ad_duel`, and clears it below the tier. `BalanceTelemetry.hitLine` builds each line. `logIncomingHit` writes it, and only the `DifficultyEvents` incoming-hit handler calls `logIncomingHit`.

The line gains three fields after `adPainted`:
- `abilityTier`: the DifficultyTier name read from `dmz_ad_ability_tier`, or `NONE` when the mob is unpainted.
- `duel`: the `dmz_ad_duel` flag.
- `evolved`: the `dmz_ad_evolved` flag.

What does not change:
- Existing fields, their order and their types.
- The 8 per second per-player cap.
- `MobScaling` (still no telemetry in it).
- Every scaling constant.

`tools/dmz-adaptive-difficulty/MECHANICS.md` documents the new fields.

## Part C: saga skip purchase, and coin fixes in the saga reset menu

Owner decisions (2026-12-10): the Classic skip costs **2 favor**, and the button is in the **Prestige Shop**.

### Buying a saga

**Where:** Prestige Shop > Sagas (page `sagas`).
- It lists every saga priced in `saga-reset.json` `skipCosts`. The default is `classic_saga: 2`; a saga that isn't listed is not for sale, so selling another saga needs no code.
- `skipEnabled: false` hides the page and refuses buys.
- The flow is the Permanent Ultimate one:
  - `ask:saga_skip:<id>` shows You get / Cost / Favor before -> after, warns there are no rewards and no refund, and has a "Buy for N favor" button.
  - That button runs `do:saga_skip:<id>`, then `ProgressionGuiApi.handlePrestigeDo`, then `SagaSkipService.buy`.

**Gates, checked before anything is charged:**
1. Already bought.
2. Already completed in DMZ (every quest's `sagaQuestKey` is in the completed set).
3. Not for sale.
4. In a quest party, since party sync must not copy the completion to other members.
5. Not enough favor (`notEnoughFavor`, plus "Earn favor: Trade").

**Grant:** for each quest in `Saga.getQuests()` (read from `QuestRegistry`, never a hard-coded list):
1. `PlayerQuestData.completeQuest(key)`. The melee fix's RETURN hook then marks the quest personally earned.
2. `claimAllRewardSlots(key, rewards)`, but only for a quest this grant completes (audit C-4a). A quest the player already finished by hand keeps its unclaimed rewards.

Then `setSagaUnlocked(id, false)` and `QuestService.syncQuestState`.

The flag `pp_saga_<sagaId>` goes in the character's `lm_progression` shop bag. It is per Ultra character, so a new character starts without it.

**Rewards (my call, easy to change):** buying a saga gives its completion, not the skipped quests' rewards. Quests already played by hand keep theirs (C-4a).

The DMZ 2.2.1.2 bytecode shows why this is needed:
- `completeQuest` only sets SUCCESS and records the completion. It grants nothing, but it leaves every reward slot unclaimed, so the player could then collect all of them.
- `completeWithoutRewards` is the same call plus claimed slots.

So the grant claims the slots. That also makes every re-apply after a wipe reward-neutral.

### Protection

**LM's own resets refuse it.** Both refuse before any charge or wipe:
- `SagaResetService.reset`: "You bought this saga's completion, so it stays completed for good and can't be reset."
- `adminReset` (the staff path, which skips the menu, the off switch and the charge).

**DMZ wipes are undone right away.** `StatsDataGuardsMixin`'s `resetPlayerProgress` RETURN hook runs `SagaSkipService.reapply`.
- That covers prestige, `/dmzstats reset`, Dende, race change and melee self-reset. DMZ calls `PlayerQuestData.resetAll` inside that method, before RETURN.
- Login also re-applies, as a safety net.
- The re-apply re-completes any bought saga that is no longer complete, with rewards claimed, the lock cleared, and a client sync.

**Staff command:** `/lm admin prestige saga <player> <saga> give|take`.
- give: no favor is charged, and the saga is completed.
- take: no refund, and the player's progress stays.

### Saga reset menu and coins

- **The list:** only completed sagas without a purchase.
  - Each row reads "Reset <saga> - <price>", from `Offer.rowDetail` (`compactCost`).
  - A dim line says bought sagas aren't listed.
  - `allOffers` still returns every saga, for lookups and staff.
- **The price:** `SagaResetConfig.chargeFor` = `normalizeCost(costFor)`. It is used for both the menu and the charge, so the price shown is exactly what is taken.
- **The text:** `costText` is `formatExactCost` ("16× Netherite Ancient"). Before, it printed raw copper and called it coins.
- **The confirm page:** the race page's `notEnoughCoinsLine` and Get more coins block, and no Confirm button when the player is short. `reset` itself answers a shortfall with `missingText` (cost, balance, gap).
- **`AncientCoinEconomy.format`** never prints a whole amount as raw copper.
  - Copper divides every amount, so the old single-coin path printed "1500500× Copper".
  - Now one coin type is used only for 128 coins or fewer, or for Netherite.
  - Any other amount becomes the exact breakdown, largest coin first ("15× Netherite, 5× Gold").
  - The breakdown is exact, not rounded up, because balances and wagers use `format`.

### Reference classes

Four classes were re-baselined in `reference/prestige-shop-228.1`, matching earlier releases:
- `UltraPrestigeScreens`
- `ProgressionGuiApi`
- `PrestigeAdminCommandTree`
- `ConfigFieldHelp`

`audit_ultra_actions.py` now knows `do:saga_skip`.

### Rig probe

Probe `V4812Saga` (sets `v4812` and `v4812saga`; the full run does it without the stats wipe):

| Area | What it checks |
|---|---|
| GATE | Not enough favor, off sale, already bought, already finished: each is refused with nothing charged. |
| BUY | The shop row and confirm page; buying sets the flag, completes the saga in DMZ and charges once; rewards are already claimed. |
| PROTECT | The menu reset and staff reset both refuse, and the confirm page has no Confirm. A `resetAll` is undone by the re-apply. A real `resetPlayerProgress` keeps the saga completed and the flag kept. |
| MENU | A bought saga isn't listed, and only completed sagas are. After a staff take it is listed with its price. |
| COINS | Can't-afford page (shortfall, earn link, no Confirm); `costText` friendly; the charge equals the displayed price; `format` gives the exact breakdown. |

### In-game check (only the edited menus and behaviour)

1. Buy the Classic Saga in Shop > Sagas for 2 favor. It shows as completed.
2. Prestige, and use `/dmzstats reset`. Classic stays completed.
3. Try the menu reset and `/lm admin saga reset` on it. Both refuse.
4. Reset a saga: the menu lists only finished sagas, with prices like "Reset Saiyan Saga - 3 Gold".
5. Without enough coins, the confirm page shows the shortfall and Get more coins, and has no Confirm.

## Part D: dropped menu taps, and clicks during the page-open slide

**The repro (2026-12-10 14:10):** Character Services > Story > Technique Training Saga > Confirm reset did nothing. There was no message, no charge and no change.

`SagaResetService.reset` answers every path with a message, so the tap died before it ran. Two defects can cause that. This part fixes both, and does not change the reset itself, the confirm page, the routing, the action parsing or the login gate.

### Dropped taps say so

`UltraGuiActions.dispatch` has three guards: null player, blank action id, and `qualify` returning null. All three now go through `dropped()`:
- A warn log with the reason, screenId, rawActionId, args and player.
- `lastDropped`, a record the probe reads.
- The player sees `DROPPED_LINE` in chat, through `UltraGuiFeedback.tapError`. It is the same text the `dispatchOnMain` catch sends ("Something went wrong. Try again, or ask staff if it keeps happening.").
- A null player gets the log only.

Two design notes:
- **Chat, not a GUI stash:** the house audit forbids chat from `UltraGuiActions` itself, and a stash would only show at the next page open, so the error would still look like nothing happened.
- **`qualify()` never actually returns null** (every path returns a `Qualified`), so that guard is defensive. No probe can trigger it; the audit checks it in the source.

### Clicks track the slide

For 160 ms after a page opens, it is drawn up to 6 px low. Hover already allowed for that; clicks didn't, so a quick tap hit up to 6 px above the drawn button.
- `NativeMenuScreen.m_6375_` now subtracts `MenuSlide.offset` from mouseY before `toDesignY`, the same shift drawing and hover use.
- `MenuSlide` holds the existing math unchanged: 6 px × (1 − eased t) over 160 ms, and 0 in Lite. It has no client classes, so the server probe can check it.
- The transition, hover and layouts are unchanged.

### Silent send

`LmNativeNetwork.sendAction` logs an error with the screenId and actionId when the network channel is missing, instead of dropping the tap silently.

### Probe

`V4812Tap` (sets `v4812` and `v4812tap`, also in the full run):

| Area | What it checks |
|---|---|
| DROP | A blank action id is recorded with its reason, screen id and raw action id; the player's line is the standard one; a normal tap still opens its page. |
| SLIDE | The offset is 6, then between 0 and 6, then 0, and always 0 in Lite. Right after opening, a click in the drawn button's bottom 6 px registers (the old rect missed it), and a click just above it doesn't (the old rect took it). Mid-slide and settled, the rect tracks exactly. The shift comes off before scaling. |

### In-game check

1. Open the saga reset confirm page and tap Confirm immediately, and again after it settles. Both register.
2. A saga reset either completes, with its success line and the charge, or shows an error. Never nothing.
3. Prestige turn-in Confirm still works.

### Verification note for the owner

The login gate compares only the version string. A client jar not built from `bb4e512f` would still say 4.8.11, and would not carry this fix either.

## Build

```
PYTHONUTF8=1 \
DMZULTRA_JAR=/c/Users/antho/Documents/DMZServer/mods/dmzultra-0.2.9.jar \
DMZULTRA_SLOTS_JAR=$PWD/mods/dmzultra-0.4.0-noscale.jar \
bash tools/dmz-adaptive-difficulty/build.sh
```

- Every audit passes, including § lm 4.8.12.
- The version is 4.8.12 in `AdaptiveDifficultyMod.VERSION`, `mods.toml`, `MANIFEST.MF` and `plugin.yml`.
- The `ConfigFieldHelp` help line for `adaptiveAiKitFighterTier` now names endermen and skeletons. Its class was re-baselined in `reference/prestige-shop-228.1`, as in 4.8.6 and 4.8.7.

## Rig

Probe `V4812Duel` (set `v4812`, also in the full run).
- It spawns real endermen, skeletons, a blaze and a zombie beside the probe player.
- It ticks them through `EnemyEvolution.tick` synchronously, stepping each mob's age by hand.
- It reads each beat's action back from `dmz_ad_duel_cd_<action>`.

The checks, by area:

| Area | What it checks |
|---|---|
| ROUTE | Mythic enderman and skeleton duel. Eternal ones keep the 4.8.11 kit (no duel flag or keys; the enderman flares at 7 blocks). The flag clears when the tier drops. |
| BEAT | Enderman close band: combo, slam, blink, with nothing 5 ticks into a beat. Mid band: flare is a beat, never twice running. Far band: no flare at 18 blocks. Skeleton close band: stepblast, then reposition, with ki shots at least 32 ticks apart. Mid band: laser or barrage, then reposition. Far band opens with the charged beam. A duel skeleton's arrow is eaten with no extra shot. |
| SOLO | `isDuelMob` is true for Mythic enderman and skeleton, and for an idle Mythic skeleton; false for Eternal mobs, a Mythic blaze and an unpainted zombie. |
| TEL | Hit lines read MYTHIC / true / true, ETERNAL / false / true and NONE / false / false. The line is valid JSON with the 4.8.11 keys in order, then the three new ones. |

Results: see the "Rig results" section below.

## In-game check (the edited behaviour only; no menus touched)

Use a T6 or T7 player against Mythic+ endermen and skeletons, then against sub-Mythic ones.

1. **Enderman:** one action about every second:
   - up close: a strike, a slam, then a blink beside you;
   - at mid range: a ki blast, Solar Flare (blind and nausea), a blink;
   - far away: a ki laser or wave.
2. **Skeleton:**
   - up close: it steps back and blasts, then sidesteps away;
   - at mid range: a ki laser or a barrage, then a reposition;
   - from 16+ blocks: the charged beam first.
   - No arrows land, and you are never pinned.
3. **Solo:** Mythic+ mobs don't pull nearby mobs onto you.
4. **Sub-Mythic** endermen and skeletons fight exactly as on 4.8.11.
5. **Telemetry:** with telemetry on, new `hits-*.jsonl` lines end with `"abilityTier":...,"duel":...,"evolved":...`.

## Rig results (Parts A and B)

The rig ran on jar `079e25ed` (sha256 `079e25ed340bb7f341cf94fa393ae1aeebf98f8336295ca91e6698e25bce8400`). Output is in `docs/lm4812-rig/`.

| Suite | Result |
|---|---|
| v4812 | 19/0 |
| v487 (changelog walk) | 53/0 |
| v4811 | 95/0 |

v4811 ran without the DUK extras on the rig, so it has fewer lines than 4.8.11's 97.

The first rig boot refused the jar: the boot self-test found the changelog entry took 12 lines, and the limit is 10. The entry was shortened to three points before these runs.

## Rig results (final jar, Parts A, B and C)

The rig ran on jar `2fc773c9` (sha256 `2fc773c9e88df8c036535d14a23fa69f743edd068de9add6817b6d51139229fe`).

| Suite | Result |
|---|---|
| v4812 (V4812Duel 19 + V4812Saga 19) | 38/0 |
| v487 | 53/0 |

V4812Saga ran on the rig's real `classic_saga`, which has 52 quests.

An earlier jar failed one check: the shop button cut off its own price ("Buy Classic Saga - 2 fav..."). `sagaBuyCaption` now shortens the label until it fits, so it reads "Buy Classic - 2 favor".

## Rig results (final jar, Parts A to D)

The rig ran on jar `fd658507` (sha256 `fd65850735c80ba81fbfe71062f94a167c689f8ce2552acc97db160d63bf8de6`).

| Suite | Result |
|---|---|
| v4812 (V4812Duel 19 + V4812Saga 19 + V4812Tap 8) | 46/0 |
| v487 | 53/0 |

## Rig results (C-4a amendment)

The rig ran on jar `24145314` (sha256 `24145314d9c40c4c279b499732a207fb1828b06eb7b05e49042ebd842d516a1e`).

| Suite | Result |
|---|---|
| v4812 | 47/0 |
| v487 | 53/0 |

The new probe line: `classic_saga:1`, finished by hand before the purchase, stayed completed with its reward unclaimed. `classic_saga:2`, skipped by the purchase, has its reward claimed.

