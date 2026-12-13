# Live ki/stamina reference

The **`ki-pool-2.4.115/`** directory is a **reference extract** from `LegacyMechanics-2.4.115.jar` for diffing and audits only. **`build.sh` does not overlay these `.class` files** — doing so caused Java 17 `VerifyError` on `StatsData#load` and **Invalid player data** disconnects. Runtime ki/stamina behavior comes from the matching Java sources in this repo (kept aligned with 2.4.115 semantics).

Ship line bumps `AdaptiveDifficultyMod.VERSION`, `mods.toml`, and `plugin.yml` together.

## Refresh the slice from recycle/live jar

```bash
JAR="${LM_REFERENCE_JAR:-/path/to/recycle/LegacyMechanics-2.4.115.jar}"
REF="tools/dmz-adaptive-difficulty/reference/ki-pool-2.4.115"
# same class list as build.sh overlay — extract with unzip -p "$JAR" <path> > "$REF/<path>"
```

Do not hand-edit `.class` files; re-extract from the reference jar when live ki behavior changes.

---

# Prestige-shop (4.6.228.1) reference set

The **`prestige-shop-228.1/`** directory holds the **25 `.class` files** that make up the complete
class-level delta between this repo's `4.6.228` build and the live-staged `LegacyMechanics-4.6.228.1.jar`
(sha256 `f8063db0…`): the **15 new shop classes** (`PrestigeCustomShop`, `PrestigeShopConfig`, `PrestigeShopHooks`
+ their inners) and the **10 modified classes** (`AdaptiveDifficultyMod`, `PrestigeAdminCommandTree`,
`ConfigRegistry`, `ConfigEditor`, `ConfigFieldHelp`, `ProgressionGuiApi`, `UltraPrestigeScreens`,
`GodKiEnhancementShop`, `PrestigePointsSystem` + `$SkillOffer`). The changed resources `MANIFEST.MF`
and `mods.toml` are **excluded** — they legitimately change per build / version bump.

Unlike the ki-pool slice, this set is a **byte-verify reference** (no overlay). `build.sh` runs
`sim/audit_prestige_shop_classes.py` against every built jar and **fails the build** if any of the 25
classes is missing or not byte-identical to the reference. The guard is **gated**: it only activates
once `PrestigeShopConfig.java` exists in `src/` (i.e. the authored 228.1 source has been integrated).
Until then the marker class is absent and the guard stays dormant so the `4.6.228` build remains green.

## Re-baseline (2026-10-24, integrated 4.6.229 build)

The 25 files were re-extracted from the integrated `LegacyMechanics-4.6.229.jar` (the authored
228.1 source compiled into the repo build). A rebuild of the same source can **never** be
byte-identical to the live 228.1 jar — the ship-version string bump, the CFR-derived codegen
provenance, and javac slot allocation all differ — so the reference pins the **integrated build's**
bytes instead. Semantic parity with live 228.1 was established *before* re-baselining:

