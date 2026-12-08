# LM 4.8.10 build notes

Mastery boosts apply to Living World `/meditate` form mastery. Branch `lm-4810`, off main 8988d3bc (4.8.9).

## Where meditation mastery is granted

Decompiled from the live `dmzlivingworldrenewed-2.5.1-HOTFIX.jar`
(sha256 `07ef509dd035a13bae46a0ff37358a4da3c151c88e1b4f484961327791110d9a`).

- `com.kunyo.dbzmeditation.DMZTrainingBridge.gainActiveFormMastery(ServerPlayer, double)` is the only grant method. It
  has two callers, both in `DBZMeditation`:
  - the once-a-second gain in Deep and Transcendent (live: 0.05 and 0.10 per minute);
  - the bonus that comes with a Meditative Breakthrough: 0.75 + 0.01 per stat point, at most 1.5.
- It calls DMZ's `Character.gainMastery` by reflection. The racial multiplier is inside that method, and dmzrevamp's
  `CharacterPrestigeMasteryMixin` multiplies its amount by the prestige bonus. Nothing read `MASTERY_GAIN`.

## The change

`LivingWorldMeditationMasteryMixin` multiplies the amount once, at the head of `gainActiveFormMastery`, by
`Momentum.effectMultiplier(player)` (`PotionEffectHelper.getMultiplierFromEffect` on `MASTERY_GAIN`, the value hit mastery
uses). Prestige and racial still multiply inside `gainMastery`.

- There is one active `MASTERY_GAIN` instance, so a bought 2x in the meditation room is 2x.
- Room values by tier are unchanged: 1.25x, 1.5x, 2x.
- TP, breakthrough rolls and stat points never pass through the method.
- Banked Momentum and the mutant mastery bonus do not apply to meditation.
- The mixin loads only when Living World is installed. It is `require = 0`: if a Living World update renames the method,
  meditation goes back to unboosted with no error, so rerun the `v4810` rig set after any Living World update.

## Breakthrough mastery is boosted too

Live rolls a breakthrough every 60 s at 100% (`chancePercent = 100.0`, `rollSeconds = 60`), so most meditation mastery
comes from the breakthrough bonus. A 2x boost takes that bonus from about 0.76-1.5 a minute to about 1.5-3 a minute,
before prestige. The roll and the stat points are the same as before.

## Rig

`V4810Meditation` (set `v4810`) needs the Living World jar in `RIG_EXTRA_MODS`. Output: `docs/lm4810-rig/`.

Jar sha256 `d0cc7d7878e009a86b9624f0b4fbfa9ab90d110f11c90e1af0d52c3e2337e728`.

| Set | Living World on the rig | Pass / fail |
|---|---|---|
| v4810 | yes | 18/0 |
| v484 | no | 151/0 |
| v487 | no | 53/0 |

The v487 changelog search check now accepts any Dojo row on page 1: the 4.8.10 entry also matches "dojo".
