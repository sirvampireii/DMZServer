# LM 4.8.12 build notes: duel endermen and skeletons, kit telemetry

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