- normalized bytecode diff of all 25 classes vs live (offsets/slots normalized) — residuals all classified,
- CFR-decompiled source diff of the six changed shop classes — no logic divergence,
- repo-source ground truth at every divergence point (character-identical to live's render),
- raw `javap -c` traces with real branch targets for ambiguous methods, and
- a JVM-verifier pass over the jar (`java -Xverify:all`, 25/25 reference classes OK, 0 verify failures).

The gate therefore guards the integrated source against drift: a half-integrated edit, a dropped class,
or a toolchain mismatch fails loudly.

## Re-baseline (2026-10-25, hand-written source)

`PrestigePointsSystem`, `GodKiEnhancementShop` and `UltraPrestigeScreens` had been integrated as CFR output,
which dropped the hand-written source the feature audits read. They were restored from the hand-written
4.6.229 source with the shop changes ported in, and these four classes were re-extracted from that build:
`UltraPrestigeScreens`, `GodKiEnhancementShop`, `PrestigePointsSystem`, `PrestigePointsSystem$SkillOffer`.
Parity with the previous reference was checked per method on invoke / field / constant fingerprints
(`javap -c -p`): residuals are codegen only (`List` vs `ArrayList` call sites, a stream lambda vs a loop,
string-concat call-site renumbering, a cached local) plus `pointsForTurnIn` computing the
`exchange` payout inline with the same formula as `PrestigeShopConfig.Exchange.payout`.

## Re-baseline (2026-10-25, 4.6.230 ship-line bump)

The repo at `33c1dc2b` built to a jar whose 562 entries are byte-identical to the audited
`LegacyMechanics-4.6.229-2` jar (sha256 `04594df2…`, 1,632,944 bytes). That jar's
`exchange.payoutOverrides` / `bonusGroupSize` wiring in `pointsForTurnIn` and its loop-based
`shopSkillIds` are part of this reference set. The ship line moved to **4.6.230**, because
two different jars were already labelled 4.6.229. Only `AdaptiveDifficultyMod.class` was
re-extracted. Its sole difference from 229-2 is the `VERSION` constant (`javap -v` diff:
constant pool #163 plus the matching `ConstantValue` / `ldc`). The other 24 reference classes
are unchanged, so they are still the 229-2 bytes.

## Re-baseline (2026-10-25, 4.6.232 config editor + UI consistency)

Three classes were re-extracted from the 4.6.232 build, all deliberate changes:
`AdaptiveDifficultyMod` (version constant only), `ConfigEditor` (per-save backups, reload
report, save refusal reasons, enum options, list-entry removal, live-editor conflict checks), and
`UltraPrestigeScreens` (javap-verified: the disabled-system line gains "Ask staff to turn it on."
and the staff "Edit shop" button is red instead of dim). The other 22 are unchanged.

## Re-baseline (2026-10-25, 4.6.233 audit follow-ups)

Two classes re-extracted from the 4.6.233 build: `AdaptiveDifficultyMod` (version constant only,
javap-verified) and `ConfigEditor` (raw section signs routed through UltraStyle, same-millisecond
backups get a unique name, pending changes carry their tab and setting path for the Review
"Last changed by" line). The other 23 are unchanged.

## Re-baseline (2026-10-25, 4.6.234 no automatic race tail)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
body-part change lives in classes outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.235 UI audit fixes)

Three classes re-extracted, all javap-verified: `AdaptiveDifficultyMod` (version constant only);
`UltraPrestigeScreens` (the empty skill-shop line gains its next step); `ProgressionGuiApi` (`handleDo`
result strings now read UltraStyle fields instead of section-sign literals - same rendered text; the
new field references grew the constant pool, so a few unrelated `ldc` became `ldc_w` with identical
constants). The other 22 are unchanged.

## Re-baseline (2026-10-25, 4.6.236 /lm revive + nemesis toggle removal)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
command and Character Services changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.237 Android tab)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
Android tab changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.238 title descriptions)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
title changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.239 Wither / Warden summons)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry` (the
four new summon field names in the progression field list - javap shows only those strings), and
`ConfigFieldHelp` (four new help lines). The other 22 are unchanged.

## Re-baseline (2026-10-25, 4.6.240 Rival requests)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
Rival changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.241 Rival profile + Nemesis KO count)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
Rival changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.242 cleanup kill credit)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
MobScaling change lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.243 donator node + revive others)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry`
(`skillCheckPermission` replaced by `donatorPermission` and `reviveOthersPermission` in the
progression field list - javap shows only those strings and the switch rebuilt around them), and
`ConfigFieldHelp` (the matching help lines; the text block grew one line). The other 22 are unchanged.

## Re-baseline (2026-10-25, 4.6.244 donator sub-nodes)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry`
(`selfRevivePermission` and `terminalPermission` added to the progression field list - javap
shows only those two new strings), and `ConfigFieldHelp` (their help lines plus the shorter
`donatorPermission` line). The other 22 are unchanged.

## Re-baseline (2026-10-25, 4.6.245 Proving Grounds bar)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
grounds bar lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.246 Proving Grounds bonus parity)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
grounds bonus changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-25, 4.6.247 death penalty bar)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
penalty bar change lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-26, 4.6.248 GUI audit)

Two classes re-extracted: `AdaptiveDifficultyMod` (version constant only) and
`ProgressionGuiApi` (three boost error strings reworded from "Invalid ..." - javap shows only
those string-concat recipes changed, no code). The other 23 are unchanged.

## Re-baseline (2026-10-26, 4.6.249 summon loot bonus)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry`
(`summonLootBonusPerTierPercent` added to the progression field list - javap shows only that new
string), and `ConfigFieldHelp` (its help line in the text block). The other 22 are unchanged.

## Re-baseline (2026-10-26, 4.6.249 GUI follow-ups)

`ProgressionGuiApi` re-extracted: staff progression toggle replies now call
`ProgressionSystem.flagLabel` for the display label and three usage strings were reworded -
javap shows only that call, those strings, and the shifted offsets after them. The other 24
are unchanged.

## Re-baseline (2026-10-26, 4.6.250 kit duels + dodge counter)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry`
(`aiField` now groups every `adaptiveAi*` field plus `enableDodgeCounter` / `dodgeCounterTier` -
javap shows only that method changed), and `ConfigFieldHelp` (five new help lines). The other 22
are unchanged.

## Re-baseline (2026-10-26, 4.6.251 Viper's Call balance)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
Viper's Call changes live outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-28, 4.6.252 summon loot single roll)

Two classes re-extracted: `AdaptiveDifficultyMod` (version constant only) and `ConfigFieldHelp`
(the `summonLootBonusPerTierPercent` help line now says one roll per kill). javap shows only
those constants changed; the other 23 are unchanged.

