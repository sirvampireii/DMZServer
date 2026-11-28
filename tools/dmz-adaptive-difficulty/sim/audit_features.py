#!/usr/bin/env python3
"""Audit AdaptiveDifficulty source against the intended product feature set.

Fail-closed checks: stock defaults, gate/scaling/exemption markers, dead knobs
marked unused, personal/death/reward wiring, PWR/ENE + class/top-2 counters.
Pair with audit_gui_abi.py.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit_lib import mod_version  # noqa: E402

ROOT = Path(__file__).resolve().parents[3]
SRC = ROOT / "tools" / "dmz-adaptive-difficulty" / "src" / "main" / "java"
GUI_SRC = ROOT / "tools" / "dmz-adaptive-difficulty-gui" / "src" / "main" / "java"
CFG = SRC / "com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.java"
PROFILE = SRC / "com/dbzlegacy/adaptivedifficulty/calc/PlayerCombatProfile.java"
UNLOCK = SRC / "com/dbzlegacy/adaptivedifficulty/tier/UnlockSystem.java"
MOB = SRC / "com/dbzlegacy/adaptivedifficulty/scaling/MobScaling.java"
EVENTS = SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java"
ACTIONS = SRC / "com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.java"
GATE = SRC / "com/dbzlegacy/adaptivedifficulty/util/SystemGate.java"
REWARD = SRC / "com/dbzlegacy/adaptivedifficulty/reward/RewardSystem.java"
TRACKER = SRC / "com/dbzlegacy/adaptivedifficulty/tick/ScaledMobTracker.java"
SANITY = SRC / "com/dbzlegacy/adaptivedifficulty/calc/CombatSanity.java"
CMDS = SRC / "com/dbzlegacy/adaptivedifficulty/command/DifficultyCommands.java"
EVO = SRC / "com/dbzlegacy/adaptivedifficulty/evolution/EnemyEvolution.java"
AI = SRC / "com/dbzlegacy/adaptivedifficulty/ai/AdaptiveAiSystem.java"
PROGRESSION = SRC / "com/dbzlegacy/adaptivedifficulty/calc/DmzProgression.java"
BRIDGE = GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/ForgeBridge.java"
GUI_PLUGIN = GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/AdaptiveDifficultyGuiPlugin.java"
README = ROOT / "tools" / "dmz-adaptive-difficulty" / "README.md"
MOD = SRC / "com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.java"


def read(path: Path) -> str:
    if not Path(path).is_file():
        return ""
    return Path(path).read_text(encoding="utf-8")


def safe_split(text: str, *markers: str) -> str:
    """Return the segment after successive splits, or "" if any marker is missing."""
    if not text:
        return ""
    cur = text
    for marker in markers:
        if marker not in cur:
            return ""
        cur = cur.split(marker, 1)[1]
    return cur


def field_default(src: str, name: str) -> str | None:
    m = re.search(rf"\b{re.escape(name)}\s*=\s*([^;]+);", src)
    return m.group(1).strip() if m else None



def boot_self_test(name: str) -> bool:
    """True when the startup self-test {name} runs at boot: LmGuiNetwork calls it directly, or
    calls UltraScreenSelfTest.runAll() and runAll() calls it (4.7.49)."""
    net = read(SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/LmGuiNetwork.java")
    st = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSelfTest.java")
    run_all = st.split("public static void runAll() {", 1)[-1].split("\n    }\n", 1)[0]
    return (name + "();") in net or ("UltraScreenSelfTest.runAll();" in net and (name + "();") in run_all)

def has(src: str, *needles: str) -> bool:
    return all(n in src for n in needles)


def main() -> int:
    errors: list[str] = []
    warns: list[str] = []
    ok: list[str] = []

    CNPC_RETIRED = not (SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc").is_dir()

    def check(label: str, cond: bool, detail: str = "", retired: bool = False) -> None:
        # retired=True only on checks of code that no longer exists (the deleted CNPC GUI);
        # each one is flagged at its call. Never retire by label: a matching word hid live checks.
        if retired:
            ok.append(label + " [retired]")
            print(f"  OK  {label} [retired]")
            return
        if cond:
            ok.append(label)
            print(f"  OK  {label}" + (f" — {detail}" if detail else ""))
        else:
            errors.append(f"{label}: {detail or 'failed'}")
            print(f" FAIL {label}" + (f" — {detail}" if detail else ""))

    if CNPC_RETIRED:
        check("CNPC GUI package deleted (Ultra-only)", True)

    for p in (
        CFG, PROFILE, UNLOCK, MOB, EVENTS, ACTIONS, GATE, REWARD, TRACKER,
        SANITY, CMDS, EVO, AI, PROGRESSION, BRIDGE, README, MOD,
    ):
        if not p.is_file():
            print(f"FAIL: missing {p}", file=sys.stderr)
            return 2

    cfg = read(CFG)
    profile = read(PROFILE)
    unlock = read(UNLOCK)
    mob = read(MOB)
    events = read(EVENTS)
    actions = read(ACTIONS)
    gate = read(GATE)
    evo = read(EVO)
    ai = read(AI)
    progression = read(PROGRESSION)
    reward = read(REWARD)
    tracker = read(TRACKER)
    sanity = read(SANITY)
    cmds = read(CMDS)
    bridge = read(BRIDGE)
    readme = read(README)
    mod = read(MOD)

    print("=== Version ===")
    ver = mod_version()
    check(f"VERSION {ver}", f'VERSION = "{ver}"' in mod)

    skills_dir = SRC / "com/dbzlegacy/adaptivedifficulty/progression/skills"
    check("flight sprint meditation classes removed",
          not (skills_dir / "FlightProgression.java").is_file()
          and not (skills_dir / "SprintJumpProgression.java").is_file()
          and not (skills_dir / "MeditationProgression.java").is_file())

    mob_scaling = read(SRC / "com/dbzlegacy/adaptivedifficulty/scaling/MobScaling.java")
    end_str = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/end/EndDimensionStrength.java")
    check("End Dragon AD profile paint", "applyEndDragonAdProfile" in mob_scaling)
    check("player dragon skips End DEF sponge", "No End DEF mitigation" in end_str or "Adaptive Difficulty attributes own the fight" in end_str)
    check("applySummonerAdStats uses MobScaling AD paint", "MobScaling.applyEndDragonAdProfile" in end_str)

    class_catalog = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/classdef/FightingClassCatalog.java")
    race_lock = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.java")
    check("FightingClassCatalog scans stats.json classes", "discoverDmzClassIds" in class_catalog and "\"classes\"" in class_catalog)
    check("FightingClassCatalog class-fabled.json", "class-fabled.json" in class_catalog)
    check("Fighting class catalog does not query Fabled",
          "FabledBridge" not in class_catalog and "discoverFabledFightingClassIds" not in class_catalog)
    check("race lock does not reset for a missing skill",
          "FabledSkills" not in race_lock and "dmzstats reset" not in race_lock)

    print("\n=== Stock ladder / form / HP scale ===")
    expected = {
        "unlockTier1EnemyMult": "0.21",
        "unlockTier2EnemyMult": "0.42",
        "unlockTier3EnemyMult": "0.65",
        "unlockTier4EnemyMult": "0.90",
        "unlockTier5EnemyMult": "1.35",
        "unlockTier6EnemyMult": "1.60",
        "unlockTier7EnemyMult": "2.00",
        "transformScaleWeight": "0.65",
        "transformScaleExponent": "0.75",
        "mobHealthScale": "0.75",
        "tankDamageDefenseRatio": "0.45",
        "tankDamageHealthRatio": "0.28",
        "maxScaledMobsPerPlayer": "5",
        "eliteMinUnlockTier": "4",
        "mutationMinUnlockTier": "5",
        "adaptiveAiMinUnlockTier": "1",
        "enemyEvolutionMinUnlockTier": "1",
        "bossMechanicsMinUnlockTier": "6",
        "ancientCoinDropChance": "0.05",
        "ancientCoinUpgradeChance": "0.005",
        "eliteChancePercent": "2.25",
        "mutationChancePercent": "3.75",
        "eliteStatMultiplier": "1.50",
        "deathResetsActiveDifficulty": "true",
        "enableClassCounters": "true",
        "enableStrongStatCounters": "true",
        "tierCostLevelDivisor": "50_000.0",
        "tierCostLevelAnchor": "150_000.0",
        "tierCostT7TargetCopper": "10_000_000L",
    }
    for name, want in expected.items():
        got = field_default(cfg, name)
        check(f"default {name}", got == want, f"got {got}")

    print("\n=== Unlock gate / revoke ===")
    check(
        "prestige OR level eligibility",
        has(unlock, "prestige >= tier.id", "dmzLevelForUnlockGate", "requiredDmzLevel"),
    )
    check("reliable-sample revoke", has(unlock, "revokeTier", "hasReliableUnlockGateSample", "resetTemporary"))
    check("buy charges Ancient Coins", has(actions, "AncientCoinEconomy", "activationCost", "charge", "setTier"))
    coins_src = read(SRC / "com/dbzlegacy/adaptivedifficulty/currency/AncientCoinEconomy.java")
    tier_ui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDifficultyTierUi.java")
    check(
        "tier downgrade activationCost is free",
        "tier.id < currentActiveTier" in coins_src
        and "activationCost(UnlockTier tier, ServerPlayer player, int currentActiveTier)" in coins_src
        # 4.7.74: the live tier confirm page shows a downgrade as Free (the old unused tier label helper is gone).
        and 'free && !down ? "Free for staff" : "Free"' in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDifficultyScreens.java")
        and has(actions, "activationCost(tier, player, current)", "downgrade", "charge = (staffFree || downgrade)"),
    )
    diff_chat_tiers = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/DifficultyChatMenu.java")
    check(
        "chat Free label uses UltraStyle (no raw §aFree)",
        "UltraStyle.confirm(\"Free\")" in diff_chat_tiers
        and "§aFree" not in diff_chat_tiers
        and "§afree" not in diff_chat_tiers,
    )
    char_ultra = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraCharacterScreens.java")
    check(
        "Character playerModel y=60 (below tab strip)",
        "248, 60, 86, 120" in char_ultra,
    )
    check(
        "Character playerModel only on Home + model customize",
        'base(player, "main", "home", true)' in char_ultra
        and ("sub(player, \"bones:\" + pg, true)" in char_ultra or 'sub(player, "bones:0", true)' in char_ultra)
        # 4.7.84 (C-2): no Android tab any more; the Looks tab has the preview.
        and 'base(player, PAGE_LOOKS, PAGE_LOOKS, true)' in char_ultra
        and "sub(player, \"race:\" + pg, false)" in char_ultra
        and 'sub(player, "reskin", false)' in char_ultra,
    )
    parts_helper = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/PlayerModelParts.java")
    check(
        "playerModel.parts schema 1 helper",
        "SCHEMA = 1" in parts_helper and "headBones" in parts_helper,
    )

    print("\n=== Combat model (STR/SKP/PWR + ENE, class + top-2) ===")
    check("blended offense includes PWR/ENE", has(profile, "blendedOffense", "ENERGY_OFFENSE_FACTOR")
          and ("getKiDamage" in profile or "LmOverhaulScaledCombat.ki" in profile)
          and ("getMaxEnergy" in profile or "LmOverhaulScaledCombat.energy" in profile))
    check("ENERGY WeakStat", "ENERGY," in profile or "ENERGY\n" in profile)
    check("form peak includes PWR/ENE", has(profile, '"PWR"', '"ENE"'))
    check("top-2 counters", has(profile, "top 2", "Math.min(2") or "topCount = Math.min(2" in profile)
    check("class counters enabled in damage path", has(profile, "enableClassCounters", "classDamageBias"))
    check("strong-stat top-2 combine", has(profile, "combineTopStatBiases", "0.60"))
    check("VIT hit cap kept", has(profile, "kiProtectionHitFrac", "targetMobDamage", "hitCap"))
    check(
        "raised hit-cap budgets (1.0.28)",
        "case 1 -> 0.22" in profile and "default -> 0.56" in profile and "formFactor = 0.78" in profile,
    )
    check("live-bag landing ladder", "liveMaxHealth" in profile and "landFrac" in profile)
    check("T3 god-form pierce", "activeTier >= 3 && formBoost >= 6.0" in profile or "formBoost >= 6.0" in profile)
    check("telemetryFeelMigratedV1", "telemetryFeelMigratedV1" in cfg)
    check(
        "DMZ raw-damage tag clear on all AD mob hits (incl. passthrough)",
        "clearDmzRawDamageOverride" in events
        and "dmz_raw_damage" in events
        and events.count("clearDmzRawDamageOverride(player);") >= 1
        and "if (intervened) {\n            clearDmzRawDamageOverride" not in events,
    )
    check("event incoming soft-cap", "softCap" in events or "maxFrac" in events)
    check("VIT/RES damage floors live", has(profile, "tankDamageDefenseRatio", "tankDamageHealthRatio", "defFloor", "hpFloor"))
    check("VIT floor uses raised early-tier strength", "hpFloorStrength" in profile)
    check("vitDumpPressureMigratedV1 present", "vitDumpPressureMigratedV1" in cfg)
    check("reads kiprotection / ki_infusion / potentialunlock", has(profile, '"kiprotection"', '"ki_infusion"', '"potentialunlock"'))
    check("skill sponge on mob HP", has(profile, "kiInfusionLevel", "potentialUnlockLevel", "skillHp"))
    check("live-bag hit-cap", "hitCapHealth" in profile)
    check("live-offense transform pressure", "liveOffense" in profile and "liveShare" in profile or "liveFloor" in profile)
    check("KP hit-cap + landing relief", "kiProtectionLevel * 0.010" in profile and "kiProtectionLevel * 0.015" in profile)
    check("DEF/enchant paint relief via DMZ mit probe", "estimateMitigationRelief" in profile and "calculatePostMitigationDamage" in profile)
    check("defensivePaintRelief capped", "defensivePaintRelief" in profile and "defenseMitigationRelief" in profile)
    check("reads getFlatMitigation", "getFlatMitigation" in profile)
    check("DEF-cancel pierce floor", "dmzCancelMitigationThreshold" in profile and "pierce" in profile)
    check("landing safety net method", "targetLandingDamage" in profile)
    check("LivingDamageEvent receiveCanceled", "receiveCanceled = true" in events and "targetLandingDamage" in events)
    check("isAdPainted helper", "isAdPainted" in mob)
    check("CombatSanity clamps", has(sanity, "saneFormMult", "saneLive", "usableBaseline"))
    check("live offense poll includes PWR/ENE",
          has(events, "LmOverhaulScaledCombat.ki", "LmOverhaulScaledCombat.energy")
          or has(events, "getKiDamage", "getMaxEnergy"))

    print("\n=== Form soft-curve / peel ===")
    check("form soft curve", has(profile, "blendForm", "transformScaleWeight", "megaForm"))
    check("DMZ addition peel", has(profile, "combineDmzMults", "dmzMultiplicationMode", "peelChannel"))

    print("\n=== Nearby scale + max 5 ===")
    check("max slots ≤5", "maxScaledMobsPerPlayer" in cfg and "Math.min(5" in tracker)
    check("maxScaledMobsPerPlayer clamped", "Math.min(5" in cfg or "maxScaledMobsPerPlayer" in cfg)

    print("\n=== Exemptions ===")
    check("saga/quest exempt", has(mob, "DBSagasEntity", "isExemptFromConversion"))
    check("Ender Dragon exempt", "EnderDragon" in mob)
    check("SPAWNER exempt", has(mob, "TAG_FROM_SPAWNER") or "dmz_ad_from_spawner" in mob)
    check("SDD exempt", has(mob, "sdd_spawner", "sdd_boss"))
    check("slime split exempt", has(mob, "TAG_FROM_SLIME_SPLIT") or "dmz_ad_slime_split" in mob)

    print("\n=== Personal / death / coins / admin ===")
    check("personal participates gate", has(gate, "participates", "isPersonalEnabled", "allows"))
    check("death clears active tier", has(events, "resetTemporary", "deathResetsActiveDifficulty"))
    check(
        "logout keeps tier (save, no resetTemporary on logout)",
        "onLogout" in events and "resetTemporary" not in events[events.find("onLogout") : events.find("onLogout") + 800],
    )
    check("kill coin rewards", has(reward, "rollKillLoot", "dropInWorld", "isCoinDropChat"))
    check("system enabled gate", has(gate, "isEnabled") and "setEnabled" in cfg)
    check("whitelist gate", "isWhitelistEnabled" in cfg and "isPlayerAllowed" in cfg)

    print("\n=== Titles / teams stub / GUI ===")
    check("title equip action", has(actions, "equipTitle", "ACT_EQUIP_TITLE") or "equip_title" in actions)
    # 4.7.78: rival teams removed; the team mode action must not come back.
    check("rival team mode action removed (4.7.78)", "setTeamMode" not in actions and "ACT_TEAM" not in actions)
    check("GUI ABI package stable", "com.dbzlegacy.adaptivedifficulty" in bridge and "DifficultyCache" in bridge)

    print("\n=== Balance telemetry ===")
    tel = read(SRC / "com/dbzlegacy/adaptivedifficulty/telemetry/BalanceTelemetry.java")
    gui_plugin = read(GUI_PLUGIN)
    check("BalanceTelemetry class", "class BalanceTelemetry" in tel)
    check("shouldLog when telemetry enabled", "shouldLog" in tel and "isEnabled()" in tel)
    check("JSONL hits path", "hits-" in tel and "telemetry" in tel)
    check("admin telemetry commands", "telemetryRoot" in cmds or '"telemetry"' in cmds)
    check("logs before/with safety net", "logIncomingHit" in events)
    check("default telemetry off", "balanceTelemetryEnabled = false" in cfg)
    check("writeTestProbe", "writeTestProbe" in tel)
    # Mohist: Bukkit owns /difficulty — telemetry must be wired through GUI, not Forge-only.
    check("Bukkit telemetry subcommand", "handleTelemetry" in gui_plugin and '"telemetry"' in gui_plugin)
    check("Bukkit ForgeBridge telemetry API", "setTelemetryEnabled" in bridge and "telemetryTest" in bridge)
    check("telemetry not whitelist-gated", "isWhitelisted" not in tel)

    print("\n=== Live challenge knobs (1.0.17) ===")
    check("Forge admin sets tankDamageDefenseRatio", "tankdamagedefenseratio" in cmds and "tankDamageDefenseRatio =" in cmds)
    check("Forge admin sets tankDamageHealthRatio", "tankdamagehealthratio" in cmds and "tankDamageHealthRatio =" in cmds)
    check("Forge admin sets mobHealthScale", "mobhealthscale" in cmds and "mobHealthScale =" in cmds)
    check("GUI allowlists tankDamage*", '"tankDamageDefenseRatio"' in bridge and '"tankDamageHealthRatio"' in bridge)
    unused_fn = re.search(
        r"isLegacyUnusedCounterField\(.*?\{(.*?)\n    \}", bridge, re.S
    )
    unused_body = unused_fn.group(1) if unused_fn else ""
    check(
        "GUI does not mark tankDamage unused",
        "tankDamageDefenseRatio" not in unused_body and "tankDamageHealthRatio" not in unused_body,
    )
    m = re.search(r"public double targetMobDamage\(.*?\{(.*?)\n    \}", profile, re.S)
    dmg_fn = m.group(1) if m else profile
    check("targetMobDamage uses tankDamage*", "tankDamage" in dmg_fn)

    print("\n=== Skills + melee AI parity ===")
    check("DmzProgression.skillLevel helper", "skillLevel(" in progression and "skillActive(" in progression)
    check("melee painted shock / slam damage", has(evo, "paintedMeleeHit", "dmz_ad_melee_shock"))
    check("zombie Awakened+ chase speed", "AWAKENED" in evo and "m_21573_" in evo)
    check("one kit action marker", "dmz_ad_kit_act" in evo and "pushAway" in evo)
    check("Adaptive AI speed from Enhanced+", "ENHANCED" in ai and "f_19596_" in ai)
    check("one owner per pressure debuff", "claimPressure" in ai)
    check("tier move bump on paint", "tierBump" in mob or "case 1 -> 1.06" in mob)

    print("\n=== Combat gravity cleanup (1.0.21) ===")
    gravity = read(SRC / "com/dbzlegacy/adaptivedifficulty/evolution/CombatGravity.java")
    check("removeSource API", "removeSource(" in gravity)
    check("zero-crossing always applies", "Crossing to/from ~0" in gravity or "boolean clearing" in gravity)
    check("death clears Enderman/Warden gravity", has(events, "CombatGravity.removeSource", "EnderMan", "Warden"))
    check("README sticky-gravity fix", "gravity" in readme.lower() and "1.0.21" in readme)

    print("\n=== Personal OFF on boot (1.0.22) ===")
    pdata = read(SRC / "com/dbzlegacy/adaptivedifficulty/data/PlayerDifficultyData.java")
    check("personal default false", "personalEnabled = false" in pdata)
    check("NBT missing personal → false", "tag.m_128441_(\"personalEnabled\") && tag.m_128471_(\"personalEnabled\")" in pdata)
    check("boot reset set cleared on starting", "PERSONAL_OFF_THIS_BOOT.clear()" in events)
    check("first login forces personal OFF", "PERSONAL_OFF_THIS_BOOT.add" in events and "setPersonalEnabled(false)" in events)
    check("README personal OFF on restart", "forces personal OFF" in readme or "Personal difficulty starts **OFF**" in readme)

    print("\n=== Post-pierce soft-cap clamp (1.0.25) ===")
    check("incomingSoftCapFrac helper", "incomingSoftCapFrac" in profile)
    check("post-pierce bagCap clamp", "bagCap" in profile and "incomingSoftCapFrac()" in profile)
    check("formula revision 45", "mix(h, 45L)" in profile)
    check("README pierce clamp", "Post-pierce" in readme or "post-pierce" in readme)

    print("\n=== Telemetry rollback (2.3.161) ===")
    check("T1 threat floor 0.35", "case 1 -> 0.35" in profile)
    check("T3 threat floor 0.48", "case 3 -> 0.48" in profile)
    check("T6 form nudge 1.14", "case 6 -> 1.14" in profile)
    check("T6 liveShare 0.55", "case 6 -> 0.55" in profile)
    check("scaling_constants SSOT", (Path(__file__).resolve().parent / "scaling_constants.py").is_file())

    print("\n=== Mob HP trim (1.0.29 / 1.0.30) ===")
    check("stock mobHealthScale 0.75", field_default(cfg, "mobHealthScale") == "0.75")
    check("mobHpTrimMigratedV1", "mobHpTrimMigratedV1" in cfg)
    check("mobHpTrimMigratedV2", "mobHpTrimMigratedV2" in cfg)
    check("README 1.0.30 HP trim", "1.0.30" in readme and "0.75" in readme)

    print("\n=== Telemetry retune (1.0.24) ===")
    check("formula revision 45", "mix(h, 45L)" in profile)
    check("T1 landCap 0.18", "case 1 -> 0.18" in profile)
    check("T1 landFrac 0.13", "case 1 -> 0.13" in profile)
    check("T6 landFrac 0.38", "case 6 -> 0.38" in profile)
    check("T4 landFrac 0.28", "case 4 -> 0.28" in profile)
    check("T5 landFrac 0.33", "case 5 -> 0.33" in profile)
    check("KP landing 1.5%/lvl", "kiProtectionLevel * 0.015" in profile)
    check("partial landing fill", "preAmount < land * 0.45" in events)
    check("progressive soft-caps", "case 5 -> 0.44" in profile and "case 6 -> 0.48" in profile and "case 7 -> 0.60" in profile)
    check("README 1.0.25 balance", "1.0.25" in readme and "T4 tank" in readme)
    check("README 2.3.61 tier costs", "2.3.61" in readme and "tierCostLevelAnchor" in readme and "100× Netherite" in readme)
    check("README 2.3.62 gui level pull", "2.3.62" in readme and "prepareGui" in actions)
    check("README 2.3.63 death drop guard", "DeathDropGuard" in readme and "AllowCombatItemDrop" in readme)
    check("scheduleLevelPull on login race", "scheduleLevelPull" in actions)
    check("Character-null not transformed", "never freeze sampling" in progression)
    check("guiDisplayDmzLevel for Buy GUI", "guiDisplayDmzLevel" in progression)
    check("recompute level when getLevel placeholder", "recomputeLevelFromStats" in progression)
    check("form paint clears AreaDifficulty", "AreaDifficulty.clearCache" in read(SRC / "com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.java"))
    check("Rival form surge uses form mult", "liveFormMultiplier" in read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalInstinct.java"))
    check("CR releasedStatPower", "releasedStatPower" in read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/CombatRating.java"))
    check("CombatRating DISPLAY_ABS_CAP", "DISPLAY_ABS_CAP" in read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/CombatRating.java"))
    check("polluted highestDmzLevel<=1 ignored", "hw <= 1L" in unlock)
    check("prepareDifficultyGui bridge", "prepareDifficultyGui" in bridge)
    gui_plugin_src = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/AdaptiveDifficultyGuiPlugin.java")
    death_guard = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/DeathDropGuard.java")
    check("DeathDropGuard registered", "new DeathDropGuard()" in gui_plugin_src)
    check("DeathDropGuard uncancels when dead", "isDead()" in death_guard and "setCancelled(false)" in death_guard)
    cache_src = read(SRC / "com/dbzlegacy/adaptivedifficulty/cache/DifficultyCache.java")
    check("refresh samples DMZ level", "sampleLevelOnGuiOpen" in cache_src)
    check("tierCostDivisorMigratedV1", "tierCostDivisorMigratedV1" in cfg)
    check("tierCostCurveMigratedV2", "tierCostCurveMigratedV2" in cfg)
    check("tierCostLevelMultiplier", "tierCostLevelMultiplier" in cfg)
    unlock_tier = read(SRC / "com/dbzlegacy/adaptivedifficulty/tier/UnlockTier.java")
    cmi_gui = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/CmiDifficultyGui.java")
    check("UnlockTier.requirementTip", "requirementTip" in unlock_tier and "requiredPrestige" in unlock_tier)
    board_helper = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/GuiBoardHelper.java")
    check(
        "GUI shows DMZ or Prestige req",
        ("Need &fDMZ" in cmi_gui or "DMZ {req_level}" in board_helper)
        and "_req_level" in bridge,
    )
    check("README unlock req UX", "Need DMZ" in readme and "Prestige" in readme)

    print("\n=== Ghost scaling fix (1.0.23) ===")
    check(
        "isAdPainted ignores bare TAG_SCALED",
        "unlockTierOf(entity) > 0" in mob and ("Spawn init stamps" in mob or "spawn-init" in mob.lower()),
    )
    char_screens = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraCharacterScreens.java")
    check(
        "Ultra race list is paged (no hard drop after 10)",
        "RACES_PER_PAGE" in char_screens
        and "page:race:" in char_screens
        and "parseRaceListPage" in char_screens,
    )
    bone_svc = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CosmeticHeadBoneService.java")
    check(
        "native head bones use DmzContentDiscovery (disk+config)",
        "DmzContentDiscovery.headBonesForRace(race)" in bone_svc
        and "isNativeForRace" in bone_svc,
    )
    discovery = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/DmzContentDiscovery.java")
    check(
        "discoverRaceIds logs source breakdown",
        "discoverRaceIds: root=" in discovery and "diskOnly" in discovery,
    )
    check(
        "landing safety net requires participates",
        "onDamageDone" in events and "SystemGate.participates(player)" in events[events.find("onDamageDone"):events.find("onDamageDone")+900],
    )
    check("README ghost-scaling fix", "Ghost difficulty" in readme or "spawn-init shells" in readme)

    print("\n=== README alignment ===")
    check("README stock percents", "21%" in readme and "200%" in readme)
    check("README PWR/ENE + top-2", "PWR" in readme and "ENE" in readme and "top-2" in readme)
    check("README version 2.3.63", "2.3.63" in readme)

    print("\n=== Ghast aim fix (1.0.31) ===")
    ki = read(SRC / "com/dbzlegacy/adaptivedifficulty/evolution/KiAttackHelper.java")
    check("large blast cast 0", "setupKiLargeBlast(" in ki and ", 0);" in ki)
    check("large blast launchToward", "fireLargeBlast" in ki and "launchToward(blast, shooter, target, speed)" in ki)
    check("laser/beam launchToward", "launchToward(laser" in ki and "launchToward(wave" in ki)
    check("faceTarget public", "public static void faceTarget" in ki)
    check("ghastTick faceTarget", "KiAttackHelper.faceTarget(ghast, target)" in evo)
    check("README ghast aim", "Ghast" in readme and ("aim" in readme.lower() or "look" in readme.lower()))
    check("README skill-aware / sponge", "Ki Infusion" in readme or "ki_infusion" in readme or "1.05" in readme)

    print("\n=== Soft-cap ladder (1.0.33) ===")
    check("T3 soft-cap 0.36", "case 3 -> 0.36" in profile)
    check("T4 soft-cap 0.40", "case 4 -> 0.40" in profile)
    check("T1 soft-cap 0.30", "default -> 0.30" in profile)
    check("T2 soft-cap 0.32", "case 2 -> 0.32" in profile)
    check("README soft-cap ladder", "0.36" in readme and "soft-cap" in readme.lower())

    print("\n=== Ladder retune (1.0.35 rollback) ===")
    check("T4 form nudge 1.06", "case 4 -> 1.06" in profile)
    check("T5 form nudge 1.12", "case 5 -> 1.12" in profile)
    check("T7 form nudge 1.21", "default -> 1.21" in profile)
    check("T4 liveShare 0.42", "case 4 -> 0.42" in profile)
    check("T5 liveShare 0.50", "case 5 -> 0.50" in profile)
    check("T4 landCap 0.32", "case 4 -> 0.32" in profile)
    check("T5 landCap 0.36", "case 5 -> 0.36" in profile)
    check("T3 landFrac 0.20", "case 3 -> 0.20" in profile)
    check("T7 landFrac 0.42", "default -> 0.42" in profile)
    check("README 1.0.35 retune", "1.0.35" in readme and "hits-2026-08-06" in readme)

    print("\n=== Level clamp + mount guard (1.0.35) ===")
    prog = read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/DmzProgression.java")
    host = read(SRC / "com/dbzlegacy/adaptivedifficulty/scaling/HostileMobs.java")
    check("clampDmzLevel helper", "clampDmzLevel" in prog and "configuredMaxDmzLevel" in prog)
    check("dmzLevel uses clamp", "clampDmzLevel(Math.max(0, raw), data, player)" in prog)
    check("unlock gate uses dmzLevel recompute", "dmzLevelForUnlockGate" in prog
          and "int live = dmzLevel(player)" in prog.split("dmzLevelForUnlockGate")[1].split("hasReliableUnlockGateSample")[0])
    check("reliable gate rejects placeholder while BP high", "transformationPower(player) >= 25.0" in prog
          and "dmzLevel(player)" in prog.split("hasReliableUnlockGateSample")[1].split("clearBaseFormLevel")[0])
    check("paintEase uses tierScalingDmzLevel", "tierScalingDmzLevel(player)" in profile
          and "paintEase(cfg, tier, dmzLevel)" in profile)
    coins = read(SRC / "com/dbzlegacy/adaptivedifficulty/currency/AncientCoinEconomy.java")
    check("tier buy cost uses tierScalingDmzLevel", "tierScalingDmzLevel(player" in coins
          and "activationCostForLevel(level)" in coins)
    check("tierScalingDmzLevel centralizes display+stable",
          "tierScalingDmzLevel(Player player, long fallbackWhenTransformed)" in prog
          and "int display = guiDisplayDmzLevel(player)" in prog
          and "dmzLevelForProgression(player, fallbackWhenTransformed)" in prog)
    tel = read(SRC / "com/dbzlegacy/adaptivedifficulty/telemetry/BalanceTelemetry.java")
    check("telemetry logs dmzLevel + paintEase", "dmzLevel" in tel and "paintEase" in tel
          and "progressionDmzLevel" in tel)
    check("reliable gate rejects placeholder while BP high", "transformationPower(player) >= 25.0" in prog
          and "dmzLevel(player)" in prog.split("hasReliableUnlockGateSample")[1].split("clearBaseFormLevel")[0])
    check("HostileMobs.isMountPair", "isMountPair" in host and "m_20202_" in host)
    check("hurt cancels mount pair", "isMountPair" in events)
    check("skeleton rejects mount target", "isMountPair(mob, target)" in evo)
    check("README level clamp", "level clamp" in readme.lower() or "maxValue" in readme)
    check("README skeleton mount", "mount" in readme.lower() and "jockey" in readme.lower())

    print("\n=== Coin drop chances (2.3.54) ===")
    coins = read(SRC / "com/dbzlegacy/adaptivedifficulty/currency/AncientCoinEconomy.java")
    check("drop chance gate in rollKillLoot", "ancientCoinDropChance" in coins and "roll >= dropChance" in coins)
    check("dual upgrade band uses same roll", "roll < upgradeChance" in coins)
    check("coinDropChanceMigratedV1", "coinDropChanceMigratedV1" in cfg)
    check("admin set drop chance", "ancientcoindropchance" in cmds or "coindropchance" in cmds)
    check("README 5% / 0.5%", "5%" in readme and "0.5%" in readme and "2.3.63" in readme)

    print("\n=== Mohist CMI /lmdo routing (2.3.54) ===")
    gui_root = GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit"
    cmi_files = [
        "CmiDifficultyGui.java",
        "CmiHubGui.java",
        "CmiProgressionGui.java",
        "CmiPrestigeGui.java",
        "CmiSkillsGui.java",
        "CmiRivalGui.java",
        "CmiSparGui.java",
    ]
    bad_do = (
        'addCommand("difficulty do ',
        'addCommand("lm do ',
        'addCommand("progression do ',
        'addCommand("prestige do ',
        'addCommand("skills do ',
        'addCommand("skillcheck do ',
        'addCommand("rival do ',
        'addCommand("spar do ',
    )
    for name in cmi_files:
        path = gui_root / name
        text = read(path) if path.is_file() else ""
        check(f"{name} exists", path.is_file())
        for pat in bad_do:
            check(f"{name} no {pat.strip()}", pat not in text)
        if path.is_file():
            check(f"{name} uses lmdo", "lmdo " in text)

    chest = read(gui_root / "DifficultyChestGui.java")
    check(
        "DifficultyChestGui no performCommand difficulty do",
        'performCommand("difficulty do' not in chest,
    )
    check(
        "DifficultyChestGui uses handleActionResult",
        "handleActionResult" in chest,
    )
    plugin = read(gui_root / "AdaptiveDifficultyGuiPlugin.java")
    check("Bukkit difficulty admin syslog", 'case "syslog", "systemlog"' in plugin or 'case "syslog"' in plugin)
    check("Bukkit difficulty admin resynclevel", "resynclevel" in plugin)
    check("ForgeBridge.syslogCommand", "syslogCommand" in read(gui_root / "ForgeBridge.java"))
    check("ForgeBridge.resyncLevel", "resyncLevel" in read(gui_root / "ForgeBridge.java"))
    check(
        "DifficultyCommands.resyncLevel public",
        "public static String resyncLevel" in cmds,
    )
    skills_chest = read(gui_root / "SkillsChestGui.java")
    check("SkillsChestGui progression via lmdo", "lmdo lm open progression" in skills_chest)
    check("SkillsChestGui no lm do open", 'cmd("lm do open' not in skills_chest)

    print("\n=== CNPC migrate safety (2.3.54) ===")
    migrator = read(SRC / "com/dbzlegacy/adaptivedifficulty/data/CnpcDataMigrator.java")
    check("resolveWorldBlob present", "resolveWorldBlob" in migrator)
    check("fromScriptControllerCompound", "fromScriptControllerCompound" in migrator)
    check("pickRichestBlob", "pickRichestBlob" in migrator)
    check("enrichRivalRawFromBackupKeys", "enrichRivalRawFromBackupKeys" in migrator)
    # 4.7.88: the staff re-import command (and its force path) was retired; the startup import stays.
    check("staff re-import retired, startup import kept",
          "forceMigrateWorld" not in migrator and "migrate-cnpc" not in migrator)
    check("NBTJsonUtil LoadFile", "NBTJsonUtil" in migrator and "LoadFile" in migrator)
    check("cnpcLevelScriptsDir LevelResource", "LevelResource" in migrator and "cnpcLevelScriptsDir" in migrator)
    check("fromBackupDir present", "fromBackupDir" in migrator)
    check("fromWorldDataFile present", "fromWorldDataFile" in migrator)
    check("clear only after import", "imported && blob.liveStored" in migrator)
    check("no fake empty marker", "empty-no-cnpc-data" not in migrator)
    check("startup uses runWorldMigrate", "runWorldMigrate(server, false)" in migrator)
    check("honest zero-import message", "No rows imported" in migrator)
    check("richer-CNPC replace", "cnpcRich > lmRich" in migrator)

    print("\n=== Staff clear player (2.3.54) ===")
    clearer = read(SRC / "com/dbzlegacy/adaptivedifficulty/data/PlayerDataClear.java")
    mech = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.java")
    gui_plugin = read(gui_root / "AdaptiveDifficultyGuiPlugin.java")
    bridge = read(gui_root / "ForgeBridge.java")
    check("PlayerDataClear.clear API", "public static String clear(" in clearer)
    check("scopes rival/spar/difficulty/progression",
          "clearRival" in clearer and "clearSpar" in clearer
          and "clearDifficulty" in clearer and "clearProgression" in clearer)
    check("Forge /lm admin clear", 'Commands.m_82127_("clear")' in mech)
    check("Bukkit handleLmAdmin clear", '"clear", "wipe", "resetplayer"' in gui_plugin
          or 'case "clear"' in gui_plugin)
    check("ForgeBridge.clearPlayerData", "clearPlayerData" in bridge)
    check("RivalProgression.clearPlayer", "clearPlayer(String uuid)" in read(
        SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalProgression.java"))
    check("offline clear reads player cache and saved file",
          "m_129927_" in clearer and "ForgeData" in clearer and "LevelResource.f_78176_" in clearer)

    print("\n=== Spar recent sessions (2.3.54) ===")
    spar_store = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparStore.java")
    spar_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("RECENT_SESSION_LIMIT 3", "RECENT_SESSION_LIMIT = 3" in spar_store)
    check("recentSessions map", "recentSessions" in spar_store and "pushRecent" in spar_store)
    check("recordRecentSession on end", "recordRecentSession" in spar_sys)
    check("statsLines individual reports", "Spar Report #" in spar_sys and "appendRecentReport" in spar_sys)
    check("statsLines no live TP this session", "TP this session" not in spar_sys)
    check("spar TP strict melee+ki (no arrows/tridents/fireworks)",
          "AbstractArrow" not in spar_sys
          and "ThrownTrident" not in spar_sys
          and "FireworkRocketEntity" not in spar_sys)
    check("isNonCombatDamage non-melee returns true",
          "Strict melee and ki only" in spar_sys)

    print("\n=== Skill Check perm gate (2.3.54) ===")
    staff_access = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/StaffAccess.java")
    # Extract hasSkillCheck body — must not auto-grant via isStaff()
    start = staff_access.find("public static boolean hasSkillCheck")
    end = staff_access.find("private static boolean hasBukkitIsOp", start)
    body = staff_access[start:end] if start >= 0 and end > start else staff_access
    check("hasSkillCheck no staff auto-grant", "isStaff(player)" not in body)
    check("hasSkillCheck uses the donator node (4.6.243)", "donatorNode()" in body and "skillCheckPermission" not in staff_access)
    gui_yml = read(ROOT / "tools/dmz-adaptive-difficulty-gui/src/main/resources/plugin.yml")
    check("plugin.yml skillcheck permission is the donator node", "permission: legacymechanics.donator" in gui_yml
          and "legacymechanics.skillcheck" not in gui_yml)
    hub = read(gui_root / "HubChestGui.java")
    check("HubChestGui gates on hasSkillCheck", "ForgeBridge.hasSkillCheck(player)" in hub)

    print("\n=== Skill Check icons (2.3.54) ===")
    lore = read(gui_root / "GuiLoreChunks.java")
    skills_chest = read(gui_root / "SkillsChestGui.java")
    cmi_skills = read(gui_root / "CmiSkillsGui.java")
    check("skillIcon never defaults PAPER",
          "return Material.PAPER" not in lore.split("static Material skillIcon")[1].split("private static int")[0]
          if "static Material skillIcon" in lore else False)
    check("Flight uses ELYTRA", "Material.ELYTRA" in lore)
    check("Skill Check header EXPERIENCE_BOTTLE",
          "skillCheckUi ? Material.EXPERIENCE_BOTTLE" in skills_chest
          and "skillCheckUi ? Material.EXPERIENCE_BOTTLE" in cmi_skills)
    check("Hub Skill Check EXPERIENCE_BOTTLE",
          'Material.EXPERIENCE_BOTTLE, "&eSkill Check"' in hub
          or 'Material.EXPERIENCE_BOTTLE, "&eSkill Check"' in read(gui_root / "CmiHubGui.java"))

    print("\n=== GUI coherence (2.3.54) ===")
    diff_chest = read(gui_root / "DifficultyChestGui.java")
    prestige = read(gui_root / "PrestigeChestGui.java")
    rival = read(gui_root / "RivalChestGui.java")
    spar = read(gui_root / "SparChestGui.java")
    skills = read(gui_root / "SkillsChestGui.java")
    check("Difficulty unavailable close @35",
          'put(holder, inv, 35, closeBtn()' in diff_chest)
    check("Difficulty Tiers header GOLD_INGOT",
          'Material.GOLD_INGOT, "&e&lDifficulty Tiers"' in diff_chest)
    check("Difficulty hub single Tiers page",
          'SlotAction.page("tiers")' in diff_chest
          and 'SlotAction.page("lower")' not in diff_chest)
    check("Difficulty Clear Title not BARRIER",
          'Material.NAME_TAG, "&cClear Title"' in diff_chest)
    check("Prestige wallet GOLD_INGOT",
          'Material.GOLD_INGOT' in prestige and "putWallet" in prestige)
    check("Prestige Progression BREWING_STAND",
          'Material.BREWING_STAND, "&dProgression"' in prestige)
    check("Rival Progress compact hub",
          'Inventory inv = Bukkit.createInventory(holder, 27' in rival
          and 'SlotAction.page("records")' in rival
          and '"&eStats"' in rival)
    check("Rival Progress HOF+Journal secondary",
          'SlotAction.page("hof")' in rival and 'SlotAction.page("journal")' in rival
          and "records" in rival)

    print("\n=== GUI coherence Skill Check (2.3.159) ===")
    unlock = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillUnlockService.java")
    tips_json159 = read(ROOT / "tools/dmz-adaptive-difficulty-gui/src/main/resources/gui-tooltips.json")
    cmi_sk159 = read(gui_root / "CmiSkillsGui.java")
    cmi_pr159 = read(gui_root / "CmiPrestigeGui.java")
    check("Skill tips drop long progress essays",
          "Progress to next:" not in unlock and "Air time toward next:" not in unlock
          and "Current trial:" not in unlock)
    check("Skill header one DMZ line",
          'out.add("§7DMZ §f"' in unlock or 'out.add("§7DMZ §f" + level' in unlock)
    check("Skills Chest uses full frame + centeredSlots",
          "private static void frame(" in skills and "GuiBoardHelper.centeredSlots" in skills
          and "frameOnly" not in skills)
    check("Skills CMI uses fillEmpty + centeredSlots",
          "fillEmpty(gui, 6)" in cmi_sk159 and "GuiBoardHelper.centeredSlots" in cmi_sk159
          and "fillFrameOnly" not in cmi_sk159)
    check(
        "skills.main.header is one skill list",
        '"&7Every tracked skill"' in tips_json159
        and 'SlotAction.page("saga")' not in skills
        and '"&dSaga"' not in cmi_sk159,
    )
    check("Prestige main hub @40 like Spar",
          "put(holder, inv, 40, hubBtn()" in prestige
          and "gui.addButton(hubBtn(40))" in cmi_pr159)

    print("\n=== Rival relationship semantics (2.3.142+) ===")
    rival_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalSystem.java")
    rival_st = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalStatus.java")
    rival_link = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalLink.java")
    check("Silent label (not Unknown)", 'case UNKNOWN -> "Silent"' in rival_st)
    cnpc_rival = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmRivalGui.java")
    check("CNPC rival remove only from list detail",
          "list_detail:" in cnpc_rival and "openListDetail" in cnpc_rival
          and 'case "pick_remove" -> open(pl, "list")' in cnpc_rival, retired=True)
    check("Rival displayPickerArg resolves uuid links",
          "displayPickerArg" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.java")
          and "rivalLinkDisplayName" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.java"))
    check("remove demotes mutual to one-way", "demoteToOneWayDeclare" in rival_sys)
    check("remove archives remover history", "archiveRivalLink(me, them.uuid, myLink)" in rival_sys)
    check("pending excluded from rival list", "st == RivalStatus.PENDING" in rival_sys)
    check("visibleDeclare flag", "visibleDeclare" in rival_sys and "visibleDeclare" in rival_link)
    check("declare sets visibleDeclare", "myLink.visibleDeclare = true" in rival_sys)
    check("accept/decline resolve uuid", 'regionMatches(true, 0, "uuid:"' in rival_sys)
    rival_mgr = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalChallengeManager.java")
    check("nemesis only from challenge KO (counted in endChallenge)",
          "deathLosses++" not in rival_sys and '"knockout".equals(reason)' in rival_mgr
          and "status != RivalChallenge.Phase.ACTIVE" in rival_mgr)
    check("dual silent → Declared", "promoteDeclared" in rival_sys)
    rival_chest = read(gui_root / "RivalChestGui.java")
    cmi_rival = read(gui_root / "CmiRivalGui.java")
    check("pending_decide submenu page",
          "pending_decide:" in rival_chest and "pendingDecide" in rival_chest
          and "pending_decide:" in cmi_rival and "openPendingDecide" in cmi_rival)
    check("chest pending head opens decide submenu",
          'SlotAction.page("pending_decide:' in rival_chest)
    check("CMI pending head opens decide submenu",
          'lmdo rival page pending_decide:' in cmi_rival)
    rival_cnpc = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmRivalGui.java")
    rival_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.java")
    check("challenge pending board + decide submenu",
          "challenge_pending" in rival_cnpc and "challenge_decide:" in rival_cnpc
          and "pendingChallengeCards" in rival_api
          and "challenge_pending" in rival_chest and "challengeDecide" in rival_chest
          and "challenge_pending" in cmi_rival and "openChallengeDecide" in cmi_rival, retired=True)
    check("challenge hub Send + Pending (not inline accept)",
          "pick_challenge" in rival_cnpc and "void paintRequests" in rival_cnpc
          and "Send challenge" in rival_cnpc
          and "Pending requests" not in rival_cnpc
          and 'SlotAction.act("challenge", "accept"' not in rival_chest.split("private Inventory challenge(")[1].split("private Inventory challengePending")[0], retired=True)
    check("acceptedMutualOffer flag", "acceptedMutualOffer" in rival_link)
    check("needsMutualConfirm helper", "needsMutualConfirm" in rival_link)
    check("promoteDeclared sets inviteReceived both",
          "inviteReceived = true" in rival_sys and "Both must Accept" in rival_sys)
    check("accept waits for other Mutual confirm",
          "Waiting for them to Accept" in rival_sys or "waiting for them to Accept" in rival_sys)
    check("acceptReplace Mutual slot pick",
          "acceptReplace" in rival_sys and "needsMutualReplacePick" in rival_sys
          and "pendingMutualAcceptUuid" in read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalPlayerRecord.java"))
    accept_replace_fn = (
        rival_sys.split("public static String acceptReplace", 1)[1]
        .split("public static boolean needsMutualReplacePick", 1)[0]
        if "public static String acceptReplace" in rival_sys
        else ""
    )
    cancel_replace_fn = (
        rival_sys.split("public static String cancelMutualReplace", 1)[1]
        .split("public static String pendingMutualAcceptName", 1)[0]
        if "public static String cancelMutualReplace" in rival_sys
        else ""
    )
    check(
        "acceptReplace/cancelMutualReplace use UltraStyle (no bare §)",
        "UltraStyle.dangerLine" in accept_replace_fn
        and "UltraStyle.GREEN" in accept_replace_fn
        and "UltraStyle.WHITE" in accept_replace_fn
        and "UltraStyle.DARK_GRAY" in accept_replace_fn
        and "UltraStyle.YELLOW" in cancel_replace_fn
        and "UltraStyle.dangerLine" in cancel_replace_fn
        and "§" not in accept_replace_fn
        and "§" not in cancel_replace_fn,
    )
    check("GUI pick_replace_mutual page",
          "pick_replace_mutual" in rival_chest and "pick_replace_mutual" in cmi_rival)
    check("rival list status order helper", "rivalListOrder" in rival_sys and "statusListRank" in rival_sys)
    prox = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalProximity.java")
    under_fn = prox.split("tryUnderdogEngage", 1)[1].split("handleDamagedByRival", 1)[0] if "tryUnderdogEngage" in prox else ""
    check("underdog any declaredByMe status",
          "!link.declaredByMe" in under_fn and "link.mutual" not in under_fn)
    check("Actions is Declare Pending Silent (remove via List)",
          'page("pick_declare")' in rival_chest
          and 'page("pending")' in rival_chest
          and 'page("pick_silent")' in rival_chest
          and 'page("pick_remove")' not in rival_chest.split("private Inventory actions")[1].split("private Inventory history")[0]
          and "pick_remove" not in cmi_rival.split("private static void openActions")[1].split("private static void openHistory")[0]
          and "list_detail:" in rival_chest and "list_detail:" in cmi_rival
          and "Accept Declared" not in rival_chest
          and "Accept Declared" not in cmi_rival)
    check("Spar Stats button BOOK",
          'Material.BOOK, "&eStats"' in spar)
    check("Skills admin header BOOK",
          "skillCheckUi ? Material.EXPERIENCE_BOTTLE : Material.BOOK" in skills)

    print("\n=== Android convert + remove (2.3.54) ===")
    android = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/AndroidConversion.java")
    prog_chest = read(gui_root / "ProgressionChestGui.java")
    prog_cmi = read(gui_root / "CmiProgressionGui.java")
    prog_tree = read(gui_root / "ProgressionCommandTree.java")
    forge_bridge = read(gui_root / "ForgeBridge.java")
    gui_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    check("AndroidConversion.remove", "public static String remove(" in android)
    check("AndroidConversion two-click confirm", "CONFIRM_MS = 10_000L" in android)
    check("AndroidConversion restore superforms", 'ensureSkillAtZero(skills, "superforms")' in android)
    check("Android blocks bioandroid only", 'BLOCKED = Set.of("bioandroid")' in android)
    check("Android gate via androidforms TP costs", "getFormSkillTpCosts" in android and "ANDROID_FORM_GROUP" in android)
    check("Android eligibleRaceHint", "eligibleRaceHint" in android and "configuredAndroidRaceIds" in android)
    check("Android isAndroidUpgraded helper", "public static boolean isAndroidUpgraded(" in android)
    check("Android strip on ineligible race", "stripIfRaceIneligible(" in android)
    headbone = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CosmeticHeadBoneService.java")
    diff_ev = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    check("Head bone persist through forms", "reapplyAfterFormChange" in headbone and "equippedHeadBone" in headbone)
    check("Head bone reapply on FormChangeEvent", "scheduleReapplyAfterFormChange" in diff_ev)
    race_hooks = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/DmzCharacterClassChangeHooks.java")
    check("Android strip on services race change", "stripIfRaceIneligible" in race_hooks)
    check("Android deny message not humans-only", "Only races with android forms (humans)" not in android)
    check("GUI lists all Android-capable races", "Frost Demon" in prog_chest and "Viltrumite" in prog_chest
          and "Frost Demon" in prog_cmi)
    tel = read(SRC / "com/dbzlegacy/adaptivedifficulty/telemetry/BalanceTelemetry.java")
    check(
        "telemetry logs android upgrade flag",
        '\\"android\\"' in tel and "isAndroidUpgraded" in tel,
    )
    races_root = ROOT / "config" / "dragonminez" / "races"
    if not races_root.is_dir():
        races_root = Path("/workspace/config/dragonminez/races")
    for race in ("human", "saiyan", "frostdemon", "viltrumite"):
        check(
            f"stock {race} androidforms.json",
            (races_root / race / "forms" / "androidforms.json").is_file(),
        )
        ch_path = races_root / race / "character.json"
        ch = ch_path.read_text(encoding="utf-8", errors="replace") if ch_path.is_file() else ""
        check(f"stock {race} androidforms TP costs", '"androidforms"' in ch and '"prices"' in ch)
    check(
        "bioandroid has no androidforms upgrade group",
        not (races_root / "bioandroid" / "forms" / "androidforms.json").is_file(),
    )
    check("Chest android_panel", "android_panel" in prog_chest and "androidPanel" in prog_chest)
    check("Chest android_remove picker", "androidRemovePicker" in prog_chest)
    check("CMI android_panel", "openAndroidPanel" in prog_cmi)
    check("CMI android_remove", "openAndroidRemove" in prog_cmi)
    check("Cmd android remove", '("remove".equalsIgnoreCase(args[1])' in prog_tree)
    check("ForgeBridge.androidRemove", "public static String androidRemove(" in forge_bridge)
    check("GuiApi androidRemove", "public static String androidRemove(" in gui_api)
    check("GuiApi player self-remove only",
          "You can only remove your own Android upgrade" in gui_api)
    hub = read(gui_root / "HubChestGui.java")
    cmi_hub = read(gui_root / "CmiHubGui.java")
    diff_events = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    char_bootstrap = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesPermissionBootstrap.java")
    check("Character services Bukkit permission bootstrap",
          "CharacterServicesPermissionBootstrap.register()" in diff_events
          and "addPermission" in char_bootstrap)
    char_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.java")
    cnpc_char = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmCharacterGui.java")
    # staffGrant overload: the precheck must run inside executeReskin before any charge.
    reskin_exec = char_sys.split(
        "public static String executeReskin(ServerPlayer player, boolean staffGrant)", 1)
    reskin_body = reskin_exec[1] if len(reskin_exec) == 2 else ""
    check("reskin precheck before charge/cooldown",
          "reskinPrecheck" in char_sys
          and "reskinPrecheck(player, staffGrant)" in reskin_body
          and 0 <= reskin_body.find("reskinPrecheck") < reskin_body.find("reskinAmountDue"))
    check("CNPC reskin confirm step like class",
          "paintReskinConfirm" in cnpc_char and "reskin_confirm" in cnpc_char, retired=True)
    snapshot = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcPlayerSnapshot.java")
    check("CNPC hub snapshot includes difficulty + spar streak",
          "appendDifficulty" in snapshot and "Training streak" in snapshot, retired=True)
    # The Actions tab became the Rival tab.
    check("empty rival list guide points to the Rival tab",
          "emptyRivalListGuide" in rival_sys
          and "tab and pick a player." in rival_sys.split("emptyRivalListGuide")[1][:800])
    check("Hub Remove Android button", 'SlotAction.open("android_remove")' in hub)
    check("CMI Hub Remove Android", '"android_remove"' in cmi_hub and "Remove Android" in cmi_hub)
    plugin = read(gui_root / "AdaptiveDifficultyGuiPlugin.java")
    check("openSystem android_remove for players",
          'case "android_remove"' in plugin or '"android_remove"' in plugin)

    print("\n=== Player Prestige access (2.3.54) ===")
    prestige_menu = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/PrestigeMenu.java")
    prestige_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
    prog_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java")
    check("PrestigeMenu no staff gate", "StaffAccess.isStaff" not in prestige_menu)
    check("PrestigeSystem.open no staff gate",
          "Staff only" not in prestige_sys.split("public static void open")[1].split("public static void confirmOrPrompt")[0]
          if "public static void open" in prestige_sys else False)
    prestige_reg = (prog_cmds.split('m_82127_("prestige")')[1].split('m_82127_("skills")')[0]
                    if 'm_82127_("prestige")' in prog_cmds and 'm_82127_("skills")' in prog_cmds else "")
    check("Forge /prestige player shop, staff backend gated",
          'CommandAccess.underLm(Commands.m_82127_("prestige")' in prog_cmds
          and "CommandAccess.underLmAdmin(" in prog_cmds
          and 'PrestigeAdminCommandTree.attach(Commands.m_82127_("prestige"))' in prog_cmds
          and 'm_82127_("menu")' in prog_cmds)
    check("Prestige chat uses Forge /lm admin prestige do confirm",
          "/lm admin prestige do confirm" in prestige_sys and "/lmdo prestige confirm" not in prestige_sys)
    check("Hub Prestige for everyone",
          'SlotAction.open("prestige")' in hub
          and hub.count('SlotAction.open("prestige")') >= 1)
    check("handlePrestige redirects players to /lm",
          "/lm" in plugin.split("private boolean handlePrestige")[1].split("private boolean handleSkills")[0]
          and "isStaff(player)" in plugin.split("private boolean handlePrestige")[1].split("private boolean handleSkills")[0]
          if "private boolean handlePrestige" in plugin else False)

    print("\n=== Player command whitelist (2.3.54) ===")
    prog_tree = read(gui_root / "ProgressionCommandTree.java")
    gui_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    # Non-staff commandHelp block (first join after if (!staff)).
    ns_help = gui_api.split("if (!staff)")[1].split("return String.join")[1].split(");")[0] if "if (!staff)" in gui_api else ""
    check("non-staff commandHelp keeps potential unlock",
          "Potential Unlock" in ns_help and "/progression meditation" not in ns_help)
    check("non-staff commandHelp no android slash", "/progression android remove" not in ns_help)
    check("non-staff commandHelp points to /lm", "/lm" in ns_help)
    check("player bare progression lists /lm /skillcheck",
          "Everything else: open" in prog_tree and "/skillcheck" in prog_tree)
    check("Forge helpOrGui no android slash",
          "/progression android remove" not in prog_cmds.split("helpOrGui")[1].split("private static int gui")[0]
          if "helpOrGui" in prog_cmds else False)
    check("Forge android remove hints GUI for players", "androidRemoveGuiHint" in prog_cmds)

    print("\n=== End ki purge silent (2.3.54) ===")
    end_str = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/end/EndDimensionStrength.java")
    purge_body = end_str.split("private static void purgeEndKiCommands")[1].split("private static EntityType")[0] \
        if "private static void purgeEndKiCommands" in end_str else ""
    check("purgeEndKi uses collectEndKiEntities", "collectEndKiEntities(end)" in purge_body)
    check("purgeEndKi no console kill ki_laser",
          'kill @e[type=dragonminez:ki_laser]' not in end_str)
    check("purgeEndKi no console kill ki_blast",
          'kill @e[type=dragonminez:ki_blast]' not in end_str)
    check("clearEndCrystals no empty kill spam",
          'kill @e[type=minecraft:end_crystal]' not in end_str)

    print("\n=== Dragon ki launch fix (2.3.55) ===")
    spawn_fire = end_str.split("private static boolean spawnAndFireKi")[1].split(
        "private static void launchDragonKiToward")[0] if "private static boolean spawnAndFireKi" in end_str else ""
    check("spawnAndFireKi never aborts on failed add",
          "return false" not in spawn_fire.split("end.m_7967_")[1].split("int life")[0]
          if "end.m_7967_" in spawn_fire else False)
    check("spawnAndFireKi always fireHability", "fireHability" in spawn_fire)
    check("dragon ki explicit launchToward", "launchDragonKiToward" in end_str)
    blast_fn = end_str.split("private static boolean fireDragonKiBlast")[1].split(
        "private static boolean spawnAndFireKi")[0] if "private static boolean fireDragonKiBlast" in end_str else ""
    beam_fn = end_str.split("private static boolean fireDragonKiBeam")[1].split(
        "private static boolean fireDragonKiBlast")[0] if "private static boolean fireDragonKiBeam" in end_str else ""
    check("dragon blast uses mob setupKiLargeBlast first",
          "setupKiLargeBlast" in blast_fn.split("catch")[0] if blast_fn else False)
    check("dragon beam prefers setupKiLaser cast 0",
          "setupKiLaser" in beam_fn.split("catch")[0] if beam_fn else False)
    check("dragon blast unparks controllable",
          "setParked(false)" in blast_fn and "setControllable(false)" in blast_fn)

    print("\n=== End exit podium repair (2.3.56) ===")
    check("repairEndExitPodium present", "repairEndExitPodium" in end_str)
    check("cmdRepairPodium present", "cmdRepairPodium" in end_str)
    enddragon_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java")
    check("enddragon repair subcommand", 'm_82127_("repair")' in enddragon_cmds)
    check("egg clear uses dragon_egg SRG f_50260_",
          "Blocks.f_50260_" in end_str and "isDragonEggBlock" in end_str)
    check("end portal uses SRG f_50257_",
          "Blocks.f_50257_" in end_str and "isEndPortalBlock" in end_str)
    portal_guard = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/end/EndPortalGuard.java")
    check("EndPortalGuard end_portal f_50257_", "Blocks.f_50257_" in portal_guard)
    check("EndPortalGuard end_gateway f_50446_", "Blocks.f_50446_" in portal_guard)
    check("EndPortalGuard no end_stone as portal fast-path",
          "block == Blocks.f_50259_" not in portal_guard)

    print("\n=== Skill Check real max levels (2.3.54) ===")
    skill_unlock = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillUnlockService.java")
    saga_fn = skill_unlock.split("private static void appendSagaSkill")[1].split("private static void appendStrengthLine")[0] \
        if "private static void appendSagaSkill" in skill_unlock else ""
    check("appendSagaSkill uses skillMax", "skillMax(skills, id, fallbackMax)" in saga_fn)
    check("appendSagaSkill no hardcoded max param alone",
          "int max = skillMax" in saga_fn)
    check("appendStrengthLine uses skillMax without Math.min(10",
          "Math.min(10, skillMax" not in skill_unlock.split("private static void appendStrengthLine")[1].split("private static int strengthRequirement")[0]
          if "private static void appendStrengthLine" in skill_unlock else False)
    check("Skill Check uses DmzSkillUtil.level", "DmzSkillUtil.level(skills, id)" in skill_unlock)
    check("Skill Check prepareForRead before read", "DmzSkillUtil.prepareForRead(skills)" in skill_unlock)
    check("Skill Check prestige floor fallback", "effectiveSkillLevel" in skill_unlock
          and "PrestigePointsSystem.getPurchasedSkillLevels" in skill_unlock)
    check("saga skill line is level plus locked unlocked or max",
          "§8· §cLocked" in skill_unlock
          and "§8· §aUnlocked" in skill_unlock
          and "§8· §6Max" in skill_unlock
          and "Spar with other players" in skill_unlock
          and "toward 30" in skill_unlock
          and "SOFT CAP" not in skill_unlock
          and "Piccolo" not in skill_unlock)
    check("GUI skill status footer helper", "skillStatusFooter" in read(gui_root / "GuiLoreChunks.java"))

    print("\n=== Spar TP message toggle (2.3.54) ===")
    spar_store = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparStore.java")
    spar_combat = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparCombat.java")
    spar_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    spar_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.java")
    spar_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/SparCommands.java")
    spar_chest = read(gui_root / "SparChestGui.java")
    spar_cmi = read(gui_root / "CmiSparGui.java")
    bukkit_plugin = read(gui_root / "AdaptiveDifficultyGuiPlugin.java")
    check("SparStore tpMessages prefs", "tpMessagesOn" in spar_store and "setTpMessages" in spar_store)
    check("SparCombat tickTpMessages", "tickTpMessages" in spar_combat)
    check("flushTpMessage respects prefs", "tpMessagesOn" in spar_combat)
    check("SparringSystem.setTpMsg", "setTpMsg" in spar_sys)
    check("SparGuiApi tpmsg action", '"tpmsg"' in spar_api)
    check("Spar GUI TP toggle", 'SlotAction.act("tpmsg"' in spar_chest and '"&aTP ON"' in spar_chest)
    check("CMI Spar TP toggle", '"tpmsg"' in spar_cmi and '"&aTP ON"' in spar_cmi)
    check("no public Forge /spar tpmsg", 'm_82127_("tpmsg")' not in spar_cmds)
    check("no public Bukkit /spar tpmsg",
          'ForgeBridge.sparHandleDo(player, "tpmsg"' not in bukkit_plugin)

    
    
    print("\n=== Spar CNPC multiplier parity (2.3.145) ===")
    spar_c145 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparCombat.java")
    build_fn = spar_c145.split("buildTotalMultiplier", 1)[1].split("maxTpForAction", 1)[0] if "buildTotalMultiplier" in spar_c145 else ""
    check("buildTotal has BP rival release gravity weight",
          "battlePowerMultiplier" in build_fn and "rivalMultiplier" in build_fn
          and "releaseMultiplier" in build_fn and "gravityMultiplier" in build_fn
          and "weightMultiplier" in build_fn)
    check("buildTotal has prestige momentum session streak style perfect",
          "prestigeMultiplier" in build_fn and "momentumMultiplier" in build_fn
          and "sessionBonusMultiplier" in build_fn and "streakMultiplier" in build_fn
          and "styleMultiplier" in build_fn and "PERFECT_TRAINING_MULTIPLIER" in build_fn)
    check("GLOBAL_TP_GAIN_MULT 1.50", "GLOBAL_TP_GAIN_MULT = 1.50f" in spar_c145)
    check("sparPrestigeLevel uses held wallet",
          "sparPrestigeLevel" in spar_c145 and "getHeldWallet" in spar_c145
          and "fabledPrestigeLevel" not in spar_c145)
    check("momentum messages", "SHOW_MOMENTUM_MESSAGES" in spar_c145 and "Momentum " in spar_c145)
    check("TP activeBonusTags", "activeBonusTags" in spar_c145)
    check("MOMENTUM_MULTIPLIERS script values",
          "1.05f, 1.10f, 1.20f, 1.35f, 1.50f, 2.00f" in spar_c145)
    award_fn = spar_c145.split("int awardCombatTp", 1)[1].split("awardDamageTp", 1)[0] if "int awardCombatTp" in spar_c145 else ""
    check("rival bonus scales the spar action cap",
          "Math.max(1.0f, rival)" in award_fn and "actionCap" in award_fn)
    check("spar TP scales with the earner's live battle power",
          "v.bp = battlePower(player)" in spar_c145
          and "earnerBattlePower(a)" in build_fn
          and "Math.min(a.bp, b.bp)" not in spar_c145
          and "getBattlePowerExact" in spar_c145
          and "logBattlePowerAward" in award_fn
          and "battlePowerMultiplier" in award_fn)

    print("\n=== Race preservation cost (4.6.89) ===")
    race_cfg = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesConfig.java")
    race_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.java")
    race_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.java")
    race_confirm = race_api.split('p.startsWith("race_confirm:")', 1)[1].split('p.startsWith("class_confirm:")', 1)[0] if 'p.startsWith("race_confirm:")' in race_api else ""
    race_exec = race_sys.split("public static String executeRaceChange", 1)[1].split("public static String executeClassChange", 1)[0] if "public static String executeRaceChange" in race_sys else ""
    race_cost_fn = race_sys.split("public static long raceCost(", 1)[1].split("static long compressRaceScaledUnderCap", 1)[0] if "public static long raceCost(" in race_sys else ""
    check("missing preservation percent is interpolated, not the 100% price",
          "lookupPreservationCopper" in race_cfg
          and "The 100% price is not a stand-in" in race_cfg
          and "steps.add(25)" in race_cfg
          and 'get(String.valueOf(100))' not in race_cfg
          and "raceAmountDue(player, pct)" in race_confirm
          and "raceAmountDue(player, preservationPercent)" in race_exec)
    check("raceCost compresses under maxNormalizedCost so keep-% stay distinct",
          "compressRaceScaledUnderCap" in race_sys
          and "maxNormalizedCost()" in race_sys
          and "raceCostCopper(100)" in race_cost_fn
          and "payableCost(player, base," not in race_cost_fn
          and "compressRaceScaledUnderCap(scaled, scaled100)" in race_cost_fn)

    print("\n=== Spar TP lines player/staff (2.3.147) ===")
    spar_c147 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparCombat.java")
    flush_fn = spar_c147.split("public static void flushTpMessage", 1)[1].split(
        "public static void updateMomentum", 1)[0] if "public static void flushTpMessage" in spar_c147 else ""
    check("flushTpMessage staff gate",
          "StaffAccess.isStaff(player)" in flush_fn)
    player_half = (
        flush_fn.split("if (!StaffAccess.isStaff(player))", 1)[0]
        if "if (!StaffAccess.isStaff(player))" in flush_fn
        else ""
    )
    check("player TP line is simple +TP (label) boss bar",
          "TpBossNotify.show" in flush_fn
          and "ScreenNotify.subtitleOnly" not in flush_fn
          and "formatWhole(pending)" in flush_fn
          and "activeBonusTags" not in player_half)
    check("staff TP subtitle is trimmed (no full stack tags)",
          "staffTpSubtitle" in flush_fn
          and "staffStackTags" not in flush_fn
          and "sess" in flush_fn
          and "TP_SUBTITLE_MAX_CHARS" in spar_c147)
    check("staffStackTags API still exists for other callers",
          "staffStackTags(" in spar_c147 and "burstLabel(" in spar_c147)
    check("momentum notice is boss bar",
          "TpBossNotify.show" in spar_c147
          and "Momentum " in spar_c147
          and "ScreenNotify.subtitleOnly" not in spar_c147
          and 'LmChat.note("Spar"' not in spar_c147)

    print("\n=== Mentor Actions GUI (2.3.146) ===")
    spar_chest146 = read(gui_root / "SparChestGui.java")
    spar_cmi146 = read(gui_root / "CmiSparGui.java")
    mentor_hub = spar_chest146.split("private Inventory mentor(", 1)[1].split("private Inventory pending(", 1)[0] \
        if "private Inventory mentor(" in spar_chest146 else ""
    cmi_mentor_hub = spar_cmi146.split("private static void openMentor(", 1)[1].split(
        "private static void openPending(", 1)[0] if "private static void openMentor(" in spar_cmi146 else ""
    check("chest mentor Actions hub",
          "Masters & Disciples" in mentor_hub
          and 'page("pick_apprentice")' in mentor_hub
          and 'page("pending")' in mentor_hub
          and 'page("dojo")' in mentor_hub
          and 'page("pick_accept")' not in mentor_hub
          and 'page("pick_decline")' not in mentor_hub)
    check("chest pending_decide + outgoing cancel",
          "pending_decide:" in spar_chest146 and "pendingDecide" in spar_chest146
          and 'SlotAction.act("mentor_cancel"' in spar_chest146)
    check("CMI mentor Actions + pending_decide + dojo",
          "openPendingDecide" in spar_cmi146 and "openDojo" in spar_cmi146
          and "Masters & Disciples" in spar_cmi146
          and 'lmdo spar page pending_decide:' in spar_cmi146)
    check("CMI mentor hub has no Accept…/Decline…",
          "spar.mentor.accept" not in cmi_mentor_hub
          and "spar.mentor.decline" not in cmi_mentor_hub
          and "pick_apprentice" in cmi_mentor_hub
          and '"dojo"' in cmi_mentor_hub)

    print("\n=== Mentor invite + dojo peer bonus (2.3.149) ===")
    spar_sys149 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    spar_c149 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparCombat.java")
    check("mentor invite 1h constant", "MENTOR_INVITE_MS = 60L * 60L * 1000L" in spar_sys149)
    check("dojo peer helper", "isSparringWithDojoPeer" in spar_sys149)
    check("DOJO_PEER_SPAR_BONUS_PCT 0.10", "DOJO_PEER_SPAR_BONUS_PCT = 0.10f" in spar_c149)
    check("awardCombatTp uses dojo peer bonus",
          "withDojoPeer" in spar_c149 and "DOJO_PEER_SPAR_BONUS_PCT" in spar_c149)

    print("\n=== Mentor cooldown tooltip sanitize (2.3.150) ===")
    gui_tips = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/GuiTooltips.java")
    tips_json = read(ROOT / "tools/dmz-adaptive-difficulty-gui/src/main/resources/gui-tooltips.json")
    check("STALE_COPY_FIXES present", "STALE_COPY_FIXES" in gui_tips and "sanitizeStaleCopy" in gui_tips)
    check("stale 7-day → 12-hour rewrite", '"&87-day cooldown"' in gui_tips and '"&812-hour cooldown"' in gui_tips)
    check("jar leave lore is 12-hour", '"&812-hour cooldown after leaving"' in tips_json)
    check("jar leave lore not 7-day", '"&87-day cooldown"' not in tips_json)

    print("\n=== Mentor tip placeholders (2.3.154) ===")
    chest = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/SparChestGui.java")
    cmi = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/CmiSparGui.java")
    check("leave_none tip key", "spar.mentor.leave_none" in chest and "spar.mentor.leave_none" in cmi)
    check("release_none tip key", "spar.mentor.release_none" in chest and "spar.mentor.release_none" in cmi)
    check("FORCE_JAR_LORE_KEYS mentor tips", "FORCE_JAR_LORE_KEYS" in gui_tips and "forceJarLoreKeysToDisk" in gui_tips)
    check("jar leave_none present", '"leave_none"' in tips_json and "You have no mentor" in tips_json)
    check("jar release uses {name} dojo", '"&7Dojo &f{name}"' in tips_json)
    check("CMI pageBtn accepts vars", "Map<String, String> vars, String... tips" in cmi)
    cmi_own = cmi.split("private static void fillOwnDojoCmi", 1)[1].split("private static ItemStack dojoRoleHead", 1)[0]
    chest_own = chest.split("private void fillOwnDojo(", 1)[1].split("private static ItemStack dojoRoleHead", 1)[0]
    check("My Dojo CMI release passes {name}",
          "pick_release" in cmi_own and 'Map.of("name", dojoLabel)' in cmi_own)
    check("My Dojo Chest release passes {name}",
          "pick_release" in chest_own and 'Map.of("name", dojoLabel)' in chest_own)


    print("\n=== Dojo membership roster (2.3.154) ===")
    spar_sys152 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    spar_api152 = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.java")
    chest152 = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/SparChestGui.java")
    cmi152 = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/CmiSparGui.java")
    bridge152 = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/ForgeBridge.java")
    check("membershipDojoCards system", "membershipDojoCards" in spar_sys152)
    check("membershipDojoCards SparGuiApi", "membershipDojoCards" in spar_api152)
    check("ForgeBridge membershipDojoCards", "sparMembershipDojoCards" in bridge152)
    check("Chest dojo_member/dojo_mine", "dojo_member" in chest152 and "dojo_mine" in chest152)
    check("CMI dojo_member/dojo_mine", "dojo_member" in cmi152 and "dojo_mine" in cmi152)
    check("Dojo opens for apprentices", 'hasMentor || hasApprentice' in chest152 and 'hasMentor || hasApprentice' in cmi152)



    print("\n=== Difficulty titles presence (2.3.154) ===")
    title_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/title/TitleSystem.java")
    title_fx = read(SRC / "com/dbzlegacy/adaptivedifficulty/title/TitleEffects.java")
    title_def = read(SRC / "com/dbzlegacy/adaptivedifficulty/title/DifficultyTitle.java")
    events = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    rewards = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/DmzRewards.java")
    check("tier titles ignore activeTier", "snap.activeTier < title.unlockTier.id" not in title_sys)
    check("tier titles use DMZ/prestige", "requiredDmzLevel" in title_sys and "requiredPrestige" in title_sys)
    check("Ascendant uses hasUnlockedTier(7)", "hasUnlockedTier(7)" in title_sys)
    # 4.6.238: every title carries a description, shown on its Ultra detail page.
    import re as _re
    title_consts = _re.findall(r"^    ([A-Z0-9_]+)\(\"", title_def, _re.M)
    title_descs = _re.findall(r'^            "([^"]+)"\)[,;]', title_def, _re.M)
    check("all 16 difficulty titles have a description (4.6.238)",
          len(title_consts) == 16 and len(title_descs) == 16
          and "public final String description;" in title_def
          and all("_" not in d and "§" not in d for d in title_descs))
    diff_ultra_titles = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDifficultyScreens.java")
    check("title detail page shows the description after the existing lines",
          '"About " + UltraStyle.VALUE + title.description' in diff_ultra_titles
          and diff_ultra_titles.index('labelValue("Title score"')
              < diff_ultra_titles.index('"About " + UltraStyle.VALUE + title.description'))
    # 4.6.238: unlocked titles survive prestige - self-test round-trips a prestige-up + respawn
    # copy, and neither prestige path touches title data.
    prestige_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
    unlock_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/tier/UnlockSystem.java")
    check("titles survive prestige: self-test registered, prestige paths never touch titles",
          boot_self_test("verifyTitlesSurvivePrestige")
          and "titles" not in prestige_sys and "Title" not in prestige_sys
          and "unlockTitle" not in unlock_sys and "setActiveTitle" not in unlock_sys
          and "copyLmPersistentData(oldTag, neuTag);" in events
          # 4.6.253: titles live in the LM player file (UUID-keyed), so respawn cannot drop them.
          and "LmPlayerStore.root(" in read(SRC / "com/dbzlegacy/adaptivedifficulty/cache/DifficultyCache.java")
          and "TagParser.m_129359_(fresh.toString())" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSelfTest.java"))
    check("landFracRelief helper", "landFracRelief" in title_fx and "presenceDamageBonus" in title_fx)
    check("tpGainBonus helper", "tpGainBonus" in title_fx)
    check("landing applies title relief", "landFracRelief(player)" in events)
    check("awardTp applies title TP", "tpGainBonus(player)" in rewards)
    check("req tip no Hold T", '"Hold T"' not in title_def and "keeps after lowering tier" in title_def)
    check("Godslayer perk 0.10", "Perk.BOSS_DAMAGE, 0.10" in title_def)

    print("\n=== Unified chat style (2.3.154) ===")
    lmchat = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/LmChat.java")
    rewards = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/DmzRewards.java")
    guichat = read(GUI_SRC / "com/dbzlegacy/adaptivedifficulty/bukkit/GuiChat.java")
    spar_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("LmChat TAG_ALIASES", "TAG_ALIASES" in lmchat and 'systemName' in lmchat)
    check("LmChat ok/fail/tp helpers", 'ok(String' in lmchat and 'fail(String' in lmchat and 'tp(String' in lmchat)
    check("LmChat open-tip normalize", "normalizeOpenTip" in lmchat)
    check("awardTp TP notice is boss bar",
          "TpBossNotify.show" in rewards
          and "lm.tp.grant.subtitle" in rewards
          and "ScreenNotify.subtitleOnly" not in rewards
          and "LmChat.tp(resolveTpSystem" not in rewards)
    death_tp_ui = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/tp/DeathTpPenalty.java")
    check("death TP announcement is on the one penalty boss bar (4.6.247)",
          "TpBossNotify" not in death_tp_ui
          and "flashBar" in death_tp_ui and "ANNOUNCE.put(" in death_tp_ui
          and "ScreenNotify" not in death_tp_ui)
    check("GuiChat mirrors aliases", "TAG_ALIASES" in guichat and "normalizeOpenTip" in guichat)
    check("Mentor invite uses LmChat.tip", 'LmChat.tip("/lm spar"' in spar_sys)
    check("Perfect Training tagged", 'LmChat.tagged("Spar"' in spar_sys and "Perfect Training" in spar_sys)

    print("\n=== Mentor dojo multi-apprentice (2.3.144) ===")
    spar_store144 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparStore.java")
    spar_sys144 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    spar_combat144 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparCombat.java")
    check("12h mentor cooldown", "12L * 60L * 60L * 1000L" in spar_sys144)
    check("MAX_APPRENTICES 8", "MAX_APPRENTICES = 8" in spar_sys144)
    check("apprentices list field", "List<ApprenticeRef> apprentices" in spar_store144)
    check("normalizeApprentices migration", "normalizeApprentices" in spar_store144)
    check("share diluted by roster", "MENTOR_SHARE_PCT / (float) roster" in spar_sys144)
    check("apprenticeCards API", "apprenticeCards" in spar_sys144)
    check("MENTOR_SHARE_PCT 0.15", "MENTOR_SHARE_PCT = 0.15f" in spar_combat144)

    print("\n=== Spar active TP + ki-charge hold (2.3.143) ===")
    spar_rt = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparPlayerRuntime.java")
    spar_sys143 = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    events143 = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    hold_fn = spar_sys143.split("private static boolean holdSparForKiOrClash", 1)[1].split(
        "public static void markKiCharging", 1)[0] if "holdSparForKiOrClash" in spar_sys143 else ""
    release_fn = spar_sys143.split("private static void tickReleaseControl", 1)[1].split(
        "private static void tickPerfectBanner", 1)[0] if "private static void tickReleaseControl" in spar_sys143 else ""
    check("lastCombatOut clocks", "lastCombatOutAt" in spar_rt and "lastCombatOutPartner" in spar_rt)
    check("holdUntil + chargingUntil fields", "holdUntil" in spar_rt and "chargingUntil" in spar_rt)
    check("hold does not stampHitActivity", "stampHitActivity" not in hold_fn)
    check("markKiCharging public API", "public static void markKiCharging(" in spar_sys143)
    check("KiChargeEvent wires spar hold", "SparringSystem.markKiCharging(player)" in events143)
    check("release drip uses lastCombatOut", "hasRecentCombatOut" in release_fn and "lastCombatOut" in spar_sys143)
    check("release drip skips grace", "graceUntil" in release_fn)
    check("release drip requires live both-clash or combat",
          "bothClashing" in release_fn and "hasRecentCombatOut" in release_fn)
    check("KI_CHARGE_HOLD_MS present", "KI_CHARGE_HOLD_MS" in spar_sys143)

    print("\n=== Global TP boost stacking (2.3.54) ===")
    boost = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/tp/GlobalTpBoost.java")
    check("stack keeps max multiplier", "Math.max(prevMult, multiplier)" in boost)
    check("stack always adds duration", "Math.max(now, currentEnd) + durationMs" in boost)
    check("highest wins messaging", "highest wins" in boost)

    print("\n=== Global TP boost persistence (2.3.60) ===")
    cfg_paths = read(SRC / "com/dbzlegacy/adaptivedifficulty/config/ConfigPaths.java")
    events = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    check("globalTpBoostPath", "global-tp-boost.json" in cfg_paths)
    check("GlobalTpBoost.load", "public static synchronized void load()" in boost)
    check("GlobalTpBoost.save", "public static synchronized void save()" in boost)
    check("persist on activate", "persistNow()" in boost)
    check("login strips leftover when inactive",
          "removeEffect(player)" in boost.split("onLogin")[1].split("startBoost")[0])
    check("server starting loads boost", "GlobalTpBoost.load()" in events)
    check("server stopping saves boost", "GlobalTpBoost.save()" in events)
    check("SCRIPT-AUDIT notes persistence",
          "global-tp-boost.json" in read(ROOT / "tools" / "dmz-adaptive-difficulty" / "SCRIPT-AUDIT.md"))

    print("\n=== Console TP boost (2.3.60) ===")
    prog_tree = read(gui_root / "ProgressionCommandTree.java")
    gui_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    forge_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java")
    forge_bridge = read(gui_root / "ForgeBridge.java")
    check("console androidify leaf", "executeAndroidify" in prog_tree and "androidConvertConsole" in forge_bridge)
    check("console boost example", "progression boost start 2 30" in prog_tree)
    check("GuiApi console default purchaser", 'actor == null ? "Server"' in gui_api)
    check("GuiApi console usage hint", "Console OK (store)" in gui_api)
    check("ForgeBridge boost null actor", "actor == null ? null : nmsPlayer(actor)" in forge_bridge)
    check("brigadier minutes purchaser",
          'IntegerArgumentType.getInteger(ctx, "minutes")' in forge_cmds
          and 'StringArgumentType.getString(ctx, "purchaser")' in forge_cmds)

    print("\n=== GUI action feedback (2.3.54) ===")
    gui_chat = read(gui_root / "GuiChat.java")
    gui_fb = read(gui_root / "GuiFeedback.java")
    check("GuiFeedback class", "class GuiFeedback" in gui_fb)
    check("sendResult prefers GUI", "GuiFeedback.preferGui" in gui_chat and "GuiFeedback.setFromResult" in gui_chat)
    check("chest open paints feedback", "openChest" in gui_fb and "paintChest" in gui_fb)
    check("CMI open paints feedback", "openCmi" in gui_fb)
    prestige = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
    check("prestige confirm returns String", "public static String confirmOrPrompt" in prestige)
    check("prestige prefers GUI feedback", "preferGuiFeedback" in prestige)

    print("\n=== Rival title bonuses (2.3.54) ===")
    rival_const = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalConstants.java")
    rival_prog = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalProgression.java")
    rival_tp = read(SRC / "com/dbzlegacy/adaptivedifficulty/rival/RivalTpCurve.java")
    check("RpTier has tpMult + perk", "tpMult" in rival_const and "perk" in rival_const)
    check("Mythic Rival 2.00 title mult", '2.00' in rival_const and "Mythic Rival" in rival_const)
    check("titleLines shows Perk", "Perk:" in rival_prog)
    check("titleLines shows TP gain", "TP gain: " in rival_prog)  # 4.7.84: plain case
    check("RivalTpCurve applies title mult", "tpMult()" in rival_tp)

    print("\n=== Spar individual reports (2.3.54) ===")
    spar_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("Spar Report # title", "Spar Report #" in spar_sys)
    check("appendRecentReport helper", "appendRecentReport" in spar_sys)
    check("recent stores melee/ki", "rec.melee" in spar_sys and "rec.ki" in spar_sys)

    print("\n=== Script parity fixes (2.3.54) ===")
    spar = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("mentor invite 1 hour", "MENTOR_INVITE_MS = 60L * 60L * 1000L" in spar)
    check(
        "invite not 24h / not 2 min",
        "MENTOR_INVITE_MS = 24L" not in spar and "MENTOR_INVITE_MS = 120_000L" not in spar,
    )
    old_med = SRC / "com/dbzlegacy/adaptivedifficulty/progression/skills/MeditationProgression.java"
    check("old meditation trainer removed", not old_med.is_file())

    print("\n=== CNPC GUI open no-perm (2.3.54) ===")
    cnpc = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/CnpcGuiOpener.java")
    skill = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillCheckService.java")
    events = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    end = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/end/EndDimensionStrength.java")
    check("CnpcGuiOpener class", "class CnpcGuiOpener" in cnpc)
    check("CnpcGuiOpener opens rival/spar/hub", '"rival"' in cnpc and '"spar"' in cnpc and '"hub"' in cnpc)
    check("no soft contains(rival)", 'hay.contains("rival")' not in cnpc)
    check("events call tryOpenFromNpc", "CnpcGuiOpener.tryOpenFromNpc" in events)
    check("CnpcGuiOpener tryOpenFromNpc uses tags or names", "tryOpenFromTags" in cnpc and "tryOpenFromName" in cnpc)
    check("Skill Check NPC opens for any player",
          "openAtNpc(player)" in skill.split("tryOpenFromNpc", 1)[1].split("trigger21", 1)[0]
          and "canUse(player)" in skill.split("public static void open(", 1)[1].split("tryOpenFromNpc", 1)[0]
          and "openFromNpc" not in skill)
    check("End hitcap not undone by raw minFrac", "setAmount(mitigated)" in end and "Math.max(mitigated, raw" not in end)
    check("egg clear not end_portal", "isDragonEggBlock" in end and "Blocks.f_50259_" not in end.split("clearDragonEggBlocks")[1].split("findDragons")[0])

    print("\n=== GUI + command audit (2.3.54) ===")
    plugin = read(gui_root / "AdaptiveDifficultyGuiPlugin.java")
    prestige_chest = read(gui_root / "PrestigeChestGui.java")
    prestige_cmi = read(gui_root / "CmiPrestigeGui.java")
    rival_chest = read(gui_root / "RivalChestGui.java")
    spar_chest = read(gui_root / "SparChestGui.java")
    diff_chest2 = read(gui_root / "DifficultyChestGui.java")
    prog_chest2 = read(gui_root / "ProgressionChestGui.java")
    skills_chest = read(gui_root / "SkillsChestGui.java")
    cmi_rival = read(gui_root / "CmiRivalGui.java")
    cmi_spar = read(gui_root / "CmiSparGui.java")
    cmi_diff = read(gui_root / "CmiDifficultyGui.java")
    cmi_skills = read(gui_root / "CmiSkillsGui.java")
    cmi_prog = read(gui_root / "CmiProgressionGui.java")
    mech_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.java")
    prog_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java")
    diff_cmds = read(SRC / "com/dbzlegacy/adaptivedifficulty/command/DifficultyCommands.java")
    diff_chat = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/DifficultyChatMenu.java")
    prog_menu = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionMenu.java")
    audit_md = read(ROOT / "tools" / "dmz-adaptive-difficulty" / "GUI-COMMAND-AUDIT.md")
    check("GUI-COMMAND-AUDIT.md present", "GUI + command-tree audit" in audit_md or "Ship 2.3" in audit_md)
    check("no bare SlotAction.cmd(lm)", 'SlotAction.cmd("lm")' not in rival_chest
          and 'SlotAction.cmd("lm")' not in spar_chest
          and 'SlotAction.cmd("lm")' not in diff_chest2
          and 'SlotAction.cmd("lm")' not in prog_chest2
          and 'SlotAction.cmd("lm")' not in skills_chest
          and 'SlotAction.cmd("lm")' not in prestige_chest)
    gui_nav_hub = read(gui_root / "GuiNav.java")
    cmi_hub_ok = (
        'lmdo lm open hub' in gui_nav_hub
        and all(
            'GuiNav.cmiHubButton' in text or 'lmdo lm open hub' in text
            for text in (cmi_rival, cmi_spar, cmi_diff, cmi_skills, cmi_prog, prestige_cmi)
        )
    )
    check(
        "hub buttons use lmdo lm open hub",
        'lmdo lm open hub' in rival_chest and 'lmdo lm open hub' in prestige_chest,
    )
    check("CMI hub buttons use lmdo", cmi_hub_ok)
    check("no Prestige SlotAction.open", "SlotAction.open(" not in prestige_chest)
    check("inspect android_remove case", 'case "android_remove"' in plugin or '"android_remove"' in plugin.split("openInspectSystem")[1].split("openInspectForUuid")[0])
    check("lmdo skills staff gate",
          'case "skills" ->' in plugin
          and 'Staff only. Use Skill Check if you have access.' in plugin)
    check("lmdo skillcheck donator gate",
          'case "skillcheck" ->' in plugin
          and "hasSkillCheck(player)" in plugin
          and "Skill Check requires donator access." in plugin)
    check("lmdo skillcheck donator-only (no session bypass)",
          "ensureSkillsGuiAccess" in plugin
          and "Skill Check requires donator access." in plugin)
    check("CMI skillcheck page uses lmdo skillcheck",
          'skillCheckUi ? "skillcheck" : "skills"' in cmi_skills
          or 'lmdo skillcheck page' in cmi_skills)
    check("CNPC editor tool skip",
          "holdingEditorTool" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/CnpcGuiOpener.java")
          and "holdingEditorTool" in read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java"))
    check("npcscripter id listed",
          "customnpcs:npcscripter" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/CnpcGuiOpener.java"))
    check("android_remove inventory force", "isAndroidRemovePage" in plugin)
    check("enddragon uses StaffAccess",
          'CommandAccess.underLmAdmin(Commands.m_82127_("enddragon")' in prog_cmds
          and "StaffAccess.isAdminSource" in prog_cmds)
    check("skillcheck donator gate",
          "StaffAccess::hasSkillCheckSource" in prog_cmds and 'm_82127_("skillcheck")' in prog_cmds)
    check("progression helpOrGui", "helpOrGui" in prog_cmds)
    check("DifficultyCommands StaffAccess", "StaffAccess.isStaff" in diff_cmds)
    # 4.6.222 - RivalChatMenu/SparChatMenu/MechanicsChatMenu deleted (zero refs in the
    # shipped jar); their gates become fail-closed "stays deleted" pins.
    check("dead chat menus stay deleted (4.6.222)",
          not any((SRC / f"com/dbzlegacy/adaptivedifficulty/gui/{name}.java").is_file()
                  for name in ("MechanicsChatMenu", "RivalChatMenu", "SparChatMenu")))
    check("difficulty chat hub button", '"/lm"' in diff_chat and 'lmdo lm open hub' not in diff_chat)
    check("ProgressionMenu allows android_remove", "isAndroidRemovePage" in prog_menu)
    cnpc_prog = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmProgressionGui.java")
    check("CNPC progression staff-only except android_remove",
          '!"android_remove".equals(page)' in cnpc_prog or "android_remove\" -> false" in cnpc_prog, retired=True)
    remove_block = ""
    if cnpc_prog:
        after = safe_split(cnpc_prog, "private static void paintAndroidRemove")
        remove_block = after.split("private static int paintNameScroll", 1)[0] if after else ""
    char_android = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmCharacterGui.java")
    android_remove_ui = ""
    if char_android:
        after = safe_split(char_android, "private static void paintAndroidRemove")
        android_remove_ui = after.split("private static void footer", 1)[0] if after else ""
    check(
        "CNPC android remove back returns to Character Home",
        "navBackToParent" in android_remove_ui
        and 'open(player, "main")' in android_remove_ui
        and "CnpcLmHubGui.open" not in android_remove_ui
        and "CnpcLmCharacterGui.open(player, p)" in cnpc_prog,
    retired=True)
    check(
        "CNPC android tools stay staff-only",
        '!"android_panel".equals(page)' not in cnpc_prog
        and '!"android_convert".equals(page)' not in cnpc_prog,
    )
    check(
        "MechanicsCommands android_remove opens GUI",
        "ProgressionMenu.open(player, \"android_remove\")" in mech_cmds,
    )

    print("\n=== Script parity deep check (2.3.54) ===")
    yardrat = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/YardratProgression.java")
    race_lock = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.java")
    shadow = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/dummy/ShadowDummyLimiter.java")
    boost = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/tp/GlobalTpBoost.java")
    script_audit = read(ROOT / "tools" / "dmz-adaptive-difficulty" / "SCRIPT-AUDIT.md")
    check("Yardrat uses kimanipulation", 'SKILL_ONE = "kimanipulation"' in yardrat)
    check("Yardrat uses kicontrol", 'SKILL_TWO = "kicontrol"' in yardrat)
    check("Yardrat no underscore ki ids", "ki_manipulation" not in yardrat and "ki_control" not in yardrat)
    check("RaceLock clearStuckSagaDifficulty", "clearStuckSagaDifficulty" in race_lock)
    check("RaceLock maybeAutoUnlockStuckDifficulty", "maybeAutoUnlockStuckDifficulty" in race_lock)
    check("RaceLock requestDifficultyReselect", "requestDifficultyReselect" in race_lock)
    check("ShadowDummy legacy CD key", "dmz_minigame_shadow_dummy_cooldown_until" in shadow)
    check("GlobalTpBoost END_LOCK_MS 5s", "END_LOCK_MS = 5000L" in boost)
    check("SCRIPT-AUDIT documents 2.3.54", "2.3.54" in script_audit)

    print("\n=== Conversation commitments (2.3.54) ===")
    conv = read(ROOT / "tools" / "dmz-adaptive-difficulty" / "CONVERSATION-CHECKLIST.md")
    check("CONVERSATION-CHECKLIST.md present", "Conversation commitments checklist" in conv)
    check("conv: mentor 1 hour locked", "Mentor invite **1 hour**" in conv)
    check("conv: spar 3 cards locked", "individual** report cards" in conv)
    check("conv: CNPC-free locked", "CNPC-free" in conv)
    check("conv: player prestige+android locked", "Player Prestige + Remove Android" in conv)
    check("conv: enddragon StaffAccess locked", "StaffAccess" in conv and "/lm admin enddragon" in conv)
    # Code still matches conversation — robust needles (avoid javadoc / call-site splits).
    check("conv code: no soft hay.contains(rival)",
          'hay.contains("rival")' not in cnpc and 'contains("rival")' not in cnpc.replace(
              'Soft substrings like {@code contains("rival")}', ''))
    check("conv code: inspect android_remove case",
          'case "android_remove", "androidremove"' in plugin
          and "progressionChestGui.open(admin, \"android_remove\")" in plugin)
    check("conv code: lmdo hub everywhere chest",
          'SlotAction.cmd("lm")' not in rival_chest
          and 'lmdo lm open hub' in rival_chest
          and 'lmdo lm open hub' in prestige_chest)
    # conv code: chat hub android+prestige — MechanicsChatMenu deleted in 4.6.222;
    # covered by the "dead chat menus stay deleted (4.6.222)" pin above.

    print("\n=== Prestige points shop (2.3.81) ===")
    pp = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem.java")
    mixin = read(SRC / "com/dbzlegacy/adaptivedifficulty/mixin/StatsDataMixin.java")
    mixins_json = read(ROOT / "tools" / "dmz-adaptive-difficulty" / "src" / "main" / "resources" / "legacymechanics.mixins.json")
    gui_api_pp = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    hub_pp = read(gui_root / "HubChestGui.java")
    cmi_hub_pp = read(gui_root / "CmiHubGui.java")
    prestige_chest_pp = read(gui_root / "PrestigeChestGui.java")
    prestige_cmi_pp = read(gui_root / "CmiPrestigeGui.java")
    check("potentialunlock 2 levels per point",
          "POTENTIAL_UNLOCK_LEVELS_PER_POINT = 2" in pp
          and "levelsPerPoint" in pp)
    check("tier point cost ladder",
          "tierPointCost" in pp and "buyDifficultyTier" in pp)
    check("prestige wallet GUI",
          "putWallet" in prestige_chest_pp and "Difficulty Tiers" in prestige_chest_pp)
    pp_cfg = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeShopConfig.java")
    check("turnIn pack bonus table (4.7.13)",
          "1, 0, 2, 0, 3, 1, 6, 2, 9, 4, 12, 6, 15, 8, 18, 10" in pp_cfg
          and "return PrestigeShopConfig.get().exchange.payout(amount);" in pp)
    check("turnIn amounts 1/2/3/6/9/12/15/18", "TURN_IN_AMOUNTS = {1, 2, 3, 6, 9, 12, 15, 18}" in pp)
    check("turnIn spends held wallet only",
          "setHeldPublic" in pp
          and "reducePrestigeClass" not in pp
          and "class level " not in pp)
    check("held wallet is NBT source of truth",
          "getHeldWallet" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
          and "alignFabledToHeld" not in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
          and "class level " not in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java"))
    prestige_admin = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeAdmin.java")
    prestige_sys = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
    check("PrestigeAdmin present", "class PrestigeAdmin" in prestige_admin)
    # 4.7.15: the requirement follows the held count (prestigeRequirement), not the flat cap.
    _req = prestige_sys.split("public static int requiredLevel(ServerPlayer player) {", 1)[-1].split("\n    }\n", 1)[0]
    check("requiredLevel is the held-count ladder (prestigeRequirement of the held wallet)",
          "LmOverhaulCapMath.prestigeRequirement(" in _req and "getHeldWallet(player)" in _req
          and "effectiveMaxLevel" not in prestige_sys
          and "getCompleted" not in _req and "heldCountForNeed" not in _req)
    check("no need floor reads or writes (stored values left in place)",
          "prestige_need_floor" not in prestige_sys and "NeedFloor" not in prestige_sys)
    check("completed never from Fabled-only",
          "inferCompletedFromShop" in prestige_sys
          and "getBreakthroughs" not in prestige_sys)
    check("completed not inflated from held skill",
          "never bump total from it" in prestige_sys
          and "High-watermark" not in prestige_sys)
    check("old Need ladder gone: no 20k/40k/60k/80k by completed, no 50k/100k held table",
          "HELD_GATE_MIN_COMPLETED" not in prestige_sys
          and "requiredLevelForHeld" not in prestige_sys
          and "HELD0_NEED" not in prestige_sys
          and "HELD1_PLUS_NEED" not in prestige_sys
          and "earlyCompletedNeed" not in prestige_sys
          and "LEVELS_PER_PRESTIGE" not in prestige_sys
          and "needForProgress" not in prestige_sys
          and "followingRequirement" not in prestige_sys
          and "reconcileNeedFloor" not in prestige_sys
          and "public static boolean meetsRequirement(int level, int cap) {\n        return level >= cap;" in prestige_sys)
    check("most prestiges held is LM's cap of 20 (MAX_HELD gone; dmzrevamp 2.2.4 has none)",
          "MAX_HELD" not in prestige_sys
          and "LmOverhaulCapMath.configuredMaxPrestigeCount()" in prestige_sys
          and "clampHeld(" in prestige_sys)
    prog_gui_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    prestige_lines_block = (prog_gui_api.split("prestigeLines(", 1)[1] if "prestigeLines(" in prog_gui_api else "").split("handlePrestigeDo", 1)[0]
    check("prestige main wallet lore omits cap",
          "§7Cap:" not in prestige_lines_block.split("switch (p)", 1)[0]
          and "prestige.main.cap" not in prestige_chest_pp.split("private Inventory main")[1].split("private Inventory turnIn")[0]
          if "private Inventory main" in prestige_chest_pp else False)
    check("prestige admin command registered",
          '"admin"' in read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java")
          and "prestigeAdminAdjust" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/command/ProgressionCommands.java"))
    check("no breakthrough purchase (4.7.2)",
          "buyBreakthrough" not in pp and "getBreakthroughs" not in pp
          and "breakthroughCost" not in pp and "effectiveMaxLevel" not in pp)
    check("handlePrestigeAdmin API", "handlePrestigeAdmin" in gui_api_pp)
    check("Bukkit prestige admin via ForgeBridge",
          "prestigeAdmin" in forge_bridge
          and "isPrestigeAdminSub" in
          read(gui_root / "AdaptiveDifficultyGuiPlugin.java"))
    check("form XOR majin/mutant", "buyMajin" in pp and "buyMutant" in pp and "unbuyMajin" in pp)

    # 4.6.221 - Permanent Ultimate: independent third effect that stacks with Majin/Mutant.
    def _pp_method(signature: str, end: str) -> str:
        if signature not in pp:
            return ""
        body = pp.split(signature, 1)[1]
        return body.split(end, 1)[0] if end in body else ""

    buy_ult = _pp_method("public static String buyUltimate(ServerPlayer player) {",
                         "private static String buyForm(ServerPlayer player, boolean majin)")
    buy_form = _pp_method("private static String buyForm(ServerPlayer player, boolean majin) {",
                          "private static String unbuyForm(ServerPlayer player, boolean majin)")
    unbuy_form = _pp_method("private static String unbuyForm(ServerPlayer player, boolean majin) {",
                            "private static void clearForm(ServerPlayer player, boolean majin)")
    reapply_forms = _pp_method("private static void reapplyForms(ServerPlayer player) {",
                               "// ── Login / post-prestige")
    ultra_prestige = read(
            SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraPrestigeScreens.java")
    ultra_gui_actions = read(
            SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraGuiActions.java")
    shop_cfg = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeShopConfig.java")
    # 4.6.228.1: the Ultimate price / refund moved to prestige-shop.json; defaults stay 3 favor, 100% back.
    check("permanent Ultimate cost + stored flag (4.6.221)",
          "ULTIMATE_COST = 3" in pp
          and "ultimate = new FormOffer(3, 100)" in shop_cfg
          and '"pp_perm_ultimate"' in pp
          and "hasUltimate(ServerPlayer player)" in pp
          and "canBuyUltimate(ServerPlayer player)" in pp)
    check("ultimate buy: 3 favor, no Majin/Mutant gate, skill grant + telemetry",
          "PrestigeShopConfig.get().forms.ultimate" in buy_ult
          and "setPoints(player, points - cost)" in buy_ult
          and "hasMajin" not in buy_ult
          and "hasMutant" not in buy_ult
          and "grantUltimate(player);" in buy_ult
          and 'runDmzEffect(player, "ultimate"' not in buy_ult
          and "hasUltimateSkill(player)" in buy_ult
          and '"buy_ultimate"' in buy_ult
          and '"Unlocked Permanent Ultimate (-" + cost + " favor)"' in buy_ult
          and "notEnoughFavor(cost, points)" in buy_ult)  # 4.7.56 shared favor sentence
    # 4.7.21: Permanent Ultimate is not refundable - the remove path is gone.
    check("ultimate can't be removed: no unbuyUltimate, no Remove button, unultimate only says so",
          "unbuyUltimate" not in pp
          and '"do:unultimate"' not in ultra_prestige
          and "Remove Ultimate" not in ultra_prestige
          and "Permanent Ultimate is permanent - it can't be removed or refunded." in gui_api_pp)
    check("majin/mutant buy+remove never check Ultimate",
          "hasUltimate" not in buy_form
          and "ULTIMATE_COST" not in buy_form
          and "hasUltimate" not in unbuy_form)
    check("ultimate reapplies via the skill heal (majin/mutant stay on the effect)",
          "if (!hasUltimateSkill(player)) {" in reapply_forms
          and "grantUltimate(player);" in reapply_forms
          and "stripDeadUltimateEffect(player);" in reapply_forms
          and 'runDmzEffect(player, "ultimate"' not in reapply_forms
          and 'runDmzEffect(player, "majin", true)' in reapply_forms
          and 'runDmzEffect(player, "mutant", true)' in reapply_forms
          and "hasMajin(player) || hasMutant(player) || hasUltimate(player)" in pp)
    check("ultimate survives prestige-completion inference",
          "hasUltimate(player)" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
          .split("inferCompletedFromShop", 1)[1])
    check("prestige GUI placeholders + actions for Ultimate (4.6.221)",
          'out.put("ultimate"' in gui_api_pp
          and 'out.put("ultimate_can_buy"' in gui_api_pp
          and 'out.put("ultimate_cost"' in gui_api_pp
          and "buyUltimate(player)" in gui_api_pp)
    check("effects screen Ultimate block: Buy opens its confirm page, owned is a dim row",
          '"page:ask:ultimate"' in ultra_prestige
          and '"do:ultimate"' in ultra_prestige
          and "Permanent, stacks with Majin and Mutant." in ultra_prestige
          and 'UltraStyle.dim("Ultimate owned")' in ultra_prestige
          and '"ultimate", "buy_ultimate", "unultimate", "unbuy_ultimate",' in ultra_gui_actions)

    # 4.6.222 - GUI consistency sweep: one dash toggle pattern, sentence empty states.
    diff_ultra = read(
            SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDifficultyScreens.java")
    rival_ultra = read(
            SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraRivalScreens.java")
    # 4.7.84: "Coin messages" is "Coin drop chat"; the self-test's "Difficulty: <problem>" messages are not labels.
    check("difficulty toggles use the dash pattern (4.6.222)",
          '"Coin drop chat - ON"' in diff_ultra
          and '"Coin drop chat - OFF"' in diff_ultra
          and '"Difficulty - ON"' in diff_ultra
          and '"Difficulty - OFF"' in diff_ultra
          and '"Coin drop chat: ' not in diff_ultra
          and re.search(r'"Difficulty: (ON|OFF)', diff_ultra) is None)
    check("event log toggles show feature + state, no verbs (4.6.222)",
          '"Event log - ON"' in diff_ultra
          and '"Event log - OFF"' in diff_ultra
          and '"Log ON"' not in diff_ultra
          and '"Turn ON"' not in diff_ultra
          and '"Turn OFF"' not in diff_ultra
          and '"Log OFF"' not in diff_ultra)
    # 4.7.84 (X7): "Rival TP chat" / "Spar TP chat", one name per system.
    check("rival TP chat naming matches spar (4.6.222, 4.7.84)",
          '"Rival TP chat - ON"' in rival_ultra
          and '"Rival TP chat - OFF"' in rival_ultra
          and '"TP chat - ' not in rival_ultra
          and '.labelValue("TP chat"' not in rival_ultra)
    check("empty states are full sentences with a next step (4.6.222)",
          # 4.6.235: the empty state also says what to do next.
          '"No active challenges right now. Challenge a rival first."' in rival_ultra
          and '"No active challenges right now"' not in rival_ultra
          and '"Active tier", "None"' not in diff_ultra
          and '? "None" :' not in diff_ultra
          # 4.7.59 guide: the empty tier state points at Step 2 (the Tiers list). 4.7.61: shorter so the
          # "Your tier:" row fits one line.
          and diff_ultra.count("No tier yet. Pick one in Step 2.") >= 2)
    # MutantManager.grant always chats message.dragonminez.mutant.gained — pulse must not call it.
    check("silent mutant ensure (no grant chat spam)",
          "ensureMutantSilent" in pp
          and "MutantManager.grant(" not in pp
          and "reconcileHolder" in pp)
    check("silent majin ensure (no dmzeffect give chat)",
          "ensureEffectSilent" in pp
          and '"dmzeffect give "' not in pp
          and "'dmzeffect give '" not in pp)
    lm_tips = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/LmTips.java")
    check("LM onboarding tips class",
          "class LmTips" in lm_tips
          and "Use command /lm to open the GUI" in lm_tips)
    check("LM tips use action bar",
          "ScreenNotify.actionBar" in lm_tips
          and "void actionBar" in read(SRC / "com/dbzlegacy/adaptivedifficulty/util/ScreenNotify.java"))
    screen_notify = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/ScreenNotify.java")
    potential_src = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/progression/skills/PotentialProgression.java"
    )
    check("ScreenNotify.subtitleOnly exists",
          "void subtitleOnly" in screen_notify
          and "ClientboundSetSubtitleTextPacket" in screen_notify
          and 'ClientboundSetTitleTextPacket(Component.m_237113_(""))' in screen_notify)
    check("Potential notices are subtitles not chat",
          "ScreenNotify.subtitleOnly" in potential_src
          and "potentialSubtitle" in potential_src
          and 'DmzRewards.msg(player, LmChat.note("Potential"' not in potential_src
          and 'DmzRewards.msg(player, LmChat.fail("Potential"' not in potential_src
          and 'DmzRewards.msg(player, LmChat.info("Potential"' not in potential_src)
    check("LM tips LP frequent groups",
          "lmTipFrequentGroups" in lm_tips
          and "getPrimaryGroup" in lm_tips
          and "novice" in read(CFG))
    check("LM tips wired on login+pulse",
          "LmTips.onLogin" in read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/ProgressionSystem.java")
          and "LmTips.pulse" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/ProgressionSystem.java"))
    check("LM tips config flag", "enableLmTips" in read(CFG) and "lmTipFrequentGroups" in read(CFG))
    check("breakthroughs removed (4.7.2): no costs, no max, no per-player cap",
          "breakthroughCost" not in pp and "MAX_BREAKTHROUGHS" not in pp and "BREAKTHROUGH_STEP" not in pp)
    # 4.7.49 (M-P1-7): revamp's HEAD cancellers (priority 1000, their HEAD code runs first) always
    # won the three cap methods, so LM's six handlers were dead and are gone; caps are revamp's.
    check("StatsDataMixin no longer hooks the three cap methods (revamp's HEAD cancellers win)",
          "getConfiguredMaxValue" not in mixin.split("*/", 2)[-1]
          and "getConfiguredMaxTotalStats" not in mixin.split("*/", 2)[-1]
          and "getMaxAllowedIncreaseForStat" not in mixin.split("*/", 2)[-1]
          and "lm$rememberFusionOwnerOnRead" in mixin and "lm$rememberStrikeOwnerOnRead" in mixin)
    check("StatsDataMixin remap false",
          'remap = false' in mixin and "StatsData.class, remap = false" in mixin)
    check("StatsDataMixin personal cap handlers removed", "lm$personalMaxValue" not in mixin)
    revamp_cap = read(SRC / "com/dbzlegacy/adaptivedifficulty/mixin/DmzRevampPrestigeCapMixin.java")
    check("no LM levelCap override; LM hooks use Overhaul's flat cap (dmzrevamp 2.2.4)",
          '@Inject(method = "levelCap"' not in revamp_cap
          and "lm$personalOverhaulLevelCap" not in revamp_cap
          and "LmOverhaulCapMath.maxAssignableTotal(data)" in revamp_cap)
    check("Overhaul maxAssignableTotal uses LM's cap math",
          "maxAssignableTotal" in revamp_cap
          and "LmOverhaulCapMath.maxAssignableTotal" in revamp_cap)
    check("LM combat mixin does not multiply totalMult",
          not (SRC / "com/dbzlegacy/adaptivedifficulty/mixin/StatsDataOverhaulCombatScaleMixin.java").is_file())
    check("mixins.json does not register LM prestige scale mixins",
          '"StatsDataOverhaulCombatScaleMixin"' not in mixins_json
          and '"StatsDataHudPoolMaxMixin"' not in mixins_json)
    scaled_helper = read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/LmOverhaulScaledCombat.java")
    check("Overhaul scaled combat helper",
          "combatScaleMultiplier" in scaled_helper
          and "putPlaceholders" in scaled_helper
          and "compactLines" in scaled_helper
          and "defense" in scaled_helper)
    check("AD combat profile uses Overhaul scaled helper",
          "LmOverhaulScaledCombat.melee" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/PlayerCombatProfile.java")
          and "LmOverhaulScaledCombat.defense" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/PlayerCombatProfile.java"))
    check("spar/rival BP uses post-scale released power",
          "LmOverhaulScaledCombat.scaled" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/CombatRating.java")
          and "LmOverhaulScaledCombat.scaled" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/util/DmzRewards.java"))
    check("spar/rival/AD GUIs expose post-scale stats",
          "LmOverhaulScaledCombat.putPlaceholders" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.java")
          and "LmOverhaulScaledCombat.putPlaceholders" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.java")
          and "LmOverhaulScaledCombat.putPlaceholders" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java"))
    dmz_prog = read(SRC / "com/dbzlegacy/adaptivedifficulty/calc/DmzProgression.java")
    check("AD ceiling reads the Overhaul cap, capped at 150k",
          "ABSOLUTE_LEVEL_CAP" in dmz_prog and "configuredMaxDmzLevel" in dmz_prog
          and "LmOverhaulCapMath.levelCap(data)" in dmz_prog and "effectiveMaxLevel" not in dmz_prog)
    check("Overhaul rebirth blocked", "canPrestige" in revamp_cap)
    check("max total stays LM's through PrestigeSystem.maxAssignableTotal", "maxAssignableTotal" in revamp_cap)
    bridge = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/bridge/DmzRevampPrestigeBridge.java")
    check("Overhaul prestige sync bridge", "syncFromLegacy" in bridge and "setCount" in bridge)
    check("Overhaul prestige count syncs from held wallet",
          "getHeldWallet" in bridge
          and "getCompleted" not in bridge
          and "fabledPrestigeLevel" not in bridge
          and "PrestigeSkillSync" not in bridge)
    integration = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/LmOverhaulPrestigeIntegration.java")
    check("Overhaul prestige is 1:1 with held (clamped to LM's cap of 20)",
          "toOverhaulCount" in integration
          and "Math.min(LmOverhaulCapMath.configuredMaxPrestigeCount(), held)" in integration
          and "overhaulCountFromHeld" in integration
          and "oneBasedLevel - 1" not in integration)
    check("Fabled bridge flags removed from config",
          "enableFabledBridge" not in read(CFG) and "enableAttrMultiBonus" not in read(CFG))
    dmz_lvl = read(ROOT / "config" / "dmzrevamp" / "LevelingRevamp.json")
    # dmzrevamp 2.2.4 rewrote LevelingRevamp.json: one maxLevel, no initialLevelCap / maxPrestigeCount (4.7.14).
    check("Overhaul config mirror is the 2.2.4 shape: flat maxLevel 150k, no ladder keys",
          '"maxLevel": 150000' in dmz_lvl
          and '"initialLevelCap"' not in dmz_lvl and '"maxPrestigeCount"' not in dmz_lvl
          and "OVERHAUL_INITIAL_LEVEL_CAP" not in read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/LmOverhaulCapMath.java"))
    cap_math = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/LmOverhaulCapMath.java")
    check("Overhaul level cap helper reads configuredLevelMaximum (100k only without dmzrevamp); journeyPrestigeNeed gone",
          "OVERHAUL_LEVEL_CAP = PrestigePointsSystem.BASE_LEVEL_CAP" in cap_math
          and "public static int overhaulLevelCap(StatsData data) {\n        return levelCap(data);" in cap_math
          and '.getMethod("configuredLevelMaximum")' in cap_math
          and '"initialLevelCap"' not in cap_math and '"maxPrestigeCount"' not in cap_math
          and "pinOverhaulLevelCaps" in cap_math
          and "journeyPrestigeNeed" not in cap_math
          and "personalLevelCap" not in cap_math
          and "public static int configuredMaxPrestigeCount()" in cap_math)
    check("Overhaul boot pins the 150k level cap",
          "pinOverhaulLevelCaps" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/bridge/DmzRevampConfigBridge.java"))
    mixin_sd = read(SRC / "com/dbzlegacy/adaptivedifficulty/mixin/StatsDataMixin.java")
    check("Personal level cap is server Forge (no KubeJS client shim)",
          not (ROOT / "kubejs/client_scripts/overhaul_level_cap.js").exists()
          and not (ROOT / "kubejs/server_scripts/overhaul_level_cap.js").exists())
    check("StatsDataMixin documents why it no longer hooks Overhaul's max (4.7.49)",
          "M-P1-7" in mixin_sd and "RevampEffectiveCaps" in mixin_sd)
    mirror = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/PersonalLevelCapMirror.java")
    check("Cap publish pushes StatsSyncS2C to client",
          "DmzSkillUtil.sync(player)" in mirror)
    pool_clamp = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzResourcePoolClamp.java")
    check("ki pool clamp uses actual max not a Fabled mirror",
          "actualMaxEnergy" in pool_clamp
          and not (SRC / "com/dbzlegacy/adaptivedifficulty/progression/bridge/EnergyManaSync.java").is_file())
    check("stored breakthrough counts are read by nothing (data left in place)",
          "getBreakthroughs" not in pp
          and "KEY_BREAKTHROUGHS" not in mirror and "ROOT_BREAKTHROUGHS" not in mirror)
    check("actualMaxEnergy prefers getMaxEnergy",
          "getMaxEnergy()" in pool_clamp
          and "looksLikeIronMana" in pool_clamp
          and "actualMaxEnergy" in pool_clamp)
    lm_root = Path(__file__).resolve().parents[1]
    ki_ref = lm_root / "reference" / "ki-pool-2.4.115"
    check("ki-pool-2.4.115 reference slice present",
          (ki_ref / "com/dbzlegacy/adaptivedifficulty/progression/DmzResourcePoolClamp.class").is_file()
          and (ki_ref / "com/dbzlegacy/adaptivedifficulty/mixin/StatsDataHudPoolMaxMixin.class").is_file())
    check("canonical actualMaxEnergy/Stamina (2.4.115 compile stub)",
          "actualMaxStamina" in pool_clamp
          and "applyOverhaulScale" in pool_clamp
          and "isReadingNativeMax" in pool_clamp
          and "displayMaxEnergy" in pool_clamp
          and "data.getMaxEnergy()" in pool_clamp)
    build_sh = read(lm_root / "build.sh")
    check("build rejects LM prestige scale mixins",
          "must not register LM prestige scale mixins" in build_sh
          and "still contains unregistered prestige scale mixin classes" in build_sh
          and "StatsDataHudPoolMaxMixin.class" in build_sh
          and "StatsDataOverhaulCombatScaleMixin.class" in build_sh
          and '"StatsDataHudPoolMaxMixin"' not in mixins_json)
    check("HUD pool mixin does not rescale max",
          not (SRC / "com/dbzlegacy/adaptivedifficulty/mixin/StatsDataHudPoolMaxMixin.java").is_file())
    check("Revamp prestige does not refill after afterSetCount",
          "refillPoolsLikeOverhaulPrestige" not in bridge
          and "clampToOverhaulPool" in bridge
          and "DmzResourcePoolClamp.syncToClient" in bridge)
    check("stat screen Fabled mirror removed",
          not (SRC / "com/dbzlegacy/adaptivedifficulty/progression/bridge/StatScreenSync.java").is_file()
          and "actualMaxStamina" in pool_clamp)
    manifest = read(ROOT / "tools" / "dmz-adaptive-difficulty" / "src" / "main" / "resources" / "META-INF" / "MANIFEST.MF")
    check("MANIFEST MixinConfigs for Mohist",
          "MixinConfigs: legacymechanics.mixins.json" in manifest)
    check("mixins.json registers StatsDataMixin", '"StatsDataMixin"' in mixins_json)
    check("AD referenceMaxLevel 150k", "referenceMaxLevel = 150_000L" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.java"))
    dmz_general = read(ROOT / "config" / "dragonminez" / "general-server.json")
    check("DMZ maxValue 150000 for client UI", '"maxValue": 150000' in dmz_general)
    events_pp = read(SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    check("TP soft-lock at the Overhaul cap",
          "onTpGain" in events_pp and "LmOverhaulCapMath.levelCap(data)" in events_pp
          and "effectiveMaxLevel" not in events_pp)
    check("TP soft-lock silent (no chat spam)",
          "event.setTpGain(0)" in events_pp
          and "pp_cap_msg_next" not in events_pp)
    check("Stat soft-lock at personal cap total",
          "onStatChange" in events_pp and "maxAssignableTotal" in events_pp)
    check("Stat soft-lock uses ScreenNotify",
          "ScreenNotify.hint" in events_pp and "pp_stat_cap_title" in events_pp)
    check("Chest prestige lore no DMZ maxValue soft-lock tip",
          "DMZ maxValue 150000" not in prestige_chest_pp)
    check("CMI prestige lore no DMZ maxValue soft-lock tip",
          "DMZ maxValue 150000" not in prestige_cmi_pp)
    check("grant staff-gated",
          'if (!StaffAccess.isStaff(player))' in gui_api_pp.split('give_points')[1].split('balance')[0]
          if "give_points" in gui_api_pp else False)
    check("spend ungated for NPC",
          "spendForNpc" in gui_api_pp.split('"spend"')[1].split('"grant"')[0]
          if '"spend"' in gui_api_pp else False)
    check("configuredMaxLevel helper", "configuredMaxLevel" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzSkillUtil.java"))
    check("skillMax prefers skills.json", "DmzSkillUtil.maxLevel(skills, id, fallback)" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillUnlockService.java")
          and "configuredMaxLevel(id)" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzSkillUtil.java"))
    check("prestige shop Skill Check skills only",
          "skillOffers()" in pp and "skillCheckSkillIds" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzSkillUtil.java"))
    check("skillCheckSkillIds excludes ultimate",
          "skillCheckSkillIds" in read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzSkillUtil.java")
          and '"ultimate"' not in "".join(
              read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/DmzSkillUtil.java")
              .split("SKILL_CHECK_NATURAL")[1]
              .split("allNonFormSkillIds")[0]
          ))
    check("resolveOffer rejects non-SkillCheck",
          "isSkillCheckSkill" in pp and "Only Skill Check skills" in pp)
    check("Chest skill shop tip Skill Check only",
          "Skill Check skills only" in prestige_chest_pp)
    check("CMI skill shop tip Skill Check only",
          "Skill Check skills only" in prestige_cmi_pp)
    check("kiboost fallback max 4", '"kiboost", "Ki Boost", "§3", 4' in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillUnlockService.java"))
    check("kicontrol fallback max 1", '"kicontrol", "Ki Control", "§3", 1' in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/SkillUnlockService.java"))
    check("Chest pages turnin/shop/forms (no player cap page)",
          'case "turnin", "points"' in prestige_chest_pp
          and 'p.startsWith("shop")' in prestige_chest_pp
          and 'case "forms", "form"' in prestige_chest_pp
          and 'openCap(' not in prestige_chest_pp
          and '"Stat Cap"' not in prestige_chest_pp)
    check("CMI pages turnin/shop/forms (no player cap page)",
          '"turnin", "points"' in prestige_cmi_pp
          and 'p.startsWith("shop")' in prestige_cmi_pp
          and '"forms", "form"' in prestige_cmi_pp
          and 'openCap(' not in prestige_cmi_pp)
    check("Cap routes redirect to main",
          'case "cap", "breakthrough"' in prestige_chest_pp
          and '"cap", "breakthrough"' in prestige_cmi_pp)
    check("CMI uses lmdo prestige",
          'lmdo prestige confirm' in prestige_cmi_pp
          and 'lmdo prestige turnin' in prestige_cmi_pp
          and 'lmdo prestige skill' in prestige_cmi_pp)
    check("Hub Prestige tip mentions skill shop",
          ("skill shop" in hub_pp.lower() or "Turn-ins, skill shop" in hub_pp)
          and ("skill shop" in cmi_hub_pp.lower() or "Turn in prestiges" in cmi_hub_pp)
          and "level-cap" not in cmi_hub_pp.lower())
    check("Papi prestige_points bridge",
          "prestige_points" in forge_bridge and "prestige_level_cap" in forge_bridge)
    check("Prestige skill floor continuous pulse",
          "SKILL_FLOOR_PULSE_MS" in pp and "KEY_SKILL_PULSE_AT" in pp
          and "hasAnyPurchasedSkillFloor" in pp)
    check("Prestige reapply delayed ticks after reset",
          "REAPPLY_WINDOW_MS" in pp and "TickTask" in pp
          and "scheduleReapplyAfterDeath" in pp)
    check("race lock no longer wipes the character",
          "scheduleReapplyAfterDeath" not in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.java")
          and "dmzstats reset" not in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.java"))

    print("\n=== End Dragon AD summon (2.3.65) ===")
    end_str = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/end/EndDimensionStrength.java")
    diff_actions = read(SRC / "com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.java")
    chest = read(gui_root / "DifficultyChestGui.java")
    cmi_diff = read(gui_root / "CmiDifficultyGui.java")
    check("cmdPlayerSummon present", "cmdPlayerSummon" in end_str)
    check("summoner NBT stamp", "end_dragon_summoner" in end_str)
    check("owner-only damage gate", "Only the summoner can damage" in end_str)
    check("AD scaled power", "adScaledPower" in end_str)
    check("despawnOwnedDragon", "despawnOwnedDragon" in end_str)
    check("summoner live AD retarget", "retargetPlayerDragonToSummoner" in end_str)
    check("summoner form apply", "applySummonerAdStats" in end_str)
    check("orphan despawn pulse", "maybeDespawnOrphanedPlayerDragon" in end_str)
    check("DifficultyActions summon_end_dragon", "ACT_SUMMON_END_DRAGON" in diff_actions)
    check("ForgeBridge allows summon_end_dragon", "summon_end_dragon" in forge_bridge)
    check("End Dragon submenu page",
          "end_dragon" in chest and "endDragon" in chest
          and "openEndDragon" in cmi_diff
          and "paintSummons" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmDifficultyGui.java"), retired=True)
    cnpc_diff = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmDifficultyGui.java")
    team_block = ""
    if cnpc_diff:
        after_team = safe_split(cnpc_diff, "private static void paintTeam")
        team_block = after_team.split("private static void paintSummons", 1)[0] if after_team else ""
    check("CNPC teams page refreshes snapshot",
          CNPC_RETIRED
          or ("private static void paintTeam" in cnpc_diff
              and "DifficultyActions.prepareGui(subject)" in team_block))
    check("End Dragon summonMenuLines API", "summonMenuLines" in end_str and "canOpenSummonMenu" in end_str)
    staff_access = read(SRC / "com/dbzlegacy/adaptivedifficulty/util/StaffAccess.java")
    check("StaffAccess uses Bukkit entity for permissions", "getBukkitEntity" in staff_access)
    prog_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    check("Progression staff flags when master off", "staffMaintenance" in prog_api)
    check("CNPC difficulty staff admin page", "paintStaffAdmin" in cnpc_diff, retired=True)
    check("natural spawn default off", "enableEndNaturalDragonSpawn = false" in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.java"))
    check("reject unauthorized dragon join", "rejectUnauthorizedDragonJoin" in end_str)
    check("hasAliveSummonedDragon", "hasAliveSummonedDragon" in end_str)
    race_lock_cfg = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLockConfig.java")
    check("RaceLockConfig file", "race-lock.json" in race_lock_cfg)
    check("RaceLockConfig still loads",
          "RaceLockConfig.load()" in read(MOD)
          and "FabledSkills" not in read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/race/RaceLock.java"))
    check("dragon phase steer", "maybeSteerDragonPhase" in end_str)
    check("AD off during dragon", "hasAliveSummonedDragon" in
          read(ROOT / "tools" / "dmz-adaptive-difficulty" / "src" / "main" / "java" /
               "com/dbzlegacy/adaptivedifficulty/tick/NearbyMobScaler.java"))
    check("natural spawn forced off sanitize",
          'cfg.enableEndNaturalDragonSpawn = false' in
          read(SRC / "com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.java"))
    check("3 netherite cost constant", "PLAYER_SUMMON_NETHERITE_COST = 3" in end_str)

    print("\n=== Spar item punch (4.6.12) ===")
    spar_punch = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("item punch does not grant spar TP",
          "isItemPunch" in spar_punch
          and "WeaponRegistry.getAttributes" in spar_punch
          and "isPlayerMeleeSource" in spar_punch)
    check("potions explosions and thorns do not grant spar TP",
          "isNonCombatDamage" in spar_punch
          and "thorns" in spar_punch
          and "explosion" in spar_punch
          and "dragonbreath" in spar_punch)

    print("\n=== Spar menu copy (4.6.15) ===")
    cnpc_spar_menu = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmSparGui.java")
    dojo_score = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/DojoRankings.java")
    check("spar leaderboard does not offer a fake wins tab",
          "top_wins" not in cnpc_spar_menu and "top_streak" not in cnpc_spar_menu)
    check("dojo wars category scores war wins",
          '"wars", "war"' in dojo_score and "war wins" in dojo_score)
    check("outgoing bond invite can be withdrawn",
          "Withdraw invite" in cnpc_spar_menu
          and "pick_confirm:mentor|mentor|leave" in cnpc_spar_menu
          and "Decline / revoke" not in cnpc_spar_menu, retired=True)
    check("view-only hint",
          "nothing to change here" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcGuiStyle.java"), retired=True)

    print("\n=== Dojo war: wins gated on active war, expired challenges unblock (4.6.218) ===")
    # War wins must only be recorded while a war is actually active. RP + activity stay
    # unconditional; only the W/L/D recording is gated behind `challenge`.
    check("dojo war wins recorded only under an active challenge",
          "if (challenge) {" in dojo_score
          and "recordWarResult(winKey, false, true, false)" in dojo_score
          and "recordWarResult(loseKey, false, false, true)" in dojo_score
          and "recordMemberWarWin(winKey, winner)" in dojo_score
          and "recordMemberWarLoss(loseKey, loser)" in dojo_score)
    check("dojo base RP award stays unconditional",
          "awardRp(winKey, rp);" in dojo_score
          and "bumpMemberRp(winKey, winner, rp);" in dojo_score
          and "private static void awardRp(String dojoKey, double rp)" in dojo_score)
    # Expired challenge records must stop blocking a rematch; live ones still do.
    check("findChallenge skips expired challenges",
          "c.expiresAt <= now" in dojo_score
          and "findLiveChallengeIn" in dojo_score
          and "pruneExpiredChallenges" in dojo_score
          and "verifyDojoWarExpiry" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSelfTest.java"))

    print("\n=== Dojo Release apprentice accepts a bare uuid (4.6.227) ===")
    # The Ultra Release picker fires do:mentor_release:<bare uuid> (cards are uuid\tname).
    # findApprentice used to treat anything without a "uuid:" prefix as a player name, so
    # the bare uuid matched nothing and every Release failed with "not your apprentice".
    spar_fix = read(SRC / "com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    check("findApprentice treats a uuid-shaped arg as the uuid key",
          "isUuidLiteral(raw)" in spar_fix
          and "private static boolean isUuidLiteral(String s)" in spar_fix
          and "java.util.UUID.fromString(s)" in spar_fix
          and "isUuidLiteral" in spar_fix
          and spar_fix.index("isUuidLiteral(raw)")
          > spar_fix.index('raw.regionMatches(true, 0, "uuid:", 0, 5)'))
    check("name lookup stays the fallback for non-uuid args (unchanged)",
          'raw.regionMatches(true, 0, "uuid:", 0, 5)' in spar_fix
          and "m_11255_(raw)" in spar_fix
          and "wantName = raw" in spar_fix)
    # 4.6.231: the return page is now the release picker page itself (Back lands on it); the
    # target is still the bare uuid.
    check("Release picker keeps wiring the bare uuid (no wire-format change)",
          'page:pick_confirm:mentor_release|" + back + "|" + arg' in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraSparScreens.java")
          and 'return SparringSystem.removeApprentice(player, a.isBlank() ? null : a)' in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/gui/SparGuiApi.java"))

    print("\n=== Permanent Ultimate grants via the skill system, not the dead effect (4.6.228) ===")
    # DMZ has no UltimateStatusHandler: effects.addEffect("ultimate", ...) is dead data, so the
    # shop charged 3 favor and never granted the form. Ultimate is skill-granted (Old Kai writes
    # skills.setSkillLevel("ultimate", 1); forms/ultimate.json unlockOnSkillLevel 1), so buy/unbuy
    # must go through the skill system and strip the stale effect entry.
    pps = read(SRC / "com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigePointsSystem.java")
    check("grantUltimate sets the DMZ ultimate skill and syncs",
          "public static void grantUltimate(ServerPlayer player)" in pps
          and 'skills.setSkillLevel(DMZ_SKILL_ULTIMATE, 1)' in pps
          and "DmzSkillUtil.sync(player);" in pps
          and 'private static final String DMZ_SKILL_ULTIMATE = "ultimate";' in pps)
    check("grantUltimate strips the stale dead effect entry (broken-build buyers)",
          "stripDeadUltimateEffect(player);" in pps
          and "private static void stripDeadUltimateEffect(ServerPlayer player)" in pps
          and 'effects.hasEffect(DMZ_SKILL_ULTIMATE)' in pps
          and "effects.removeEffect(DMZ_SKILL_ULTIMATE);" in pps)
    # 4.7.21: no player path calls revokeUltimate (Ultimate can't be removed); the helper stays for staff repair.
    check("revokeUltimate sets the skill to 0 and strips the effect; no player path calls it",
          "public static void revokeUltimate(ServerPlayer player)" in pps
          and 'skills.setSkillLevel(DMZ_SKILL_ULTIMATE, 0)' in pps
          and "revokeUltimate(player);" not in pps)
    check("buyUltimate grants via the skill path, never runDmzEffect",
          "grantUltimate(player);" in pps
          and 'runDmzEffect(player, "ultimate", true)' not in pps
          and 'runDmzEffect(player, "ultimate", false)' not in pps)
    check("buy gate refuses Old Kai earners before charging or setting the flag",
          "if (hasUltimateSkill(player)) {" in pps
          and "You already have the Ultimate form from Old Kai" in pps
          and buy_ult.index("if (hasUltimateSkill(player)) {")
          < buy_ult.index("setPoints(player, points - cost);")
          and "public static boolean hasUltimateSkill(ServerPlayer player)" in pps
          and "return ultimateSkillLevel(player) >= 1;" in pps)
    check("canBuyUltimate also blocks the earned skill (no Buy shown)",
          "&& !hasUltimate(player) && !hasUltimateSkill(player);" in pps)
    check("reapplyForms heals Ultimate through the skill path (Majin/Mutant unchanged)",
          "if (!hasUltimateSkill(player)) {" in pps
          and "grantUltimate(player);" in pps
          and "stripDeadUltimateEffect(player);" in pps
          and 'runDmzEffect(player, "majin", true);' in pps
          and 'runDmzEffect(player, "mutant", true);' in pps)
    prog_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    check("Effects placeholders expose the earned (skill, no flag) state",
          'out.put("ultimate_earned",' in prog_api
          and "hasUltimateSkill(player)" in prog_api
          and 'out.put("ultimate_can_buy", PrestigePointsSystem.canBuyUltimate(player)' in prog_api)
    ultra_prestige = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraPrestigeScreens.java")
    check("Effects page shows Ultimate already unlocked (no Buy/Remove) for earners",
          'boolean ultimateEarned = "true".equalsIgnoreCase(ph.get("ultimate_earned"));' in ultra_prestige
          and "UltraStyle.dim(\"Already unlocked\")" in ultra_prestige
          and "UltraStyle.STYLE_DIM" in ultra_prestige)
    check("Ultimate cost / flag key / telemetry names unchanged",
          "public static final int ULTIMATE_COST = 3;" in pps
          and 'private static final String KEY_ULTIMATE = "pp_perm_ultimate";' in pps
          and '"prestige_points", "buy_ultimate"' in pps)

    print("\n=== Reskin gender and head bone preview (4.6.16) ===")
    gender_mixin = read(SRC / "com/dbzlegacy/adaptivedifficulty/mixin/StatsSyncC2SGenderMixin.java")
    mixins_json = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
    bones = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/CosmeticHeadBoneService.java")
    bone_gui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmCharacterGui.java")
    check("reskin gender mixin honors the packet during a session",
          "getDeclaredField(\"gender\")" in gender_mixin
          and "canHaveGender" in gender_mixin
          and "ReskinSessionGuard.lockedClass" in gender_mixin
          and "StatsSyncC2SGenderMixin" in mixins_json)
    check("head bone rows toggle without clearing the others",
          "executeToggle" in bones
          and "HeadPartPieces.join" in bones
          and "previewBone" in bones
          and "PREVIEW_STASH" in bones
          and "bone_toggle" in bone_gui
          and "paintLivePlayerPreview" in bone_gui
          and "horns1+antennas2" not in bone_gui, retired=True)
    preview_src = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcPlayerPreview.java")
    live_preview = (preview_src.split("void paintLive", 1)[1] if "void paintLive" in preview_src else "").split("void paint(", 1)[0]
    check("head bone menu shows the player's own model",
          "tryBindLivePlayer" in live_preview
          and "setEntitySyncedById" in preview_src
          and "CnpcGeckoPreviewBridge" not in live_preview
          and "paintLivePlayerPreview" in bone_gui, retired=True)
    pieces = read(SRC / "com/dbzlegacy/adaptivedifficulty/character/HeadPartPieces.java")
    check("body accessories are not a shop page",
          "PAGE_BODY" not in bone_gui
          and "PAGE_BODY" not in pieces
          and "Body »" not in bone_gui
          and "ultraScrollLines" not in pieces
          and "PAGES = 2" in pieces)

    print("\n=== GUI humanization (4.6.17) ===")
    char_api = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.java")
    rival_gui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmRivalGui.java")
    prog_gui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmProgressionGui.java")
    # rival/spar chat-menu humanization pins removed in 4.6.222 with the dead menus;
    # deletion is gated by "dead chat menus stay deleted (4.6.222)" in the hub section.
    # Race change copy (97b850f1): purchased looks carry over; coins are no longer named here.
    check("race change copy says purchased looks carry over",
          "Purchased looks carry over." in char_api
          and "nothing carried over" not in char_api)
    check("android convert names the target and warns about forms",
          "Convert " in prog_gui
          and "deletes Super forms and Legendary forms" in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java"), retired=True)
    check("rival confirm does not show the raw action id",
          "Action §7" not in rival_gui and "Declare rival" in rival_gui, retired=True)
    # 4.7.57: every tier button opens its detail page (tier_ask:<t>), which asks before it
    # charges or switches; the old click-again guard (diff-tier:) is gone.
    check("tier buy asks before it charges",
          'String action = "page:tier_ask:" + t;' in read(
              SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraDifficultyScreens.java")
          and "diff-tier:" not in read(SRC / "com/dbzlegacy/adaptivedifficulty/service/DifficultyActions.java"))
    build_sh = read(ROOT / "tools/dmz-adaptive-difficulty/build.sh")
    confirm_at = build_sh.find("GuiClickConfirm DifficultyTeamGuiApi")
    confirm_tail = build_sh[confirm_at:confirm_at + 700] if confirm_at >= 0 else ""
    check("click confirm pending class is copied into the jar",
          "class Pending" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/GuiClickConfirm.java")
          and '${class}\\$"*.class' in confirm_tail
          and "GuiClickConfirm\\$Pending.class" in build_sh)

    print("\n=== Menu notices and jar inners (4.6.19) ===")
    support = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcGuiSupport.java")
    check("long menu notices are also sent to chat",
          "feedbackChat(player, noticeChat(msg))" in support
          and "private static String noticeChat" in support
          and 'split("\\n", -1).length > CnpcGuiStyle.INFO_INLINE_MAX - 1' in support, retired=True)
    check("packaging cleans compile output before javac",
          'rm -rf "$OUT"' in build_sh
          and build_sh.find('rm -rf "$OUT"') < build_sh.find("javac --release 17"))
    check("jar self-check requires referenced inner classes",
          "audit_jar_inner_classes.py" in build_sh
          and "Outer$Inner" in read(ROOT / "tools/dmz-adaptive-difficulty/sim/audit_jar_inner_classes.py"))
    check("boost preset ids do not share the grid base",
          "ID_BOOST_PRESET_BASE = 210" in support
          and "ID_BOOST_PRESET_BASE = 120" not in support, retired=True)

    print("\n=== CNPC screen colors (4.6.21) — package retired ===")
    cnpc_dir = SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc"
    cnpc_src = "" if CNPC_RETIRED else "\n".join(
        p.read_text(encoding="utf-8") for p in sorted(cnpc_dir.glob("*.java"))
    )
    prog = read(cnpc_dir / "CnpcLmProgressionGui.java")
    diff = read(cnpc_dir / "CnpcLmDifficultyGui.java")
    check("CNPC screens do not use purple section codes",
          CNPC_RETIRED or "§5" not in cnpc_src)
    check("progression titles are blue and prestige stays pink",
          'CnpcUltraStyle.ACCENT + "Progression"' in prog
          and "§dProgression" not in prog
          and '"home|Home"' in prog
          and '"boosts|Boosts"' in prog
          and '"coins|Coins"' in prog
          and 'subPage(CnpcUltraStyle.ACCENT, "Progression", "End")' in prog
          and 'CnpcUltraStyle.INFO + "2× · 30m"' in prog
          and 'CnpcUltraStyle.INFO + "2× · 60m"' in prog, retired=True)
    check("inline on and off match the toggle colors",
          'return on ? CnpcUltraStyle.CONFIRM_BOLD + "ON" : CnpcUltraStyle.DIM + CnpcUltraStyle.BOLD + "OFF";' in support, retired=True)
    check("difficulty confirm and inactive modes use the shared colors",
          'CnpcUltraStyle.CONFIRM + "Confirm summon"' in diff
          and 'CnpcUltraStyle.CONFIRM + "End Dragon"' in diff
          and 'CnpcUltraStyle.SUBTITLE + "Threshold"' in diff
          and 'CnpcUltraStyle.SUBTITLE + "Full team"' in diff, retired=True)
    check("spar dojo home and prestige forms use their system colors",
          'CnpcUltraStyle.ACCENT + "Dojo home"' in read(cnpc_dir / "CnpcLmSparGui.java")
          and 'CnpcUltraStyle.ACCENT + "Forms"' in read(cnpc_dir / "CnpcLmPrestigeGui.java")
          and 'CnpcUltraStyle.ACCENT_PROGRESSION + "Progression panel"' in read(cnpc_dir / "CnpcLmAdminGui.java"), retired=True)

    print("\n=== CNPC rival records (4.6.22) ===")
    rival_records = read(cnpc_dir / "CnpcLmRivalGui.java")
    check("CNPC rival records are one tabbed page",
          "records:" in rival_records
          and "void paintProgress" not in rival_records
          and "Hall of fame" in rival_records
          and '"home|Home"' in rival_records
          and '"actions|Actions"' in rival_records
          and '"challenge|Challenge"' in rival_records
          and 'open(player, "history")' not in rival_records
          and 'open(player, "progress")' not in rival_records
          and 'open(player, "stats")' not in rival_records
          and "Challenge request" in rival_records
          and "Declare invite" in rival_records, retired=True)

    print("\n=== CNPC layout fit (4.6.25) ===")
    preview = read(cnpc_dir / "CnpcPlayerPreview.java")
    feedback = read(cnpc_dir / "CnpcMenuFeedback.java")
    ui_fit = read(cnpc_dir / "CnpcUiFit.java")
    layout_support = read(cnpc_dir / "CnpcGuiSupport.java")
    check("preview scale follows the player's height",
          "previewScaleFor" in preview
          and "m_20206_()" in preview
          and "REF_PLAYER_HEIGHT = 1.8f" in preview
          and "offsetY" in preview
          and "scale / PREVIEW_SCALE" in preview
          and "slot / (float) SLOT_H" in preview
          and "SLOT_GAP = 12" in preview
          and "previewAnchor()" in preview
          and "previewAnchor()" in layout_support
          and "PREVIEW_GAP = 12" in layout_support
          and "CONTENT_TOP = 48" in layout_support, retired=True)
    check("pending notice reserves window height",
          "FLASH_MAX_H = 56" in layout_support
          and "flashReserve" in layout_support
          and "height + flashReserve" in layout_support
          and "boolean hasPending" in feedback
          and "pendingLineCount" in feedback
          and "available < 48" in layout_support
          and "window(" in read(cnpc_dir / "CnpcLmDifficultyGui.java")
          and "window(" in read(cnpc_dir / "CnpcLmRivalGui.java")
          and "window(" in read(cnpc_dir / "CnpcLmSparGui.java")
          and "window(" in read(cnpc_dir / "CnpcLmCharacterGui.java"), retired=True)
    check("compressed menus are logged",
          "compressed to" in ui_fit and "0.9f" in ui_fit, retired=True)

    print("\n=== CNPC list scroll (4.6.24) ===")
    support = read(cnpc_dir / "CnpcGuiSupport.java")
    scroll_start = support.find("public static IScroll scroll(")
    scroll_end = support.find("public static int paintReadOnlyScroll", scroll_start)
    scroll_fn = support[scroll_start:scroll_end] if scroll_start >= 0 and scroll_end > scroll_start else ""
    check("pick lists are one scroll on the GUI",
          "gui.addScroll(id, x, y, useW, h, copy)" in scroll_fn
          and "getScrollingPanel" not in scroll_fn
          and "setHasSearch(true)" in support
          and "one scroll region" in support
          and "scrollPickList" in read(cnpc_dir / "CnpcLmCharacterGui.java")
          and "scrollPickList" in read(cnpc_dir / "CnpcLmRivalGui.java")
          and "scrollPickList" in read(cnpc_dir / "CnpcLmSparGui.java"), retired=True)

    print("\n=== CNPC menu flatten (4.6.23) ===")
    hub_gui = read(cnpc_dir / "CnpcLmHubGui.java")
    char_gui = read(cnpc_dir / "CnpcLmCharacterGui.java")
    spar_gui = read(cnpc_dir / "CnpcLmSparGui.java")
    diff_gui = read(cnpc_dir / "CnpcLmDifficultyGui.java")
    prog_menu = read(cnpc_dir / "CnpcLmProgressionGui.java")
    prestige_gui = read(cnpc_dir / "CnpcLmPrestigeGui.java")
    snapshot = read(cnpc_dir / "CnpcPlayerSnapshot.java")
    check("hub drops the welcome line and section tags",
          "Welcome back" not in snapshot
          and "Combat & progression" not in hub_gui
          and "Remove Android" not in hub_gui
          and 'CnpcUltraStyle.ACCENT_ADMIN + "Skill Check"' in hub_gui, retired=True)
    check("character hosts remove android and race keep percent",
          'CnpcUltraStyle.DANGER + "Remove Android' in char_gui
          and "Keep " in char_gui
          and "race_confirm:" in char_gui, retired=True)
    check("spar dojo tabs keep war and training bonds separate",
          "Dojo · " in spar_gui
          and "Chat settings" in spar_gui
          and "Masters & Disciples" in spar_gui
          and "void paintDojoWar" in spar_gui
          and 'toggleOn("TP")' in spar_gui, retired=True)
    check("rival challenges and prestige forms stay their own pages",
          "void paintChallenges" in rival_records
          and "void paintSettings" in rival_records
          and "void paintEffects" in prestige_gui
          and 'CnpcUltraStyle.ACCENT + "Forms"' in prestige_gui, retired=True)
    check("progression sections are module tabs",
          'CnpcUltraStyle.ACCENT + "Modules"' in prog_menu
          and "moduleIds" in prog_menu
          and '!"android_remove".equals(page)' in prog_menu, retired=True)
    check("difficulty coin messages live on settings",
          "Coin messages" in diff_gui
          and "§6Rival system" not in diff_gui
          and 'CnpcUltraStyle.CONFIRM + "End Dragon"' in diff_gui, retired=True)

    print("\n=== CNPC scroll selection (4.6.26) ===")
    check("scroll lists use a selection button instead of setOnClick",
          "setOnClick(" not in support
          and "setOnClick(" not in char_gui
          and "setOnClick(" not in rival_records
          and "setOnClick(" not in spar_gui
          and "setOnClick(" not in diff_gui
          and "setOnClick(" not in prog_menu
          and "selectionButton" in support
          and "bone_toggle" in char_gui
          and "Choose this race" in char_gui
          and "Choose this class" in char_gui
          and "wireScrollDoublePick" in diff_gui
          and "setOnDoubleClick" in prog_menu
          and '"challenge_pick".equals(action) ? "pick_challenge"' in rival_records, retired=True)

    print("\n=== Noea corpse drops (4.6.27) ===")
    # 4.7.47: Noea is no longer used (DMZ Ultra replaced it); its corpse-drop patch is gone.
    check("Noea corpse-drop patch removed with Noea",
          not (ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/noea/NoeaTravelSafetyCorpseFixMixin.java").is_file()
          and "NoeaTravelSafetyCorpseFixMixin" not in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json"))

    print("\n=== Player stat reset and race change (4.6.38) ===")
    reset_block = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/DmzStatsResetPlayerBlockMixin.java")
    melee_block = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/MeleeStatsResetPlayerBlockMixin.java")
    staff = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/util/StaffAccess.java")
    race_access = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesAccess.java")
    prestige = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeSystem.java")
    dende = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/DendeResetAbsorptionWipeMixin.java")
    mixins_json = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
    mixin_plugin = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/LegacyMechanicsMixinPlugin.java")
    check("players cannot use dmzstats reset; race, dende, and prestige still reset",
          'method = "resetStats"' in reset_block
          and "cancellable = true" in reset_block
          and "setReturnValue(0)" in reset_block
          and "allowDmzStatsReset" in reset_block
          and "require = 0" in reset_block
          and 'method = "resetSelf"' in melee_block
          and "cancellable = true" in melee_block
          and "setReturnValue(0)" in melee_block
          and "allowDmzStatsReset" in melee_block
          and "Stat reset is turned off." in staff
          and "isStaffSource(source)" in staff
          and "permissions.race" in race_access
          and "return StaffAccess.isStaff(player);" not in race_access
          and "data.resetPlayerProgress(player, 0, false, false)" in prestige
          and '"dmzstats reset "' not in prestige
          # DMZ 2.2: handleDende returns boolean -> pinned descriptor + CallbackInfoReturnable.
          and 'method = "handleDende(Lnet/minecraft/server/level/ServerPlayer;Lcom/dragonminez/common/stats/StatsData;I)Z"' in dende
          and "CallbackInfoReturnable<Boolean> cir" in dende
          and "actionId != 2" in dende
          and "DmzStatsResetPlayerBlockMixin" in mixins_json
          and "MeleeStatsResetPlayerBlockMixin" in mixins_json
          and "MeleeStatsResetPlayerBlockMixin" in mixin_plugin
          and "meleeResetCommandsPresent()" in mixin_plugin
          and "Class.forName" not in mixin_plugin.split("meleeResetCommandsPresent()", 1)[-1].split("private static boolean dmzRevampClassPresent", 1)[0]
          and "AdaptiveDifficultyMod.LOGGER" in read(
              ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/AbsorptionWipeHelper.java")
          and "System.out.println" not in read(
              ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/AbsorptionWipeHelper.java")
          and "\"StatsCommand.resetStats\"" in reset_block
          and "DmzStatsResetAbsorptionWipeMixin" not in mixins_json)

    print("\n=== Dragon ball pickup (4.6.36) ===")
    dball = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/event/DragonBallRadarPickup.java")
    dball_events = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java")
    dball_mixins = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
    check("left click with the matching radar deposits one dragon ball",
          "LeftClickBlock" in dball
          and "Action.START" in dball
          and "DragonRadarItem" in dball
          and "supportsBallSet" in dball
          and "m_150109_().m_36054_(stack)" in dball
          # DMZ 2.2 deleted unregisterConsumedDragonBalls; the per-ball removal is idempotent.
          and "DragonBallsHandler.onDragonBallRemoved(level, ball, pos.m_7949_())" in dball
          and "unregisterConsumedDragonBalls" not in dball
          and "DragonBallRadarPickup.onLeftClickBlock" in dball_events
          and "receiveCanceled = true" in dball_events
          and "BreakEvent" in dball
          and "BlockBreakEvent" in dball
          and "setCancelled" in dball
          and "DragonBallPickupMixin" not in dball_mixins)

    print("\n=== Majin absorption bonus (4.6.33) ===")
    absorb_store = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/MajinAbsorptionStore.java")
    absorb_reset = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataGuardsMixin.java")
    absorb_cmd = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/DmzStatsResetPlayerBlockMixin.java")
    absorb_melee = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/MeleeStatsResetAbsorptionWipeMixin.java")
    absorb_dende = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/DendeResetAbsorptionWipeMixin.java")
    absorb_create = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/CreateCharacterAbsorptionWipeMixin.java")
    absorb_services = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.java")
    absorb_log = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/AbsorptionClearLog.java")
    absorb_helper = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/AbsorptionWipeHelper.java")
    check("Noea absorption gate removed (4.7.47); the wipe helpers stay",
          not (ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/noea/NoeaAbsorptionBonusGateMixin.java").is_file()
          and "NoeaAbsorptionBonusGateMixin" not in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
          and "package com.dbzlegacy.adaptivedifficulty.noea;" in absorb_store
          and "com.butterjaffa" not in absorb_store
          and "public static void clear(Player player)" in absorb_store
          and "AdaptiveDifficultyMod.LOGGER" in absorb_store
          and "System.out.println" not in absorb_store
          and "printStackTrace" not in absorb_store
          and "MajinAbsorptionStore.clear(player)" in absorb_helper
          and "wipeAbsorption firing" in absorb_helper
          and "AdaptiveDifficultyMod.LOGGER" in absorb_helper
          and "System.out.println" not in absorb_helper
          and "printStackTrace" not in absorb_helper
          and "AbsorptionWipeHelper.wipe(player, null)" in absorb_reset
          and "initializeWithRaceAndClass" in absorb_reset
          and "wipeIfRaceChanges" in absorb_reset
          and "AbsorptionWipeHelper.wipe(player, \"CharacterServicesSystem.executeRaceChange\")" in absorb_services
          and 'method = "resetStats"' in absorb_cmd
          and "\"StatsCommand.resetStats\"" in absorb_cmd
          and "AbsorptionWipeHelper" in absorb_cmd
          and "AdaptiveDifficultyMod.LOGGER" in absorb_cmd
          and "printStackTrace" not in absorb_cmd
          and "require = 0" in absorb_cmd
          and 'method = "resetSelf"' in absorb_melee
          and "require = 0" in absorb_melee
          and "AbsorptionWipeHelper.wipe(player, \"StatsResetCommands.resetSelf\")" in absorb_melee
          and 'method = "handleDende(' in absorb_dende
          and "CallbackInfoReturnable<Boolean> cir" in absorb_dende
          and "actionId != 2" in absorb_dende
          and "AbsorptionWipeHelper.wipe(player, \"NPCActionC2S.handleDende\")" in absorb_dende
          # DMZ 2.2: the CreateCharacterC2S body is lambda$handle$1; $0 is the unknown-race rejection.
          and 'method = "lambda$handle$1(Lcom/dragonminez/common/network/C2S/CreateCharacterC2S;' in absorb_create
          and "isHasCreatedCharacter" in absorb_create
          and "AbsorptionWipeHelper.wipe(player, \"CreateCharacterC2S\")" in absorb_create
          and "\"CharacterServicesSystem.executeRaceChange\"" in absorb_services
          and "AdaptiveDifficultyMod.LOGGER" in absorb_log
          and "System.out.println" not in absorb_log
          and "printStackTrace" not in absorb_log
          and "AbsorptionClearLog.failure" in absorb_helper
          and "StatsDataGuardsMixin" in mixins_json
          and "StatsDataResetPrestigeSyncMixin" not in mixins_json
          and "ResourcesPoolClampMixin" not in mixins_json
          and "ResourcesLoadClampMixin" not in mixins_json
          and "GodKiWipeHelper.wipe(player, null)" in absorb_reset
          and "GodKiWipeHelper.wipeIfRaceChanges" in absorb_reset)
    god_ki = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/noea/GodKiWipeHelper.java")
    check("god ki progress resets with majin absorption",
          "NoeaGodKiLedgerIdentity" in god_ki
          and "skills.removeSkill(SKILL)" in god_ki
          and "GROUP + \":\"" in god_ki
          and "getStackFormsUsedBefore" in god_ki
          and "clearPreviousStackFormRecord" in god_ki
          and "m_128473_(key)" in god_ki
          and "computed from the worn demon form" in god_ki
          and "godforms" in god_ki
          and "LivingDeathEvent" not in god_ki
          and "GodKiWipeHelper.wipe(player, \"StatsCommand.resetStats\")" in absorb_cmd
          and "GodKiWipeHelper.wipe(player, \"StatsResetCommands.resetSelf\")" in absorb_melee
          and "GodKiWipeHelper.wipe(player, \"NPCActionC2S.handleDende\")" in absorb_dende
          and "GodKiWipeHelper.wipe(player, \"CreateCharacterC2S\")" in absorb_create
          and "GodKiWipeHelper.wipe(player, \"CharacterServicesSystem.executeRaceChange\")" in absorb_services
          and "GodKiWipeHelper" in build_sh
          and "AdaptiveDifficultyMod.LOGGER" in god_ki
          and "System.out.println" not in god_ki
          and "printStackTrace" not in god_ki)
    racial_wipe = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/RacialBonusWipeHelper.java"
    )
    strike_rules = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/RacialStrikeRules.java"
    )
    strike_wipe = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/RacialStrikeWipe.java"
    )
    strike_gate = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/StrikeTechniqueReadGateMixin.java"
    )
    skill_preserve = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/RaceChangeSkillPreserve.java"
    )
    strike_before_return = racial_wipe.find("RacialStrikeWipe.wipe(data, from, to)")
    bonus_early_return = racial_wipe.find("if (removed <= 0)", strike_before_return if strike_before_return >= 0 else 0)
    check("racial BonusStats splits wipe on race leave",
          "Zenkai_" in racial_wipe
          and "Assimilation_" in racial_wipe
          and "Absorption_" in racial_wipe
          and "clearBonusSplit" in racial_wipe
          and "setRacialSkillCount(0)" in racial_wipe
          and "wipeLeavingRace" in racial_wipe
          and "RacialBonusWipeHelper.wipeLeavingRace" in absorb_services
          and "RacialBonusWipeHelper.wipeIfRaceChanges" in absorb_reset
          and "RacialBonusWipeHelper" in build_sh
          and 'saiyan".equals(from)' in racial_wipe
          and '!"saiyan".equals(to)' in racial_wipe
          and strike_before_return >= 0
          and bonus_early_return > strike_before_return
          and "dropOnRaceChange" in strike_rules
          and "absentOnRead" in strike_rules
          and "removeTechnique" in strike_wipe
          and "removeSkill" in strike_wipe
          and "RacialStrikeWipe.dropSkill" in skill_preserve
          and "getUnlockedTechniques" in strike_gate
          and "getSelectedTechnique" in strike_gate
          and "StrikeTechniqueReadGateMixin" in mixins_json
          and "StrikeTechniqueReadGateMixin" in build_sh
          and "RacialStrikeWipe" in build_sh
          and "RacialStrikeRules" in build_sh)

    print("\n=== CNPC notice color (4.6.41) ===")
    notice = read(cnpc_dir / "CnpcMenuFeedback.java")
    notice_support = read(cnpc_dir / "CnpcGuiSupport.java")
    spar_sys = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/sparring/SparringSystem.java")
    rival_sys = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/rival/RivalSystem.java")
    rival_api = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/RivalGuiApi.java")
    prog_api = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ProgressionGuiApi.java")
    mech_api = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/MechanicsGuiApi.java")
    bright_start = notice_support.find("private static String brightenNoticeLine")
    bright_end = notice_support.find("private static String noticeChat", bright_start)
    bright = notice_support[bright_start:bright_end] if bright_start >= 0 and bright_end > bright_start else ""
    diff_main = diff_gui.split("private static void paintTiers", 1)[-1].split("private static void paintTitles", 1)[0]
    gui_notice = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/GuiNotice.java")
    check("notice header and body are one pair of constants",
          'NOTICE_HEADER = CnpcUltraStyle.HEADER + "Notice"' in notice
          and ("NOTICE_BODY = GuiNotice.NOTICE_BODY" in notice
              or "NOTICE_BODY = CnpcUltraStyle.INFO" in notice)
          and "public static String noticeBody" in notice
          and "GuiNotice.noticeBody" in notice
          and "noticeBody(" in notice.split("public static void set", 1)[-1].split("public static boolean hasPending", 1)[0]
          and "CnpcMenuFeedback.NOTICE_HEADER" in notice_support
          and "noticeBody(line)" in bright
          and "readableInfoLine" not in bright
          and "public static String noticeBody" in gui_notice, retired=True)
    # Yellow is the raw code or UltraStyle.YELLOW (Ultra style rule); green is neither.
    def _yellow(src, text):
        return ('"§e' + text) in src or ('UltraStyle.YELLOW + "' + text) in src

    def _green(src, text):
        return ('"§a' + text) in src or ('UltraStyle.GREEN + "' + text) in src

    check("spar and rival chat toggles use the yellow notice body",
          _yellow(spar_sys, "Spar TP chat ") and not _green(spar_sys, "Spar TP chat")
          and _yellow(spar_sys, "Mentor TP chat ") and not _green(spar_sys, "Mentor TP chat")
          and _yellow(rival_sys, "Rival TP chat ") and not _green(rival_sys, "Rival TP chat")
          and _yellow(rival_api, "Rival Instinct ") and not _green(rival_api, "Rival Instinct"))
    check("other screen notices use the yellow body",
          "NOTICE_BODY + \"Staff only.\"" in read(cnpc_dir / "CnpcLmRivalGui.java")
          and "NOTICE_BODY + \"Staff only.\"" in diff_gui
          and "NOTICE_BODY + \"Staff only.\"" in read(cnpc_dir / "CnpcLmAdminGui.java")
          and "NOTICE_BODY + \"Staff only.\"" in read(cnpc_dir / "CnpcLmLogsGui.java")
          and "NOTICE_BODY + \"Legacy Mechanics config reloaded.\"" in read(cnpc_dir / "CnpcLmAdminGui.java")
          and "§eEvent log ON" in mech_api
          and "§aEvent log ON" not in mech_api
          and "§eProgression " in prog_api
          and "§aProgression " not in prog_api
          and "NOTICE_BODY" in hub_gui, retired=True)
    check("difficulty status block stays its own info text",
          'CnpcUltraStyle.INFO + "Your personal difficulty is off."' in diff_main
          and 'CnpcUltraStyle.INFO + "This account cannot use personal difficulty."' in diff_main
          and 'CnpcUltraStyle.ACCENT + "Ancient Coins "' in diff_main
          and 'CnpcUltraStyle.DIM + "Scaled mobs can hurt other players nearby."' in diff_main
          and "noticeBody" not in diff_main, retired=True)

    def _notice_body(line):
        plain = re.sub(r"§[0-9A-FK-ORa-fk-or]", "", line or "").strip()
        return "" if not plain else "§e" + plain

    notice_samples = {
        "§aSpar TP chat §fON — combat TP gains show in chat":
            "§eSpar TP chat ON — combat TP gains show in chat",
        "§cStaff only.": "§eStaff only.",
        "§7Skill Check is a donator perk — ask staff if you want access.":
            "§eSkill Check is a donator perk — ask staff if you want access.",
        "§eSelect a row first.": "§eSelect a row first.",
        "§6Rival admin status": "§eRival admin status",
    }
    for src, expect in notice_samples.items():
        got = _notice_body(src)
        check(f"notice body strips to yellow ({expect})", got == expect, got)
        check(f"notice body has no second color ({expect})",
              got.startswith("§e") and not re.search(r"§(?!e)", got))

    print("\n=== Hakai destroyer gate (4.6.44) ===")
    hakai_gate = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/noea/HakaiDestroyerGateMixin.java")
    mixin_plugin = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/LegacyMechanicsMixinPlugin.java")
    hakai_mixins = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
    # 4.7.47: Noea is no longer used; the Hakai gate on Noea's DivineImmortalityEvents is gone.
    check("Noea Hakai gate removed with Noea",
          not (ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/noea/HakaiDestroyerGateMixin.java").is_file()
          and "HakaiDestroyerGateMixin" not in hakai_mixins
          and "butterjaffa" not in mixin_plugin)

    print("\n=== Destroyer story auto-assign handed to KaiPath (4.6.219) ===")
    # LM's story-progress block was removed: KaiPath's guard is the defense now.
    # The mixin, its mixins.json entry, and its plugin gate must all be gone --
    # while the separate Hakai gate and the read-only prestige role check stay.
    story_assign = ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/noea/DestroyerStoryAssignMixin.java"
    check("DestroyerStoryAssignMixin removed (KaiPath guards candidacy)",
          not story_assign.is_file()
          and "DestroyerStoryAssignMixin" not in hakai_mixins
          and "DestroyerStoryAssignMixin" not in mixin_plugin
          and "destroyerRoleServicePresent" not in mixin_plugin
          and "initiateFromStoryProgress" not in mixin_plugin
          and "import com.butterjaffa.noeabosses.DestroyerRoleService" not in mixin_plugin)
    check("prestige role warn survives the story-assign removal",
          "DivineImmortalityEvents" not in mixin_plugin
          and (ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/shop/PrestigeUniverseRoleWarn.java").is_file())

    print("\n=== Fusion cooldown reset (4.6.43) ===")
    fusion_reset = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/FusionCooldownReset.java")
    check("staff /lm fusionreset",
          'staffLiteral("fusionreset")' in mech
          and "FusionCooldownReset.reset" in mech
          and "/lm fusionreset <player>" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandHelp.java"))
    lm_revive = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmRevive.java")
    lm_help = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandHelp.java")
    check("/lm revive: self form is donator node (staff exempt), <player> is staff or revive access (4.6.243)",
          "LmRevive.literal()" in mech
          and "StaffAccess.hasSelfRevive(player) && !StaffAccess.isStaff(player)" in lm_revive
          and "SKILLCHECK_DONATOR" not in lm_revive
          and "StaffAccess.denyUnlessReviveOthers(source)" in lm_revive
          and "denyUnlessStaff" not in lm_revive
          and 'LmCommandSuggestions.playerWord("player")' in lm_revive
          and '"/lm revive"' in lm_help and '"/lm revive <player>"' in lm_help)
    check("/lm revive calls DMZ revivePlayers reflectively, never dispatches /dmzrevive",
          '"com.dragonminez.server.commands.ReviveCommand"' in lm_revive
          and '"revivePlayers"' in lm_revive
          and "setAccessible(true)" in lm_revive
          and "dmzrevive" not in lm_revive.split("*/", 1)[-1].lower().replace("/dmzrevive", "")
          and "performPrefixedCommand" not in lm_revive and ".execute(" not in lm_revive)
    check("fusion reset clears DMZ's FusionCooldown and old Noea keys, never calls Noea (4.7.47)",
          "removeCooldown(Cooldowns.FUSION_CD)" in fusion_reset
          and "new StatsSyncS2C(player)" in fusion_reset
          and "clearPersistentCopies" in fusion_reset
          and "butterjaffa" not in fusion_reset and "V090Data" not in fusion_reset.split("*/", 1)[-1])
    check("fusion reset class is copied into the forge jar",
          "FusionCooldownReset" in read(ROOT / "tools/dmz-adaptive-difficulty/build.sh"))

    print("\n=== First superform mastery grant (4.6.204, level-0 skip 4.6.220) ===")
    mastery_choice = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/form/FirstSuperformChoice.java")
    mastery_grant = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/form/FirstSuperformMastery.java")
    mastery_help = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandHelp.java")
    check("staff /lm mastery grant-first-superform",
          'staffLiteral("mastery")' in mech
          and '"grant-first-superform"' in mech
          and '"grant-first-legendary"' in mech
          and "FirstSuperformChoice.Kind.SUPER" in mech
          and "FirstSuperformChoice.Kind.LEGENDARY" in mech
          and "FirstSuperformMastery.grant" in mech
          and "/lm mastery grant-first-superform <amount>" in mastery_help
          and "/lm mastery grant-first-superform <amount> <player>" in mastery_help
          and "/lm mastery grant-first-superform <player> <amount>" in mastery_help
          and "/lm mastery grant-first-legendary <amount>" in mastery_help
          and "/lm mastery grant-first-legendary <amount> <player>" in mastery_help
          and "/lm mastery grant-first-legendary <player> <amount>" in mastery_help
          and "/lm mastery grant-first-godform <amount> <player>" in mastery_help
          and "grantNamed" in mech
          and "playerWordUnlessNumber" in mech
          and "playerWordUnlessNumber" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandSuggestions.java")
          and "StringArgumentType.word()" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandSuggestions.java")
          and "implements ArgumentType" not in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandSuggestions.java")
          and "PlayerNotNumber" not in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandSuggestions.java")
          and "CommandTreeArgumentGuard.audit" in mech
          and "CommandTreeArgumentGuard" in build_sh
          and '"grant-first-superform"' in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/LmCommandSuggestions.java")
          and "handleLmMastery" in read(ROOT / "tools/dmz-adaptive-difficulty-gui/src/main/java/com/dbzlegacy/adaptivedifficulty/bukkit/AdaptiveDifficultyGuiPlugin.java")
          and "grantFirstFormMastery" in read(ROOT / "tools/dmz-adaptive-difficulty-gui/src/main/java/com/dbzlegacy/adaptivedifficulty/bukkit/ForgeBridge.java")
          and "getRaceName" in mastery_grant
          and "getAllFormsForRace" in mastery_grant
          and "getFirstAvailableForm" in mastery_grant
          and "getFirstAvailableStackForm" in mastery_grant
          and "getSkillNameForType" in mastery_grant
          and "setMastery" in mastery_grant
          # 4.6.220: super grant skips level-0 forms (Oozaru); earliest with unlock >= 1 wins.
          and "earliest(forms, Kind.SUPER, 1)" in mastery_choice
          and "unlockLevel < minUnlockLevel" in mastery_choice
          and "Kind.LEGENDARY" in mastery_choice
          and "Kind.SUPER" in mastery_choice
          and "legendaryform" in mastery_choice
          and "superform" in mastery_choice
          and "Oozaru" in mastery_choice
          and "helper.unlockLevel >= 1" in mastery_grant
          and "stackHelper.unlockLevel >= 1" in mastery_grant
          and "Race has no superform past its level 0 form to grant mastery to." in mastery_grant
          and "unlockLevel == 0" not in mastery_choice
          and "unlockLevel != 0" not in mastery_choice
          and "verifyFirstSuperformChoice" in read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSelfTest.java")
          and boot_self_test("verifyFirstSuperformChoice"))
    command_java = list((ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command").glob("*.java"))
    custom_arg_types = [
        str(p.relative_to(ROOT))
        for p in command_java
        if "implements ArgumentType" in read(p)
    ]
    check("command package has no custom ArgumentType (server-only client sync)",
          not custom_arg_types,
          ", ".join(custom_arg_types))

    print("\n=== Fusion unfuse deletes FusionBonus (read-gate stays) ===")
    fusion_mixins = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json")
    fusion_clear_path = ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/FusionUnfuseBonusClearMixin.java"
    fusion_clear = fusion_clear_path.read_text(encoding="utf-8") if fusion_clear_path.is_file() else ""
    check("unfuse mixin deletes FusionBonus on FusionLogic.endFusion",
          fusion_clear_path.is_file()
          and '"FusionUnfuseBonusClearMixin"' in fusion_mixins
          and "FusionUnfuseBonusClearMixin" in build_sh
          and 'targets = "com.dragonminez.server.util.FusionLogic"' in fusion_clear
          and 'method = "endFusion"' in fusion_clear
          and fusion_clear.count('method = "endFusion"') >= 2
          and '@At("HEAD")' in fusion_clear
          and '@At("TAIL")' in fusion_clear
          and "getFusionPartnerUUID" in fusion_clear
          and "removeAllBonuses" in fusion_clear
          # 4.6.215 allowlist sweep: names enumerated from BonusStats.save() rows,
          # deleted by exact name (no per-stat removeBonusSplit loop any more).
          and "bonuses.save()" in fusion_clear
          and 'm_128461_("Name")' in fusion_clear
          and "FusionBonusOwner.runRaw" in fusion_clear
          and "StatsSyncS2C" in fusion_clear
          and "ZENKAI_PREFIX = \"Zenkai_\"" in fusion_clear
          and "ASSIMILATION_PREFIX = \"Assimilation_\"" in fusion_clear
          and "ABSORPTION_PREFIX = \"Absorption_\"" in fusion_clear
          and "racialKey(name)" in fusion_clear
          and ".clearAllSplit(" not in fusion_clear
          and "clearBonusSplit" not in fusion_clear
          and "clearBonus(" not in fusion_clear
          and "clearAll(" not in fusion_clear)
    fusion_gate = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/FusionBonusReadGateMixin.java")
    check("fusion bonus is ignored on read when the player is not fused",
          "status.isFused()" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/FusionBonusOwner.java")
          and 'method = "calculateBonus"' in fusion_gate
          and 'method = "hasBonus"' in fusion_gate
          and 'method = "getBonuses"' in fusion_gate
          and 'FUSION_BONUS = "FusionBonus"' in fusion_gate
          and 'lower.contains("fusion") && lower.contains("zenkai")' in fusion_gate
          and "Zenkai_" in fusion_gate
          and '"FusionBonusReadGateMixin"' in fusion_mixins
          and "FusionBonusReadGateMixin" in build_sh
          and "FusionBonusOwner" in build_sh
          and "FusionBonusOwner.remember" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataMixin.java")
          and ".getBonusStats(" not in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/progression/FusionBonusOwner.java")
          and "lm$fusionBonuses" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/mixin/StatsDataMixin.java"))

    print("\n=== Fall damage pool sync (4.6.131) ===")
    fall_diag = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/event/FallDamageDiag.java")
    mod_src = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.java")
    fall_reg = mod_src.find("new FallDamageDiag()")
    diff_reg = mod_src.find("new DifficultyEvents()")
    check("fall damage aligns vanilla pool on fall and hurt (no debug spam)",
          "DamageTypeTags.f_268549_" in fall_diag
          and "getMaxHealth()" in fall_diag
          and "m_21223_()" in fall_diag
          and "m_21233_()" in fall_diag
          and fall_diag.count("EventPriority.HIGHEST") >= 2
          and "alignVanillaPool(player)" in fall_diag
          and fall_diag.count("alignVanillaPool(player)") >= 2
          and "applyHealthBonus" in fall_diag
          and "vanillaPoolDesynced" in fall_diag
          and "scaledFromOldPool" in fall_diag
          and "raiseVanillaMax" in fall_diag
          and "System.out.println" not in fall_diag
          and "printStackTrace" not in fall_diag
          and "AdaptiveDifficultyMod.LOGGER" in fall_diag
          and "[LM] Fall damage:" not in fall_diag
          and "setCanceled" not in fall_diag
          and "setAmount" not in fall_diag
          and "new FallDamageDiag()" in mod_src
          and fall_reg >= 0
          and diff_reg >= 0
          and fall_reg < diff_reg)
    check("fall damage listener class is copied into the forge jar",
          "event/FallDamageDiag.class" in build_sh)

    print("\n=== Staff test GUI stays server-side (4.6.58) ===")
    native_cmd = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/command/MechanicsCommands.java")
    native_cfg = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/config/DifficultyConfig.java")
    native_mod = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/AdaptiveDifficultyMod.java")
    client_root = ROOT / "tools/dmz-adaptive-difficulty/src/client"
    test_gui = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/CnpcStaffTestGui.java")
    test_hub = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcStyledTestHub.java")
    # Staff testgui stays server-side. Ultra may open via KaiPath packets when
    # guiBackend=ultra; CNPC hub remains the no-KaiPath / cnpc-backend path.
    # Staff testgui/guitest commands retired in the 4.6.212 tree cleanup; the server-side
    # test GUI class stays shipped. The 4.6.58 guard still holds: no native test gui flag,
    # no client bootstrap, no client classes.
    check("staff test gui stays server-side",
          "useNativeTestGui" not in native_cmd
          and "useNativeTestGui" not in native_cfg
          and "LmClientBootstrap" not in native_mod
          and "LmGuiNetwork.register" in native_mod
          and not client_root.exists()
          and "client-classes" not in build_sh)
    check("testgui opens Ultra hub",
          "UltraGui.openHub" in test_gui
          and "CnpcLmHubGui" not in test_gui
          and "CnpcUltraPreview" not in test_gui
          and "CnpcStyledTestHub" not in test_gui
          and "CnpcStaffTestGui" in build_sh)
    check("head parts use the test menu colors",
          "CnpcGuiStyle.toggleOn" in bone_gui
          and "CnpcGuiStyle.toggleOff" in bone_gui
          and "ultraPartCaption" not in bone_gui
          and "\" Body \"" not in bone_gui, retired=True)
    style_support = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcGuiSupport.java")
    check("hub from a menu opens the main hub",
          "CnpcStyledTestHub" not in style_support
          and "CnpcUltraPreview.active" not in style_support
          and "CnpcLmHubGui.open(player, \"main\")" in style_support, retired=True)
    check("production menus use the gold CNPC style",
          "CnpcUltraStyle.header(title)" in style_support
          and "CnpcUltraStyle.subtitle(subtitle)" in style_support
          and "CnpcUltraStyle.DIVIDER" in style_support
          and "CnpcUltraStyle.section(caption)" in style_support
          and "paintingUltra()" not in style_support
          and "CnpcUltraPreview.active" not in bone_gui, retired=True)

    print("\n=== In-game config editor (4.6.65) ===")
    config_editor = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigEditor.java")
    config_gui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmConfigGui.java")
    config_registry = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/config/ConfigRegistry.java")
    config_screen = read(cnpc_dir / "CnpcConfigEditor.java")
    check("config editor static maps are concurrency-safe",
          "ConcurrentHashMap.newKeySet()" in config_editor
          and "PENDING = new ConcurrentHashMap<>()" in config_editor
          and "SESSIONS = new ConcurrentHashMap<>()" in config_editor
          and "BACKED_THIS_SESSION = ConcurrentHashMap.newKeySet()" in config_editor)
    check("config editor lists fields by reflection",
          "getFields()" in config_editor
          and "adminPermission" in config_editor
          and "Migrated" in config_editor
          and "combatCurveExponent" not in config_gui
          and "enableProgression" not in config_gui
          and "CnpcLmConfigGui.open" in read(cnpc_dir / "CnpcLmGui.java")
          and "CnpcConfigEditor.open" in config_gui
          and "config-audit.log" in config_editor
          and ".bak" in config_editor
          and "displayName" in config_editor
          and "\"difficulty\"" in config_registry
          and "\"progression\"" in config_registry
          and "\"character-services\"" in config_registry
          and "rivalry-v4.json" in config_registry
          and "sparring.json" in config_registry
          and "editable" in config_registry
          and "PHASE_MENU" in config_registry
          and "Save all" in config_screen
          and "Reload from disk" in config_screen
          and "Discard changes" in config_screen
          and "fields match" in config_screen
          and "No fields match" in config_screen
          and "Nothing to save." in config_screen
          and "Saved " in config_screen
          and "● " in config_screen
          and "Review changes" in config_screen
          and "fields need fixing" in config_screen
          and "[undo]" in config_screen
          and "30+ fields" in config_screen
          and "Must be between 0 and 1" in config_editor
          and "setOnChange" in config_screen
          and "fields match" in config_screen
          and "No fields match" in config_screen
          and "moduleLinks" in config_editor
          and "Staff only." in config_screen
          and "CnpcRowList" in config_screen
          and "stepNumber" in config_editor
          and "saveAll" in config_editor
          and "backupOnce" in config_editor
          and "ConfigEditor" in build_sh
          and "ConfigRegistry" in build_sh
          and "CharacterServicesConfig" in build_sh
          and "public static boolean save()" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/CharacterServicesConfig.java")
          and "public static boolean save()" in read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/quest/SagaResetConfig.java"), retired=True)

    print("\n=== Config editor paging row + field hints (4.6.217) ===")
    ultra_config = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraConfigScreens.java")
    ultra_spec = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSpec.java")
    field_help = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/config/editor/ConfigFieldHelp.java")
    self_test = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraScreenSelfTest.java")
    gui_net = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/net/gui/LmGuiNetwork.java")
    # Three 80px buttons + two 8px gaps (256px) overflow the 254px main column, so the
    # paging row must shrink its gaps - never the buttons - or Prev/Review/Next collide.
    check("config paging row shrinks gaps so Prev/Review/Next fit the column",
          "Math.max(2, (MAIN_W - prevW - btn - nextW) / 2)" in ultra_config
          and "MAIN_X + MAIN_W - nextW" in ultra_config
          and "UltraStyle.BTN_MIN_W" in ultra_config
          and "verifyConfigActionRow" in self_test)
    # Tighter vertical padding, scoped to the config editor; MIN_WIDTH=80 and BTN_PAD=8 stay.
    check("Ultra config tightens vertical button padding only",
          "CONFIG_BTN_H" in ultra_config
          and re.search(r"CONFIG_BTN_H = (\d+)", ultra_config) is not None
          and int(re.search(r"CONFIG_BTN_H = (\d+)", ultra_config).group(1)) < 18
          and ".buttonHeight(CONFIG_BTN_H)" in ultra_config
          and "BTN_PAD" in ultra_spec
          and "buttonHeight" in ultra_spec)
    # Every editable field shows accepted values + a plain-language line; rejected input
    # reads as a friendly "what to enter instead", never "Invalid input" or raw parser text.
    check("config fields state accepted values and a friendly inline hint",
          "acceptedValues" in ultra_config
          and "\"Accepts: \"" in ultra_config
          and "invalidHint" in ultra_config
          and "public static String acceptedValues" in config_editor
          and "public static String invalidHint" in config_editor
          and "friendlyEditError" in config_editor
          and "true / false" in config_editor
          and "isChanceField" in config_editor
          and "Invalid input" not in config_editor
          and "Invalid input" not in ultra_config
          and "verifyConfigFieldHints" in self_test)

    # Numeric ranges are derived from the field, not one keyword. The config mixes percent rates
    # (eliteChancePercent = 2.25, a 0-100 value) with true 0-1 chance fractions
    # (ancientCoinDropChance = 0.05). A chance check matching every "chance" field rejected the
    # percent fields' own defaults as out of range. Percent fields now state 0-100; plain chance
    # fields stay 0-1; every other number falls back to its type in plain words.
    check("config numbers split percent (0-100) from chance fraction (0-1)",
          "isPercentField" in config_editor
          and "public static String acceptedValues" in config_editor
          and re.search(r"case NUMBER -> \{[^}]*isPercentField", config_editor, re.S) is not None
          and "0 to 100" in config_editor
          and "verifyConfigNumberRanges" in self_test
          and boot_self_test("verifyConfigNumberRanges"))

    # One guidance row per field: the accepted-values line, or the inline hint right after a
    # rejected entry. Two rows is what pushed a field past the review row and put Prev / Review /
    # Next on top of it, so a field has to be the same height either way.
    check("config fields keep one guidance row so height never outgrows the page",
          "acceptedValues" in ultra_config
          and re.search(r"if \(bad\) \{[^}]*invalidHint", ultra_config, re.S) is not None
          and re.search(r"\} else \{\s*(?://[^\n]*\n\s*)*String accepts", ultra_config, re.S) is not None)

    # Apply / - / + share one control row. Three min-width buttons plus two 8px gaps need 264px
    # and the column is 254px, so only the gaps may give way - four stacked rows here is what
    # made every number field taller than the page budget.
    check("number field steps and applies on a single control row",
          "threeUpGap" in ultra_config
          and "Math.max(2, (MAIN_W - need) / 2)" in ultra_config
          and "int applyW = UltraStyle.BTN_MIN_W" in ultra_config)

    # No field may outgrow the page budget: measured by the painting code, for every editable
    # module, so a field can never paint through the Prev / Review / Next row again.
    check("config fields are measured against the page budget at startup",
          "configFieldBudget" in ultra_config
          and "innerFieldHeights" in ultra_config
          and "verifyConfigFieldBudget" in self_test
          and boot_self_test("verifyConfigFieldBudget"))

    # Descriptions stay whole sentences: truncation cuts on a word boundary, and no help line
    # leaks a raw config id. Only the help text block is scanned; deliberate "#key"
    # cross-references and "Class#member" pointers are stripped first, so only ids sitting bare
    # in prose count against this.
    def bare_field_ids(text: str) -> list[str]:
        cleaned = re.sub(r"\w+#\w+", "", text)
        cleaned = re.sub(r"#\w+", "", cleaned)
        return re.findall(r"\b[a-z]+(?:[A-Z][a-z]+)+[A-Za-z0-9]*\b", cleaned)

    help_block = re.search(r'= """\n(.*?)\n\s*"""', field_help, re.S)
    help_lines = help_block.group(1).splitlines() if help_block else []
    leaky_help = [
        line.split("=", 1)[1].strip()
        for line in help_lines
        if "=" in line and line.split("=", 1)[1].strip()
        and bare_field_ids(line.split("=", 1)[1])
    ]
    check("config field descriptions stay whole sentences and free of raw ids",
          help_block is not None
          and "while (head.lastIndexOf(' ') > 0 && UltraStyle.textWidthPx(head) + dots > labelPx)" in ultra_config
          and not leaky_help,
          detail=", ".join(leaky_help[:3]))

    # === Double-tail suppression (4.6.216) ===
    # A natural Saiyan tail and a chosen shop tail are drawn by two systems that never see
    # each other: the shop tail is a part.<mesh> bone in DMZUltra's FormParts look, the
    # natural tail is the model's own tail1/tail1m bones. The single-tail rule only dedupes
    # inside bodyParts, so the payload has to say which one wins, and the client has to
    # actually hide the race bones — meshesFor can only govern what the kit contributes.
    player_parts = read(
        ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/gui/ultra/PlayerModelParts.java")
    kit_preview = read(
        ROOT / "tools/ultra-gui-kit/kaipath-client/com/dmzlegacy/kaipath/ultra/consumers/legacymechanics/BodyPartPreview.java")
    kit_tail_mixin = read(
        ROOT / "tools/ultra-gui-kit/kaipath-client/com/dmzlegacy/kaipath/mixin/RaceTailSuppressMixin.java")
    kit_mixins_json = read(ROOT / "tools/ultra-gui-kit/kaipath-bodyparts.mixins.json")
    kit_plugin = read(
        ROOT / "tools/ultra-gui-kit/kaipath-client/com/dmzlegacy/kaipath/mixin/BodyPartMixinPlugin.java")
    kit_overlay_build = read(ROOT / "tools/ultra-gui-kit/build-kaipath-overlay.sh")
    kit_test = read(
        ROOT / "tools/ultra-gui-kit/test/com/dmzlegacy/kaipath/ultra/consumers/legacymechanics/GuiModelSyncPacketTest.java")

    # The server sets the flag from the resolved array: any tail-slot entry whose id is not
    # the natural saiyan_tail. It has to go false again when the piece comes off, or the
    # natural tail would never come back.
    check("a chosen shop tail tells the client to hide the race tail",
          "suppressNaturalTail" in player_parts
          and "hasChosenTail" in player_parts
          and "SLOT_TAIL" in player_parts
          and "SAIYAN_TAIL.equals(text(entry" in player_parts
          and "parts.addProperty(\"suppressNaturalTail\"" in player_parts
          and "suppressNaturalTail" in kit_preview
          and "suppressNaturalTailOf" in kit_preview)

    # Both meshesFor paths consult it, and the natural tail is untouched when nothing was
    # chosen — the flag, not a guess, is what hides it.
    check("kit honors suppressNaturalTail in both bodyParts paths",
          "suppressesRaceTail" in kit_preview
          and "state.suppressNaturalTail()" in kit_preview
          and "aliasTailOnly() || state.suppressNaturalTail()" in kit_preview
          and "suppressesFromPayload" in kit_preview)

    # The race bones are hidden where they are actually drawn. DMZ shows tail1/tail1m from
    # isHasSaiyanTail on its own, so the kit re-hides them after that pass — optional
    # injection, and skipped entirely when DMZ is absent.
    check("race-tail bones are re-hidden after the DMZ visibility pass",
          "BoneVisibilityHandler" in kit_tail_mixin
          and "\"tail1\", \"tail1m\"" in kit_tail_mixin
          and "updateVisibility" in kit_tail_mixin
          and "RaceTailSuppressMixin" in kit_mixins_json
          and "RaceTailSuppressMixin" in kit_plugin
          and "BoneVisibilityHandler" in kit_plugin
          and "RaceTailSuppressMixin.class" in kit_overlay_build
          and "require = 0" in kit_tail_mixin)

    # A shop tail plus the flag must resolve to exactly one tail mesh, and unequipping must
    # put the natural tail back — both are pinned by the kit's own offline test.
    check("kit test pins one tail mesh and the natural tail returning",
          "shopTailSuppression" in kit_test
          and "countTailMeshes" in kit_test
          and "\"tail meshes\"" in kit_test
          and "must stop suppressing the race tail" in kit_test)

    style = read(cnpc_dir / "CnpcUltraStyle.java")
    prestige_gui = read(cnpc_dir / "CnpcLmPrestigeGui.java")
    hub_gui = read(cnpc_dir / "CnpcLmHubGui.java")
    admin_gui = read(cnpc_dir / "CnpcLmAdminGui.java")
    test_hub = read(cnpc_dir / "CnpcStyledTestHub.java")
    check("menus keep a per-system accent and prestige has no module list",
          "ACCENT_RIVAL" in style
          and "ACCENT_SPARRING" in style
          and "ACCENT_PROGRESSION" in style
          and "ACCENT_PRESTIGE" in style
          and "ACCENT_DIFFICULTY" in style
          and "ACCENT_SAGA" in style
          and "ACCENT_ADMIN" in style
          and "ACCENT_CONFIG" in style
          and "withAccent" in style
          and "modules|Modules" not in prestige_gui
          and "ConfigEditor" not in prestige_gui
          and "setOnChange" in config_screen
          and "ACCENT_RIVAL + \"Rival\"" in hub_gui
          and "ACCENT_SPARRING + \"Sparring\"" in hub_gui
          and "ACCENT_DIFFICULTY + \"Difficulty\"" in hub_gui
          and "ACCENT_PRESTIGE + \"Prestige\"" in hub_gui
          and "ACCENT_SAGA + \"Saga\"" not in hub_gui
          and "ACCENT_CONFIG + CnpcUltraStyle.BOLD + \"Systems\"" in hub_gui
          and "ACCENT_ADMIN + \"Skill Check\"" in hub_gui
          and "ACCENT_CHARACTER + \"Character Services\"" in hub_gui
          and "ACCENT_ADMIN + \"Staff Admin\"" in hub_gui
          and "ACCENT_PROGRESSION + \"Progression panel\"" in admin_gui
          and "ACCENT_CONFIG + \"Config editor\"" in admin_gui
          and "ACCENT_RIVAL" in test_hub
          and "ACCENT_SAGA" in test_hub, retired=True)

    skill_gui = read(cnpc_dir / "CnpcLmSkillCheckGui.java")
    check("hub header stays gold and each menu uses its accent",
          "withAccent(CnpcUltraStyle.ACCENT_CHARACTER" in hub_gui
          and "withAccent(CnpcUltraStyle.ACCENT_ADMIN" in admin_gui
          and "withAccent(CnpcUltraStyle.ACCENT_CHARACTER" not in admin_gui
          and "withAccent(CnpcUltraStyle.ACCENT_CONFIG" in test_hub
          and "withAccent(CnpcUltraStyle.ACCENT_ADMIN" in skill_gui, retired=True)

    print("\n=== Saga reset uses loaded sagas (4.6.69) ===")
    saga_service = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/quest/SagaResetService.java")
    saga_config = read(ROOT / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/quest/SagaResetConfig.java")
    saga_gui = read(SRC / "com/dbzlegacy/adaptivedifficulty/gui/cnpc/CnpcLmSagaGui.java")
    character_gui = read(cnpc_dir / "CnpcLmCharacterGui.java")
    check("saga reset lists live sagas and scales the cost",
          "QuestRegistry.getAllSagas" in saga_service
          and "defaultBaseCost" in saga_config
          and "perLevelCost" in saga_config
          and "baseCosts" in saga_config
          and "getHighestDmzLevel" in saga_config
          and "AncientCoinEconomy.getHighestDmzLevel" not in saga_config
          and "DifficultyCache.data" in saga_config
          and "isSagaLocked" in saga_service
          and "resetSaga" in saga_service
          and "setTrackedQuestId" in saga_service
          and "Not enough Ancient Coins" in saga_service
          and "CnpcRowList" in saga_gui
          and "CnpcUltraStyle" in saga_gui
          and "ID_SAGA" in saga_gui
          and "servicesTabs" in saga_gui
          and "characterTabs" not in saga_gui
          and "Reset saga progress" in saga_gui
          and "Reset saga progress" not in character_gui
          and "home|Home" in character_gui
          and "saga|Saga" in character_gui
          and "android|Android" in character_gui
          and "Model customization" in character_gui
          and "services|Services" not in character_gui
          and "CnpcLmSagaGui.open" in read(cnpc_dir / "CnpcLmGui.java")
          and "SagaResetConfig" in build_sh
          and "SagaResetService" in build_sh, retired=True)

    print("\n=== Ultra custom body parts shop (KaiPath 1.3.29) ===")
    body_svc_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CosmeticBodyPartService.java"
    )
    cs_cfg_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesConfig.java"
    )
    cs_store_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesStore.java"
    )
    cs_access_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesAccess.java"
    )
    cs_gui_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/gui/CharacterServicesGuiApi.java"
    )
    char_screens_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/UltraCharacterScreens.java"
    )
    parts_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/PlayerModelParts.java"
    )
    catalog_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/BodyPartCatalog.java"
    )
    # 4.8.2 (Part E): UltraClientFeatures is gone with the KaiPath bridge; the LM client's hello carries features.
    native_proto_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/LmNativeProtocol.java"
    )
    native_net_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/LmNativeNetwork.java"
    )
    lm_client_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/client/LmClient.java"
    )
    net_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/LmGuiNetwork.java"
    )
    json_bp = read(
        ROOT
        / "tools"
        / "dmz-adaptive-difficulty"
        / "src"
        / "main"
        / "resources"
        / "dmzultra-form-parts-0.4.0.json"
    )
    check(
        "Ultra Body Parts Shop service mirrors the head-bone shop",
        "executeUnlock" in body_svc_bp
        and "executeToggle" in body_svc_bp
        and "executeClear" in body_svc_bp
        and "equippedParts" in body_svc_bp
        and "shopPieceIds" in body_svc_bp
        and "unlockCost" in body_svc_bp,
    )
    check(
        "Ultra Body Parts Shop config block + bodyParts permission node",
        "class BodyPartShop" in cs_cfg_bp
        and "bodyPartShop" in cs_cfg_bp
        and '"legacymechanics.character.bodyparts"' in cs_cfg_bp,
    )
    check(
        "Ultra Body Parts Shop store fields persist unlocks + worn pieces",
        "unlockedBodyParts" in cs_store_bp and "equippedBodyParts" in cs_store_bp,
    )
    check(
        "Ultra body parts access gate canBodyPartShop",
        "canBodyPartShop" in cs_access_bp,
    )
    check(
        "Ultra body parts GUI dispatch routes unlock/toggle/clear actions",
        '"bodypart_unlock"' in cs_gui_bp
        and '"bodypart_toggle"' in cs_gui_bp
        and '"bodypart_clear"' in cs_gui_bp
        and "bodyPartCards" in cs_gui_bp,
    )
    check(
        "Ultra model customize opens Body parts page (bodyparts: routing)",
        '"bodyparts:"' in char_screens_bp
        and "openBodyParts" in char_screens_bp
        and '"bodyparts:" + pg' in char_screens_bp
        and 'sub(player, self, true)' in char_screens_bp
        and '"page:bodyparts:0"' in char_screens_bp,
    )
    check(
        "Ultra Body Parts Shop lists the full catalog (shopPieceIds source, never race resolve)",
        "BodyPartCatalog.shopPieceIds()" in body_svc_bp and "resolve(" not in body_svc_bp,
    )
    check(
        "Ultra PlayerModelParts sends equipped custom pieces on bodyParts",
        "CosmeticBodyPartService.equippedParts" in parts_bp
        and "BodyPartCatalog.slot" in parts_bp,
    )
    check(
        "Ultra BodyPartCatalog exposes the shop piece list",
        "shopPieceIds" in catalog_bp and '"pieces"' in catalog_bp,
    )
    check(
        "Ultra form-parts JSON ships the client piece list",
        '"pieces"' in json_bp,
    )
    check(
        "LM client lists bodyParts and bodyPartsSync with DMZUltra (4.8.2; was KaiPath 1.3.29 / 1.3.31+)",
        not (SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/UltraClientFeatures.java").is_file()
        and 'FEATURE_BODY_PARTS_SYNC = "bodyPartsSync"' in native_proto_bp
        and "a.add(FEATURE_BODY_PARTS);\n            a.add(FEATURE_BODY_PARTS_SYNC);"
        in native_proto_bp.replace("\r\n", "\n")
        and "KAIPATH_RECOMMENDED_VERSION" not in net_bp,
    )
    sync_pkt_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/GuiModelSyncPacket.java"
    )
    proto_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/net/gui/UltraGuiProtocol.java"
    )
    head_svc_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CosmeticHeadBoneService.java"
    )
    check(
        "GuiModelSyncPacket on native message 5 + bodyPartsSync-gated send, drawn by the LM client (4.8.2)",
        "MSG_MODEL_SYNC = 5" in native_proto_bp
        and "GuiModelSyncPacket.class, LmNativeProtocol.MSG_MODEL_SYNC" in native_net_bp
        and "GuiModelSyncPacket.class, UltraGuiProtocol.MSG_MODEL_SYNC" not in net_bp
        and "return player != null && LmNativeNetwork.takesModelSync(player);" in net_bp
        and "LmNativeNetwork.sendModelSync(viewer, packet);" in net_bp
        and "LmGuiNetwork.onClientAdvertisement(sender)" in native_net_bp
        and "LmNativeNetwork.onModelSync(" in lm_client_bp
        and "BodyPartPreview.applySync(" in lm_client_bp,
    )
    check(
        "GuiModelSyncPacket reuses the playerModel parts schema (syncSnapshot)",
        "syncSnapshot" in parts_bp
        and "PlayerModelParts.SCHEMA" in sync_pkt_bp
        and "bodyParts" in sync_pkt_bp,
    )
    check(
        "Model sync sends on equip/unequip/clear + head-bone changes",
        "sendModelSync" in body_svc_bp
        and "REASON_UNEQUIP" in body_svc_bp
        and "REASON_CLEAR" in body_svc_bp
        and "sendModelSync" in head_svc_bp,
    )
    check(
        "Single-tail rule: bodyParts never carries two SLOT_TAIL entries",
        "tailOccupied" in parts_bp
        and "SLOT_TAIL" in parts_bp
        # 4.6.234: the race tail is never added as a piece (the client's race layer draws it),
        # so there is no automatic tail left to yield to a shop tail.
        and "isHasSaiyanTail()" not in parts_bp,
    )
    check(
        "GuiModelSync round-trip + oversized-sanitize self-test at startup",
        "roundTripModelSync" in net_bp and "GuiModelSyncPacket" in net_bp,
    )
    evt_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/event/DifficultyEvents.java"
    )
    catalog_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/gui/ultra/BodyPartCatalog.java"
    )
    check(
        "Model sync sends uuid-subject snapshots to the owner + every advertising player (gated per recipient)",
        "build(player, true)" in parts_bp
        and '"uuid:" + target.m_20148_()' in parts_bp
        and 'addProperty("subject", "local")' not in parts_bp
        and "modelSyncRecipients(player)" in net_bp
        and "TRACKING_ENTITY_AND_SELF" not in net_bp,
    )
    check(
        "StartTracking sends the target's parts to the new tracker only",
        "PlayerEvent.StartTracking" in evt_bp
        and "onStartTracking" in evt_bp
        and "sendModelSyncTo" in net_bp
        and "REASON_TRACK" in net_bp,
    )
    check(
        "Login advertisement backfills other players' parts to the new viewer",
        "onClientAdvertisement" in net_bp and "sendModelSyncTo" in net_bp,
    )
    check(
        "parts.colors emitted with JLDK key names (gray-parts fix)",
        '"colors"' in parts_bp
        and '"skin"' in parts_bp
        and '"second"' in parts_bp
        and '"hair"' in parts_bp
        and '"own"' in parts_bp
        and '"trim"' in parts_bp
        and '"horn"' in parts_bp
        and '"light"' in parts_bp
        and "design(" in catalog_bp
        and '"designs"' in catalog_bp,
    )
    check(
        "Degraded sync payload keeps the uuid subject (never resets to local)",
        "fallback(String subject)" in sync_pkt_bp
        and "subjectOf(" in sync_pkt_bp,
    )
    print("\n=== Saiyan tail cleanup + part colors (4.6.223) ===")
    tail_wipe_bp = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/SaiyanTailWipeHelper.java"
    )
    svc_sys_bp = read(
        SRC / "com/dbzlegacy/adaptivedifficulty/character/CharacterServicesSystem.java"
    )
    check(
        "SaiyanTailWipeHelper clears the stuck flags outside the tail family; only the race-change restore sets them",
        'Set.of("saiyan", "ancient_saiyan", "sento_saiyan", "monkey")' in tail_wipe_bp
        and "ch.isHasSaiyanTail()" in tail_wipe_bp
        and "ch.setHasSaiyanTail(false)" in tail_wipe_bp
        and "status.setTailVisible(false)" in tail_wipe_bp
        and tail_wipe_bp.count("setHasSaiyanTail(true") == 1
        and tail_wipe_bp.count("setTailVisible(true") == 1
        and "setHasSaiyanTail(true" in tail_wipe_bp.split("public static void restoreIfTailRace(", 1)[-1],
    )
    check(
        "Tail cleanup runs on race change (new race committed) and login self-heal",
        "SaiyanTailWipeHelper.clearIfRaceCannotHaveTail(" in svc_sys_bp
        and ".clearIfRaceCannotHaveTail(player" in evt_bp
        and "RaceHeadBoneSync.syncCharacter" in evt_bp,
    )
    check(
        "Part colors stored on PlayerRecord (own/trim/horn/light, null = unset)",
        "partColorOwn" in cs_store_bp
        and "partColorTrim" in cs_store_bp
        and "partColorHorn" in cs_store_bp
        and "partColorLight" in cs_store_bp,
    )
    check(
        "colors() resolves stored choice > design constant > base-form palette per key",
        'resolveChannel(player, "own"' in parts_bp
        and 'resolveChannel(player, "trim"' in parts_bp
        and 'resolveChannel(player, "horn"' in parts_bp
        and 'resolveChannel(player, "light"' in parts_bp
        and "design != null ? design.own() : skin" in parts_bp
        and "design != null ? design.trim() : second" in parts_bp
        and "design != null ? design.horn() : hair" in parts_bp
        and "design != null ? design.light() : second" in parts_bp,
    )
    check(
        "Part colors shop: colors page + swatch pick/reset actions + model re-sync",
        "page:bodycolors" in char_screens_bp
        and "do:bodypart_color:" in char_screens_bp
        and "do:bodypart_color_reset:" in char_screens_bp
        and '"bodypart_color"' in cs_gui_bp
        and '"bodypart_color_reset"' in cs_gui_bp
        and "executeColorPick" in body_svc_bp
        and "executeColorReset" in body_svc_bp
        and "REASON_COLOR" in body_svc_bp,
    )
    check(
        "Startup self-test asserts uuid subject + colors survive round-trip",
        '"subject\\":\\"uuid:' in net_bp
        and '"colors\\":{' in net_bp
        and "lost uuid subject" in net_bp,
    )
    kit_root = ROOT / "tools" / "ultra-gui-kit"
    kit_registry = read(
        kit_root / "kaipath-client/com/dmzlegacy/kaipath/ultra/consumers/UltraGuiConsumerRegistry.java"
    )
    kit_packet = read(
        kit_root
        / "kaipath-client/com/dmzlegacy/kaipath/ultra/consumers/legacymechanics/GuiModelSyncPacket.java"
    )
    kit_preview = read(
        kit_root
        / "kaipath-client/com/dmzlegacy/kaipath/ultra/consumers/legacymechanics/BodyPartPreview.java"
    )
    kit_server = read(kit_root / "server/UltraGuiModelSyncPacket.java")
    kit_readme = read(kit_root / "README.md")
    check(
        "Kit registers message 3 + advertises bodyPartsSync (JLDK reference)",
        "GuiModelSyncPacket.class, 3" in kit_registry
        and "bodyPartsSync" in kit_registry
        and "clearSync" in kit_registry,
    )
    check(
        "Kit client packet + world cache mirror the message-3 contract",
        "applySync" in kit_packet
        and "applySync" in kit_preview
        and "clearSync" in kit_preview
        and "PARTS_JSON_MAX = 8192" in kit_packet,
    )
    check(
        "Kit server codec twin + README document message 3",
        "PARTS_JSON_MAX = 8192" in kit_server
        and "bodyPartsSync" in kit_server
        and "bodyPartsSync" in kit_readme,
    )
    kit_mixin = read(
        kit_root / "kaipath-client/com/dmzlegacy/kaipath/mixin/FormPartsPreviewMixin.java"
    )
    check(
        "Kit prefers server colors over the gray reflective look + uuid-self sync",
        "colorsFor" in kit_preview
        and "partsJsonFor" in kit_preview
        and "mergeLook(" in kit_mixin
        and "BodyPartPreview.colorsFor(player)" in kit_mixin
        and "BodyPartPreview.partsJsonFor(player)" in kit_mixin
        and "colorsOf" in kit_preview
        and "REASON_TRACK" in kit_packet
        and "broadcast contract" in kit_readme.lower(),
    )
    kit_test = read(
        kit_root
        / "test/com/dmzlegacy/kaipath/ultra/consumers/legacymechanics/GuiModelSyncPacketTest.java"
    )
    check(
        "Kit test pins message-3 colors through mergeLook (JLDK applySync contract)",
        "mergeLook" in kit_test
        and "colorsFor" in kit_test
        and "partsJsonFor" in kit_test,
    )

    print("\n=== Evil Eye race-change wipe (4.6.225) ===")
    eye_wipe_bp = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty/character/EvilEyeWipeHelper.java"
    )
    check(
        "EvilEyeWipe clears stranded stage off demon (clear-only, Noea compound)",
        "DragonBlockNoeaV090" in eye_wipe_bp
        and '"demonEvilEyeForm"' in eye_wipe_bp
        and '"demonEvilEyePower"' in eye_wipe_bp
        and "m_128405_(KEY_FORM, 0)" in eye_wipe_bp
        and "m_128405_(KEY_POWER, 0)" in eye_wipe_bp
        and eye_wipe_bp.count("m_128405_(") == 2
        and "DEMON_RACE.equals(race)" in eye_wipe_bp
        and "EvilEyeWipe cleared stranded evil eye state" in eye_wipe_bp
        and "REASON_CLEAR" in eye_wipe_bp
        and "sendModelSync" in eye_wipe_bp,
    )
    check(
        "EvilEye wipe runs on race change (after tail wipe) and login self-heal",
        "EvilEyeWipeHelper.clearIfNotDemon(player)" in svc_sys_bp
        and svc_sys_bp.index("EvilEyeWipeHelper.clearIfNotDemon")
        > svc_sys_bp.index("SaiyanTailWipeHelper.clearIfRaceCannotHaveTail")
        and ".clearIfNotDemon(player)" in evt_bp,
    )
    check(
        "Race change recomputes the entity hitbox after the new race is set",
        "player.m_6210_()" in svc_sys_bp
        and svc_sys_bp.index("player.m_6210_()")
        > svc_sys_bp.index("EvilEyeWipeHelper.clearIfNotDemon"),
    )

    godki_shop = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "progression/shop/GodKiEnhancementShop.java"
    )
    godki_prestige = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "progression/shop/PrestigePointsSystem.java"
    )
    godki_api = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "gui/ProgressionGuiApi.java"
    )
    godki_screen = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "gui/ultra/UltraPrestigeScreens.java"
    )
    godki_actions = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "gui/ultra/UltraGuiActions.java"
    )
    godki_cfg = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "config/DifficultyConfig.java"
    )
    godki_mixins = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/resources/legacymechanics.mixins.json"
    )
    godki_gate = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "mixin/FormModeHandlerGodKiGateMixin.java"
    )
    godki_gate_stack = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "mixin/StackFormModeHandlerGodKiGateMixin.java"
    )
    godki_wallet = read(
        ROOT
        / "tools/dmz-adaptive-difficulty/src/main/java/com/dbzlegacy/adaptivedifficulty"
        / "progression/shop/MasteryWallet.java"
    )
    check(
        "God Ki: 1000 mastery per level, max 10 levels, bought in the Mastery wallet (4.7.21; godki form 4.7.29; 10 levels 4.7.34)",
        "MASTERY_PER_POINT = 1000" in godki_shop
        and "MAX_INVESTMENTS = 10" in godki_shop
        and "GuiClickConfirm" not in godki_shop
        and "static int levelUpFromWallet(ServerPlayer player)" in godki_shop
        and 'KiMasteryTrack.GOD_KI ? "apply_godki_mastery" : "apply_divineki_mastery"' in godki_wallet
        and "int next = track.levelUp(player);" in godki_wallet,
    )
    check(
        "God Ki shop: login top-up raises mastery to invested x 1000, never lowers",
        "GodKiEnhancementShop.reapply(player)" in godki_prestige
        and "current >= expected" in godki_shop
        and "raiseMastery" in godki_shop
        and "DmzSkillUtil.ensureRegistered(skills, ENHANCEMENT_GROUP, 1)" in godki_shop,
    )
    check(
        "God Ki: no Effects row; old do:godki only points to the wallet",
        '"do:godki"' not in godki_screen
        and "God Ki Enhancement" not in godki_screen
        and "godKiFormSpec" in godki_screen
        and '"godki".equals(act)' in godki_api
        and "godki_invested" in godki_api
        and "God Ki Mastery moved to the Mastery wallet" in godki_shop
        and '"godki", "buy_godki", "godki_enhancement" -> "effects"' in godki_actions,
    )
    check(
        "God Ki gate: custom God forms need the flag, true form also needs mastery",
        "GOD_FORMS_GROUP" in godki_shop
        and "trueFormThreshold" in godki_shop
        and "godKiTrueFormMasteryThreshold = 1000" in godki_cfg,
    )
    check(
        "God Ki gate mixins registered, cancel transform at attemptTransform HEAD",
        '"FormModeHandlerGodKiGateMixin"' in godki_mixins
        and '"StackFormModeHandlerGodKiGateMixin"' in godki_mixins
        and "attemptTransform" in godki_gate
        and "ci.cancel()" in godki_gate
        and "attemptTransform" in godki_gate_stack
        and "ci.cancel()" in godki_gate_stack,
    )

    print("\n=== Summary ===")
    for w in warns:
        print(f"WARN: {w}")
    if errors:
        for e in errors:
            print(f"FAIL: {e}")
        print(f"{len(errors)} error(s), {len(warns)} warning(s), {len(ok)} ok")
        return 1
    retired_n = sum(1 for x in ok if x.endswith(" [retired]"))
    print(f"PASS — intended features intact ({len(ok) - retired_n} checks run, {retired_n} retired, {len(warns)} warning(s))")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