## Re-baseline (2026-10-28, 4.6.253 LM-owned player data)

Three classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `PrestigePointsSystem`
(the root wallet and breakthrough mirrors now call `LmPlayerStore` instead of `PersistentDataAccess` -
javap shows only those eight call targets changed), and `PrestigePointsSystem$SkillOffer`
(constant-pool renumbering only, no code change). The other 22 are unchanged.

## Re-baseline (2026-10-28, 4.6.254 unlocked tiers load)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The
loader fix lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-28, 4.6.255 global mastery boost)

Four classes re-extracted: `AdaptiveDifficultyMod` (version constant only), `ConfigRegistry`
(one new `enableGlobalMasteryBoost` key in the progression group - the only new string; the rest
is the rebuilt switch table), `ConfigFieldHelp` (one new help line), and `ProgressionGuiApi`
(new `mastery_boost` placeholder and its default lore line - the only new strings and calls;
other changes are bytecode offsets). javap-verified; the other 21 are unchanged.

## Re-baseline (2026-10-28, 4.6.256 boosts selector)

Two classes re-extracted: `AdaptiveDifficultyMod` (version constant only) and `ProgressionGuiApi`
(new `masteryBoost` handler with its prompt, usage, and code-error helpers, and the `masteryboost`
routing in `handleDo` - the only new strings and calls; the existing call set is unchanged, only
offsets moved). javap-verified; the other 23 are unchanged.

## Re-baseline (2026-10-28, 4.6.257 mastery points wallet)

Twelve classes re-extracted. `AdaptiveDifficultyMod`: version constant only. `PrestigeShopConfig`:
one new `masteryWallet` section field (class `MasteryWalletShop`, `enabled`) and its null guard in
sanitize. Its eight existing inner classes (`CustomEntry`, `CustomShop`, `Exchange`, `FormOffer`,
`Forms`, `GodKi`, `SkillShop`, `TierShop`) changed only in line numbers and the nest list.
`PrestigeShopHooks`: `mastery_buy` / `mastery_apply` dispatch to `MasteryWallet` and two help
lines. `UltraPrestigeScreens`: the Mastery wallet pages, routes, and Shop button. javap-verified:
additions only, nothing removed; the other 13 are unchanged.

## Re-baseline (2026-10-28, 4.6.258 mastery wallet paging)

Two classes re-extracted: `AdaptiveDifficultyMod` (version constant only) and
`UltraPrestigeScreens` (the wallet line and form pickers take a page index and page through
`UltraPickHelper`; the form view carries the line page for Back - the only new calls).
javap-verified; the other 23 are unchanged.

## Re-baseline (2026-10-28, 4.6.259 .dat strip)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The strip
pass lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-28, 4.6.260 boost encoded reject)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The boost
reply change lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-28, 4.6.261 boost start dispatch)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified). The command
tree change lives outside this set; the other 24 are unchanged.

## Re-baseline (2026-10-30, 4.7.0 DragonMineZ 2.2 port)

Three classes re-extracted from `mods/LegacyMechanics-4.7.0.jar`, javap-verified:
`AdaptiveDifficultyMod` (version constant and the boot banner now names DragonMineZ 2.2),
`ConfigRegistry` (the general group lists the new `debugLogging` field: one more string-switch
case, hash `0x4a3b998c`, no C2 A7 bytes), and `ConfigFieldHelp` (the `debugLogging` help line).
The other 22 are byte-identical after the 2.2 recompile.

The weapon hot-path baseline (`weapon-hotpath-4.6.229/`) was re-seeded in the same build:
`WeaponRatioConfig.info`/`warn` lost their `System.out` fallback (javap: only the two
try/catch println blocks are gone). `WeaponRatioConfig$Json` and `$Snapshot` differ only in their
line-number tables (the source file is 10 lines shorter). The other 6 weapon classes are unchanged.

## Re-baseline (2026-10-30, renamed 4.7.0)

The 2.2 port ships as 4.7.0 instead of 4.6.262 (that number never shipped). Only
`AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified).

## Re-baseline (2026-10-30, 4.7.1 Hakai mixin unregistered)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified).

## Re-baseline (2026-10-30, 4.7.2 prestige follows Overhaul)

Seven classes re-extracted from `mods/LegacyMechanics-4.7.2.jar`; javap member and string diffs
checked: `AdaptiveDifficultyMod` (version), `PrestigePointsSystem` (breakthrough members, constants,
and their strings removed), `PrestigePointsSystem$SkillOffer` (constant-pool order only),
`ProgressionGuiApi` (breakthrough placeholders, lore and admin paths removed; Need copy states the
cap rule), `PrestigeAdminCommandTree` (`breakthroughs` subcommand removed), `UltraPrestigeScreens`
(cap-rule copy), `ConfigFieldHelp` (one help line no longer mentions breakthroughs). The other 18 are
unchanged.

## Re-baseline (2026-10-30, 4.7.2 native cap ladder)

Only `ProgressionGuiApi` re-extracted: one prestige lore line now says each prestige you hold raises
your cap (javap: that string only). The other 24 are unchanged.

## Re-baseline (2026-10-30, 4.7.3 prestige per character)

Two classes re-extracted from `mods/LegacyMechanics-4.7.3.jar`; javap member and string diffs
checked: `AdaptiveDifficultyMod` (version string, and the boot call to `PrestigeCharacter.register`),
`PrestigePointsSystem` (`getPoints` / `setPoints` read and write another character's favor through
`PrestigeCharacter`; the account path is unchanged). The other 23 are unchanged.

Audit fixes, same day: `PrestigePointsSystem` re-extracted again. javap: the two skill-floor scans
read `ProgressionData.shop` (the active character's purchases) instead of `ProgressionData.stored`;
nothing else changed. `GodKiEnhancementShop` and `PrestigeCustomShop` are unchanged: their `pp_*`
keys reach the character's bag through `ProgressionData`.

## Re-baseline (2026-10-30, 4.7.4 Ultra form scaling off, blank switch-in reset)

Three classes re-extracted from `mods/LegacyMechanics-4.7.4.jar`; javap member and string diffs
checked: `AdaptiveDifficultyMod` (version string only), `ConfigRegistry` (one new string, the
`disableUltraFormScaling` case in the progression field switch; members unchanged),
`ConfigFieldHelp` (one new help line for `disableUltraFormScaling`). The other 22 are unchanged.

## Re-baseline (2026-10-30, 4.7.6 Ultra form-scale workaround removed)

`ConfigRegistry` and `ConfigFieldHelp` restored to their 4.7.3 files: removing
`disableUltraFormScaling` makes the build byte-identical to them again. `AdaptiveDifficultyMod`
re-extracted from `mods/LegacyMechanics-4.7.6.jar` (javap: version string only). The other 22 are
unchanged.

## Re-baseline (2026-10-31, 4.7.7 body-parts catalog from DMZ Ultra 0.4.0)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.7.jar` (javap: version string
only). The other 24 are unchanged. (The catalog was first built as 4.7.5 and never shipped; 4.7.6
went out first, so it ships as 4.7.7.)

## Re-baseline (2026-10-31, 4.7.8 GUI bridge login check)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.8.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-10-31, 4.7.9 Saiyan tail restore)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.9.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-10-31, 4.7.10 model sync hardening)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.10.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-10-31, 4.7.11 Character Home index)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.11.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-10-31, 4.7.12 prestige cap 20)

Four classes re-extracted from `mods/LegacyMechanics-4.7.12.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string), `ConfigFieldHelp` (one new help line,
`referenceMaxPrestige20MigratedV1`), `ProgressionGuiApi` and `UltraPrestigeScreens` (the `held_max`
fallback `"10"` is now the cap constant, 20; branch offsets shift with it). The other 21 are
unchanged.

## Re-baseline (2026-10-31, 4.7.13 prestige exchange packs)

Fourteen classes re-extracted from `mods/LegacyMechanics-4.7.13.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string), `PrestigeShopConfig` (8 default packs, one-time
`migratePacks18` on load and save-back), `PrestigeShopConfig$Exchange` (`PACK_BONUS` table, new
`packs18MigratedV1` field, `payout` reads the table), `PrestigeShopHooks` (two help lines),
`PrestigePointsSystem` (`TURN_IN_AMOUNTS` 8 packs, `pointsForTurnIn` delegates to `payout`),
`UltraPrestigeScreens` (Bulk line helper, `exchangeLabel` "Exchange 18: +28 favor", exchange self-test), `ProgressionGuiApi` (lore). The
seven other `PrestigeShopConfig` inner classes differ only in line numbers. The other 11 are
unchanged.

## Re-baseline (2026-10-31, 4.7.14 dmzrevamp 2.2.4)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.14.jar` (javap: version string
only). The other 24 are unchanged, also when compiled against dmzrevamp 2.2.4 and DragonMineZ 2.2.1.

## Re-baseline (2026-10-31, 4.7.15 prestige need ladder)

Three classes re-extracted from `mods/LegacyMechanics-4.7.15.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string), `ProgressionGuiApi` and `UltraPrestigeScreens` (player text:
"Need" instead of "your cap"; lore lines built with `UltraStyle`). The other 22 are unchanged.

## Re-baseline (2026-10-31, 4.7.16 prestige level cap ladder)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.16.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-10-31, 4.7.17 sparring stun / clash)

Two classes re-extracted from `mods/LegacyMechanics-4.7.17.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string) and `ConfigFieldHelp` (help lines for the new sparring
timer fields). The other 23 are unchanged.

## Re-baseline (2026-10-31, 4.7.18 prestige cap held sync)

Two classes re-extracted from `mods/LegacyMechanics-4.7.18.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string) and `PrestigePointsSystem` (`turnIn` now calls
`PrestigeSystem.pushHeldToCap` after lowering held; nothing else). The other 23 are unchanged.

## Re-baseline (2026-10-31, 4.7.19 quest technique unlock)

`AdaptiveDifficultyMod` re-extracted from `mods/LegacyMechanics-4.7.19.jar` (javap: version string
only). The other 24 are unchanged.

## Re-baseline (2026-11-01, 4.7.20 Ultra chamber exempt)

`AdaptiveDifficultyMod` re-baselined for `LegacyMechanics-4.7.20.jar` (javap: version string only). The
other 24 are unchanged.

## Re-baseline (2026-11-01, 4.7.21 confirm pages, God Ki wallet, Ultimate permanent)

Eleven classes re-baselined for `LegacyMechanics-4.7.21.jar`; javap diffs checked:
`AdaptiveDifficultyMod` (version string); `PrestigePointsSystem` (`unbuyUltimate` removed, the
`GuiClickConfirm` gates on tier / Ultimate / Majin / Mutant buy and remove removed);
`PrestigeCustomShop` (buy / remove gates removed, `removeRefund` added, `levelSuffix` public);
`PrestigeShopConfig` (`cleanId` public); `PrestigeShopHooks` (God Ki and Ultimate help text);
`GodKiEnhancementShop` (Effects buy points to the wallet, `levelUpFromWallet`, `storeLevel`,
one-time `refundEffectsInvestment`); `ProgressionGuiApi` (`unultimate` only says it is permanent);
`UltraPrestigeScreens` (`ask:` confirm pages, God Ki wallet page, Effects without God Ki and
Remove Ultimate). `PrestigeCustomShop$PotionWant`, `$StatWant` and `PrestigePointsSystem$SkillOffer`
differ only in line-number tables. The other 14 are unchanged.

## Re-baseline (2026-11-03, 4.7.31 GUI humanization)

`AdaptiveDifficultyMod` (version string), `ProgressionGuiApi` (prestige lore says Level cap / Reach level X
first, one Global TP boost: OFF format) and `UltraPrestigeScreens` (Level cap wording, Remove Mutant /
Majin first, full skill names, shop-empty next step, Edit shop moved to Staff Admin) re-baselined for
`LegacyMechanics-4.7.31.jar`; javap member lists identical (string and body changes only). The other 22
are unchanged.

## Re-baseline (2026-11-02, 4.7.30 grant-first form skill fix)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.30.jar`; javap
diff checked. The other 24 are unchanged.

## Re-baseline (2026-11-07, 4.7.43 slot capture at logout)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.43.jar`; javap diff checked
(the `4.7.42` -> `4.7.43` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-06, 4.7.42 non-PvP hit-taken mastery)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.42.jar`; javap diff checked
(the `4.7.41` -> `4.7.42` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-06, 4.7.41 fresh character slot stats)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.41.jar`; javap diff checked
(the `4.7.40` -> `4.7.41` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-06, 4.7.40 NPC spar mastery)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.40.jar`; javap diff checked
(the `4.7.38` -> `4.7.40` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-05, 4.7.38 Glind godforms body parts)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.38.jar`; javap diff checked
(the `4.7.37` -> `4.7.38` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-05, 4.7.37 godforms natural mastery + chamber wave cap)

`AdaptiveDifficultyMod` (version string) and `GodKiEnhancementShop` re-baselined for `LegacyMechanics-4.7.37.jar`;
javap diff checked: the `4.7.36` -> `4.7.37` constant; in `GodKiEnhancementShop` the new `GOD_FORMS_MASTERY`
constant and `naturalGodKiMastery`, `canUseCustomGodForms` reading it, and the new godforms block text in
`blockReason` (the rest is constant-pool renumbering). The other 23 are unchanged.

## Re-baseline (2026-11-05, 4.7.36 audit fixes + pistons)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.36.jar`; javap diff checked
(the `4.7.35` -> `4.7.36` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-05, 4.7.35 dragon balls)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.35.jar`; javap diff checked
(the `4.7.34` -> `4.7.35` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-04, 4.7.34 God Ki wallet 10 levels)

`AdaptiveDifficultyMod` (version string), `PrestigeShopConfig` and `PrestigeShopConfig$GodKi` (default
`maxPoints` 10, one-time 5 -> 10 migration and its flag), `GodKiEnhancementShop` (`MAX_INVESTMENTS` 10),
`PrestigeAdminCommandTree` (inlined `MAX_INVESTMENTS`) and `PrestigeShopHooks` (help lines) re-baselined
for `LegacyMechanics-4.7.34.jar`. The other seven `PrestigeShopConfig$*` inner classes differ only in
`LineNumberTable` entries (source lines moved); javap diffs checked. The other 12 are unchanged.

## Re-baseline (2026-11-02, 4.7.29 wallet God Ki / Divine Ki lines)

`AdaptiveDifficultyMod` (version string), `UltraPrestigeScreens` (level-line pages and confirm read the
line's own title: God Ki / Divine Ki), `GodKiEnhancementShop` (`hasEnhancement` also true at wallet God
Ki level 1+) and `PrestigePointsSystem` (`reapplyAllShopPurchases` calls `KiMasteryTrack.reapplyAll`)
re-baselined for `LegacyMechanics-4.7.29.jar`; javap diffs checked. The other 21 are unchanged.

## Re-baseline (2026-11-02, 4.7.28 chamber wave cooldown)

`AdaptiveDifficultyMod` (version string), `ConfigRegistry` (new `chamberWaveCooldownSeconds` key in the
progression group; the string switch renumbers around it) and `ConfigFieldHelp` (its help line)
re-baselined for `LegacyMechanics-4.7.28.jar`; javap diffs checked. The other 22 are unchanged. `ConfigFieldHelp` re-baselined
again in the same version for the `chamberWaveTpMultiplier` help line (default now 0.025).

## Re-baseline (2026-11-02, 4.7.27 grant-first group discovery)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.27.jar`; javap
diff checked. The other 24 are unchanged.

## Re-baseline (2026-11-02, 4.7.26 God Trial wave TP)

`AdaptiveDifficultyMod` (version string) and `ConfigFieldHelp` (the `chamberWaveTpMultiplier` help
line now names the God Trial) re-baselined for `LegacyMechanics-4.7.26.jar`; javap diffs checked
(one constant each). The other 23 are unchanged.

## Re-baseline (2026-11-01, 4.7.25 first god form grant)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.25.jar`; javap
diff checked. The other 24 are unchanged.

## Re-baseline (2026-11-01, 4.7.24 chamber wave TP)

`AdaptiveDifficultyMod` (version string), `ConfigRegistry` (new `chamberWaveTpMultiplier` key in the
progression group; the string switch renumbers around it) and `ConfigFieldHelp` (its help line)
re-baselined for `LegacyMechanics-4.7.24.jar`; javap diffs checked. The other 22 are unchanged.

## Re-baseline (2026-11-01, 4.7.23 revive cooldown and revive all)

`AdaptiveDifficultyMod` (version string), `ConfigRegistry` (new `reviveCooldownSeconds` key in the
access group) and `ConfigFieldHelp` (its help line) re-baselined for `LegacyMechanics-4.7.23.jar`;
javap diffs checked. The other 22 are unchanged.

## Re-baseline (2026-11-01, 4.7.22 God Ki refund order)

`AdaptiveDifficultyMod` (version string) and `GodKiEnhancementShop` (`levelUpFromWallet` public and
refunds first, `adminSetInvested` refunds first, `refundEffectsInvestment` waits for the character,
new `refundOnLogin`) re-baselined for `LegacyMechanics-4.7.22.jar`; javap diffs checked. The other
23 are unchanged.

## Refresh the reference set

```bash
REF="tools/dmz-adaptive-difficulty/reference/prestige-shop-228.1"
# CLASS_PATHS list lives in sim/audit_prestige_shop_classes.py (25 entries).
# For each <path> in that list: unzip -p "$AUDITED_JAR" <path> > "$REF/<path>"
```

`AdaptiveDifficultyMod.class` carries the ship version string — bumping the ship line changes it and
will trip the gate; re-baseline in the same commit as the version bump. Do not hand-edit `.class`
files; re-extract from an audited jar when the baseline changes. Keep the `CLASS_PATHS` list in
`sim/audit_prestige_shop_classes.py` in sync with the committed files.

## Re-baseline (2026-11-08, 4.7.44 dojo roster / previous members)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.44.jar`; javap diff checked
(the `4.7.43` -> `4.7.44` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-08, 4.7.45 chamber kill mastery)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.45.jar`; javap diff checked
(the `4.7.44` -> `4.7.45` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-10, 4.7.46 Ultra 0.5.3 parts + UI batch)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.46.jar`; javap diff checked
(the `4.7.45` -> `4.7.46` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-10, 4.7.47 Noea removed)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.47.jar`; javap diff checked
(the `4.7.46` -> `4.7.47` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-10, 4.7.48 model previews)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.48.jar`; javap diff checked
(the `4.7.47` -> `4.7.48` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-11, 4.7.49 layout, forms fit, audit fixes)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.49.jar`; javap diff checked
(the `4.7.48` -> `4.7.49` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-15, 4.7.50 Bio Android drain TP)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.50.jar`; javap diff checked
(the `4.7.49` -> `4.7.50` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-16, 4.7.51 DMZ Ultra 0.5.7 catalog)

`AdaptiveDifficultyMod` (version string only) re-baselined for `LegacyMechanics-4.7.51.jar`; javap diff checked
(the `4.7.50` -> `4.7.51` constant is the only change). The other 24 are unchanged.

## Re-baseline (2026-11-16, 4.7.52 menu fit)

`AdaptiveDifficultyMod` (version string only) and `gui/ultra/UltraPrestigeScreens` (the two new
`UltraScreenSpec.fitMenu()` calls in `base`/`sub`, nothing else) re-baselined for
`LegacyMechanics-4.7.52.jar`; javap diffs checked. The other 23 are unchanged.

## Re-baseline (2026-11-17, 4.7.53 Ki Control per character)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified) from
`LegacyMechanics-4.7.53.jar`. The other 24 are unchanged.

## Re-baseline (2026-11-17, 4.7.54 Bi-Dimensional Radar takes demon balls)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified) from
`LegacyMechanics-4.7.54.jar`. The other 24 are unchanged.

## Re-baseline (2026-11-17, 4.7.55 centered menus)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified) from
`LegacyMechanics-4.7.55.jar`. The other 24 are unchanged.

## Re-baseline (2026-11-18, 4.7.56 GUI humanization)

Eight classes were re-extracted from `LegacyMechanics-4.7.56.jar` after a javap string-constant
diff showed only the intended copy changes: `AdaptiveDifficultyMod` (version), `ConfigEditor`
(the Prestige shop editor category), `UltraPrestigeScreens` (prestige confirm wording, full skill
names, Bulk line, tier status words, staff perk line), `ProgressionGuiApi` (turn-in usage and
legacy lore wording), `PrestigePointsSystem` (shared "Not enough favor" sentence, public
turnInAmountsText), and `PrestigeCustomShop` with its `StatWant` / `PotionWant` inner classes
(lock reasons, readable stat names). The other 17 are unchanged. `UltraPrestigeScreens` was
re-extracted once more for the "N favor" unit on prestige tier buttons.

## Re-baseline (2026-11-19, 4.7.57 menu regressions)

Only `AdaptiveDifficultyMod` was re-extracted (version constant only, javap-verified) from
`LegacyMechanics-4.7.57.jar`. The other 24 are unchanged.

## Re-baseline (2026-11-20, 4.7.58 LM client renderer)

Two classes were re-extracted from `LegacyMechanics-4.7.58.jar` after a javap diff showed only the
intended changes: `AdaptiveDifficultyMod` (version constant, and the by-name client renderer boot
that runs only on a game client) and `ConfigFieldHelp` (the new `requireLmClient` help line). The
other 23 are unchanged.

## Re-baseline (2026-11-20, 4.7.59 Difficulty Momentum)

Three classes were re-extracted from `LegacyMechanics-4.7.59.jar` after a javap diff showed only the
intended changes: `AdaptiveDifficultyMod` (version constant), `ConfigEditor` (the new Momentum
section) and `ConfigFieldHelp` (help lines for the four momentum settings). No signature changed.
The other 22 are unchanged.

## Re-baseline (2026-11-20, 4.7.60 merge of 4.7.58 and 4.7.59, Saiyan Royal skin)

Two classes were re-extracted from `LegacyMechanics-4.7.60.jar` after a javap diff showed only the
intended changes: `AdaptiveDifficultyMod` (version constant) and `ConfigFieldHelp` (the help text now
carries both the 4.7.58 `requireLmClient` line and the four 4.7.59 momentum lines). `ConfigEditor`
already matched the 4.7.59 baseline. No signature changed. The other 23 are unchanged.

## Re-baseline (2026-11-21, 4.7.61 UI polish)

- `AdaptiveDifficultyMod.class`: VERSION 4.7.61.
- `ConfigEditor.class`: `valueText` shows number lists ("60, 300, 900") instead of `[I@hash`, and `coerce` reads
  comma-separated numbers into a primitive array. No shop logic changed.

## Re-baseline (2026-11-21, 4.7.62 menu skins)

- `AdaptiveDifficultyMod.class`: VERSION 4.7.62 only. The other 24 are unchanged.

`AdaptiveDifficultyMod` and `config/editor/ConfigFieldHelp` re-baselined for `LegacyMechanics-4.7.78.jar`: rival teams
were removed (the startup log no longer reports FTB Teams; the team settings' help lines are gone with the settings).

## Re-baseline (2026-11-24, 4.7.81 GuiKit layout pass)

`UltraPrestigeScreens` re-baselined for `LegacyMechanics-4.7.81.jar`: menu layout only (shop, tiers and mastery
buttons in two columns and normal style, mastery pager row, headings on confirm pages, the irreversible exchange in
danger style, "Reach level ... first" on a wide row). No price, wallet or purchase logic changed. The other 24 are
unchanged.

## Re-baseline (2026-11-24, 4.7.84 navigation and copy)

`UltraPrestigeScreens` (tabs Home / Shop / Trade, Prestige now on Home, unaffordable buys dim, Trade copy, effect
lines), `ConfigFieldHelp` (help text without the `V3:` prefix) and `ProgressionGuiApi` (Coins lore copy) re-baselined
for `LegacyMechanics-4.7.84.jar`. Menu and copy changes only: no price, wallet, favor or purchase logic changed. The
other 22 are unchanged.

## Re-baseline (2026-11-25, 4.7.85 shortfall offers)

`UltraPrestigeScreens` re-baselined for `LegacyMechanics-4.7.85.jar`: a "Not enough favor" confirm offers "Earn favor:
Trade" through the shared `UltraScreenSpec.offerGetMore` (the page's own line and button helpers are gone). No price,
wallet, favor or purchase logic changed. The other 24 are unchanged. These reference `.class` files are not build
output: `build.sh` verifies the built classes against them byte for byte, so a class that changes must be re-extracted
here in the same commit, or the build fails at the prestige-shop verify step.

## Re-baseline (2026-11-25, 4.7.86 height budget)

`UltraPrestigeScreens` re-baselined for `LegacyMechanics-4.7.86.jar`: the skill shop lists its skills in three columns
with captions fitted by measured width, so the page fits the 300 px menu height budget. No price, wallet, favor or
purchase logic changed. The other 24 are unchanged.

## Re-baseline (2026-11-25, 4.7.88 one command tree)

`AdaptiveDifficultyMod` (registers the creative-mode admin gate and the dojo world rules), `ConfigFieldHelp`,
`ProgressionGuiApi`, `PrestigePointsSystem`, `PrestigeShopHooks` and `PrestigeCustomShop` re-baselined for
`LegacyMechanics-4.7.88.jar`. Every LM command moved under `/lm`, so the help and usage text in these classes now
names the new paths (`/lm admin prestige ...` for the old padmin tree, `/lm admin progression ...`,
`/lm skillcheck`, `/lm terminal`, `/lm difficulty`). Text only in the five shop/help classes: no price, wallet, favor
or purchase logic changed. The other 19 are unchanged.

## Re-baseline (2026-11-26, 4.8.2 Part E: LM client mandatory)

`AdaptiveDifficultyMod` (the client-start error line no longer says menus fall back to KaiPath) and `ConfigFieldHelp`
(`guiBackend` and `requireLmClient` help: the LM client's menus, on by default) re-baselined from the Part E build
(still versioned 4.8.1; the 4.8.2 bump re-drifts `AdaptiveDifficultyMod` by design, use
`rebaseline-version-class.sh`). Text only: no price, wallet, favor or purchase logic changed. The other 23 are
unchanged.

## Re-baseline (2026-11-29, 4.8.6 Part A: LM client required, no toggle)

`ConfigFieldHelp` re-baselined from the 4.8.6 Part A build: the `requireLmClient` help line is gone with the config
field (the LM client is required with no toggle). Text only: no price, wallet, favor or purchase logic changed. The
other 24 are unchanged.

## Re-baseline (2026-11-30, 4.8.7 Part A: in-game changelog)

`ConfigFieldHelp` re-baselined from the 4.8.7 Part A build: four new help lines (`changelogEnabled`,
`changelogJoinNotice`, `changelogNoticeDelaySeconds`, `changelogNoticeText`) in the text block. Text only: no price,
wallet, favor or purchase logic changed. The other 24 are unchanged. (Part B adds its own help line; the lead
re-baselines again after merging.)

`ConfigFieldHelp` re-baselined from the 4.8.7 Part B build: one new help line (`sparFirstHitGraceMs`, the 15 s
first-hit grace). The other 24 are unchanged.

`ConfigFieldHelp` re-baselined again from the merged 4.8.7 build (Part A's four help lines plus Part B's
`sparFirstHitGraceMs` line). The other 24 are unchanged.

## Re-baseline (2026-12-12, 4.8.13 Part B: chamber kill TP, Popo power limit)

`ConfigRegistry` and `ConfigFieldHelp` re-baselined: two new config keys (`chamberKillTpMultiplier`,
`popoWaveMaxPowerPct`) and their help lines. No price, wallet, favor or purchase logic changed. The other 23 are
unchanged.

## Re-baseline (2026-12-13, 4.8.14: Royal Proving kill TP)

`ConfigRegistry` and `ConfigFieldHelp` re-baselined: one new config key (`provingKillTpMultiplier`) and its help
line. No price, wallet, favor or purchase logic changed. The other 23 are unchanged.

## Re-baseline (2026-12-13, 4.8.15 fix 10: prestige confirm token)

`ProgressionGuiApi` and `UltraPrestigeScreens` re-baselined: the menu's Confirm prestige button carries a one-shot
token (`do:confirm_now:<token>`, issued by `PrestigeSystem.armGuiConfirm`) and the dispatcher passes it to
`PrestigeSystem.confirmFromGui(player, token)`. No price, wallet, favor or purchase logic changed. The other 23 are
unchanged.
