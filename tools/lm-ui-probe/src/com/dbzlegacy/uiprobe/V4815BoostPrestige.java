package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeCharacter;
import com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem;
import com.dbzlegacy.adaptivedifficulty.progression.tp.DeathTpPenalty;
import com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalBoostEffects;
import com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalMasteryBoost;
import com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalTpBoost;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import com.dragonminez.common.init.MainEffects;
import com.dragonminez.common.stats.StatsData;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * LM 4.8.15 probe (test only), fixes 9 and 10.
 *
 * <p>BOOST: the global TP and mastery boosts never downgrade or remove a stronger effect (a training-hall-shaped 3x
 * TP_GAIN, a meditation-shaped 2x MASTERY_GAIN, a personal one) on the pulse, at login, or at boost end; a weaker effect
 * is raised to the global level; when the room-shaped effect is gone the pulse puts the global level back; only the
 * boost's own effect comes off; the death TP penalty is never touched.
 *
 * <p>PRESTIGE: with a forced stat-reset failure (the server-side test hook) held, lifetime, level and stats are
 * unchanged and the reply says so; the used confirm token cannot run again; a fresh confirm then prestiges normally;
 * the chat path's next click after a failure is a fresh prompt. Lines: {@code V4815 <AREA> <what>: PASS|FAIL | detail}.
 * Boost state, effects, stats, held and lifetime are put back.
 */
public final class V4815BoostPrestige {
    private V4815BoostPrestige() {}

    private static Consumer<String> note;
    private static ServerPlayer player;

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        try {
            boosts();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 boosts", t);
            line("BOOST", "ran to the end", false, String.valueOf(t));
        }
        try {
            prestige();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 prestige", t);
            line("PRESTIGE", "ran to the end", false, String.valueOf(t));
        }
    }

    // ------------------------------------------------------------------ fix 9

    private static void boosts() throws Exception {
        MinecraftServer server = player.m_20194_();
        MobEffect tp = MainEffects.TP_GAIN.get();
        MobEffect mastery = MainEffects.MASTERY_GAIN.get();
        boolean tpWasOn = GlobalTpBoost.isActive();
        boolean masteryWasOn = GlobalMasteryBoost.isActive();
        if (tpWasOn || masteryWasOn) {
            line("BOOST", "no global boost running before the probe (skipped so a real boost is left alone)", false,
                    "tp " + tpWasOn + ", mastery " + masteryWasOn);
            return;
        }
        try {
            // --- TP: 1.5x global (amp 1) against a training-hall-shaped 3x (amp 7, 60 ticks) instance.
            clear(tp, GlobalBoostEffects.TP_KEY);
            GlobalTpBoost.startBoostMinutes(null, 1.5, 30, "probe");
            line("BOOST", "a 1.5x global TP boost puts its own effect on", amp(tp) == 1
                    && GlobalBoostEffects.isOurs(player, tp, GlobalBoostEffects.TP_KEY), effectText(tp));
            MobEffectInstance hall = new MobEffectInstance(tp, 60, 7, false, true, true);
            player.m_21195_(tp);
            player.m_7292_(hall);
            GlobalTpBoost.pulse(server, 20);
            line("BOOST", "the pulse leaves a 3x training-hall TP effect alone (no downgrade)",
                    player.m_21124_(tp) == hall && amp(tp) == 7, effectText(tp));
            GlobalTpBoost.onLogin(player);
            line("BOOST", "login during the boost leaves the 3x effect alone", player.m_21124_(tp) == hall,
                    effectText(tp));
            player.m_21195_(tp);   // the hall effect ran out (the player left the room)
            GlobalTpBoost.pulse(server, 20);
            line("BOOST", "after the hall effect is gone the pulse puts the global 1.5x back", amp(tp) == 1
                    && GlobalBoostEffects.isOurs(player, tp, GlobalBoostEffects.TP_KEY), effectText(tp));
            player.m_21195_(tp);
            player.m_7292_(new MobEffectInstance(tp, 72_000, 0, false, true, true));
            GlobalTpBoost.pulse(server, 20);
            line("BOOST", "a weaker personal TP effect (1.25x) is raised to the global 1.5x", amp(tp) == 1,
                    effectText(tp));
            MobEffectInstance personal = new MobEffectInstance(tp, 72_000, 7, false, true, true);
            player.m_21195_(tp);
            player.m_7292_(personal);
            GlobalTpBoost.pulse(server, 20);
            unlockEnd(GlobalTpBoost.class);
            GlobalTpBoost.endBoost(false);
            line("BOOST", "boost end leaves a stronger personal TP effect on", player.m_21124_(tp) == personal,
                    effectText(tp));

            // Own effect comes off at the end; a leftover of its own comes off at login, a personal one stays.
            clear(tp, GlobalBoostEffects.TP_KEY);
            GlobalTpBoost.startBoostMinutes(null, 1.5, 30, "probe");
            unlockEnd(GlobalTpBoost.class);
            GlobalTpBoost.endBoost(false);
            line("BOOST", "boost end removes the boost's own TP effect", player.m_21124_(tp) == null, effectText(tp));
            GlobalBoostEffects.apply(player, tp, GlobalBoostEffects.TP_KEY, 1, 72_000);   // a leftover of its own
            GlobalTpBoost.onLogin(player);
            line("BOOST", "login after the boost ended strips the boost's own leftover", player.m_21124_(tp) == null,
                    effectText(tp));
            player.m_7292_(new MobEffectInstance(tp, 72_000, 1, false, true, true));
            GlobalTpBoost.onLogin(player);
            line("BOOST", "login after the boost ended keeps a personal TP effect it never granted", amp(tp) == 1,
                    effectText(tp));

            // Death penalty: never touched by the pulse or the end.
            clear(tp, GlobalBoostEffects.TP_KEY);
            PersistentDataAccess.putLong(player, DeathTpPenalty.KEY, System.currentTimeMillis() + 60_000L);
            player.m_7292_(new MobEffectInstance(tp, 1_200, DeathTpPenalty.PENALTY_AMPLIFIER, false, true, true));
            GlobalTpBoost.startBoostMinutes(null, 1.5, 30, "probe");
            GlobalTpBoost.pulse(server, 20);
            boolean kept = amp(tp) == DeathTpPenalty.PENALTY_AMPLIFIER;
            unlockEnd(GlobalTpBoost.class);
            GlobalTpBoost.endBoost(false);
            line("BOOST", "the death TP penalty is never replaced or removed by the global boost",
                    kept && amp(tp) == DeathTpPenalty.PENALTY_AMPLIFIER, effectText(tp));
            PersistentDataAccess.get(player).m_128473_(DeathTpPenalty.KEY);
            clear(tp, GlobalBoostEffects.TP_KEY);

            // --- Mastery: 1.5x global against a meditation-shaped 2x (amp 3) instance.
            clear(mastery, GlobalBoostEffects.MASTERY_KEY);
            GlobalMasteryBoost.startBoostMinutes(null, 1.5, 30, "probe");
            MobEffectInstance room = new MobEffectInstance(mastery, 60, 3, false, true, true);
            player.m_21195_(mastery);
            player.m_7292_(room);
            GlobalMasteryBoost.pulse(server, 20);
            GlobalMasteryBoost.onLogin(player);
            line("BOOST", "the mastery pulse and login leave a 2x meditation effect alone",
                    player.m_21124_(mastery) == room && amp(mastery) == 3, effectText(mastery));
            player.m_21195_(mastery);
            GlobalMasteryBoost.pulse(server, 20);
            line("BOOST", "leaving meditation returns to the global mastery level", amp(mastery) == 1
                    && GlobalBoostEffects.isOurs(player, mastery, GlobalBoostEffects.MASTERY_KEY), effectText(mastery));
            MobEffectInstance strong = new MobEffectInstance(mastery, 72_000, 3, false, true, true);
            player.m_21195_(mastery);
            player.m_7292_(strong);
            unlockEnd(GlobalMasteryBoost.class);
            GlobalMasteryBoost.endBoost(false);
            line("BOOST", "mastery boost end leaves a stronger personal effect on", player.m_21124_(mastery) == strong,
                    effectText(mastery));
            clear(mastery, GlobalBoostEffects.MASTERY_KEY);
            GlobalMasteryBoost.startBoostMinutes(null, 1.5, 30, "probe");
            unlockEnd(GlobalMasteryBoost.class);
            GlobalMasteryBoost.endBoost(false);
            line("BOOST", "mastery boost end removes its own effect", player.m_21124_(mastery) == null,
                    effectText(mastery));
        } finally {
            if (GlobalTpBoost.isActive()) {
                unlockEnd(GlobalTpBoost.class);
                GlobalTpBoost.endBoost(false);
            }
            if (GlobalMasteryBoost.isActive()) {
                unlockEnd(GlobalMasteryBoost.class);
                GlobalMasteryBoost.endBoost(false);
            }
            PersistentDataAccess.get(player).m_128473_(DeathTpPenalty.KEY);
            clear(tp, GlobalBoostEffects.TP_KEY);
            clear(mastery, GlobalBoostEffects.MASTERY_KEY);
        }
    }

    private static void clear(MobEffect effect, String key) {
        player.m_21195_(effect);
        PersistentDataAccess.get(player).m_128473_(key);
    }

    private static int amp(MobEffect effect) {
        MobEffectInstance cur = player.m_21124_(effect);
        return cur == null ? Integer.MIN_VALUE : cur.m_19564_();
    }

    private static String effectText(MobEffect effect) {
        MobEffectInstance cur = player.m_21124_(effect);
        return cur == null ? "no effect" : "amp " + cur.m_19564_() + ", " + cur.m_19557_() + " ticks";
    }

    /** The boost end has a 5-second debounce; the probe ends several boosts in a row. */
    private static void unlockEnd(Class<?> boost) throws Exception {
        Field f = boost.getDeclaredField("END_LOCK");
        f.setAccessible(true);
        ((AtomicLong) f.get(null)).set(0L);
    }

    // ------------------------------------------------------------------ fix 10

    private static final String[] PRESTIGE_KEYS = {"prestige_total_completed", "prestige_total_staff_override",
            "lm_prestige_held", "lm_prestige_confirm_until"};

    private static void prestige() throws Exception {
        StatsData data = DmzProgression.stats(player);
        StatsData statsWas = new StatsData((net.minecraft.world.entity.player.Player) player);
        statsWas.copyFrom(data);   // a copy: DMZ's NBT load rebuilds form skills, so it is not an exact restore
        com.dragonminez.common.stats.skills.Skills skillsWas = new com.dragonminez.common.stats.skills.Skills();
        skillsWas.copyFrom(data.getSkills());   // StatsData.copyFrom also rebuilds them; Skills.copyFrom is exact
        CompoundTag root = PrestigeCharacter.root(player);
        CompoundTag keysWas = new CompoundTag();
        for (String k : PRESTIGE_KEYS) {
            if (root.m_128441_(k)) {
                keysWas.m_128365_(k, root.m_128423_(k).m_6426_());
            }
        }
        int heldWas = PrestigeSystem.getHeld(player);
        try {
            PrestigeSystem.setHeldPublic(player, 0);
            PrestigeSystem.setCompletedPublic(player, 0);
            int required = PrestigeSystem.requiredLevel(player);
            if (!raiseLevel(data, required)) {
                line("PRESTIGE", "the probe player reaches the prestige level", false,
                        "level " + data.getLevel() + ", needs " + required);
                return;
            }
            int level = data.getLevel();
            CompoundTag statsBefore = data.save().m_6426_();

            // Forced reset failure through the menu path.
            PrestigeSystem.testFailNextReset(true);
            String token = PrestigeSystem.armGuiConfirm(player);
            String reply = PrestigeSystem.confirmFromGui(player, token);
            line("PRESTIGE", "a failed stat reset grants nothing: held, lifetime and level unchanged",
                    PrestigeSystem.getHeld(player) == 0 && PrestigeSystem.getCompleted(player) == 0
                            && data.getLevel() == level,
                    "held " + PrestigeSystem.getHeld(player) + ", lifetime " + PrestigeSystem.getCompleted(player)
                            + ", level " + data.getLevel() + " (was " + level + ")");
            java.util.List<String> diff = new java.util.ArrayList<>();
            diffTags("", statsBefore, data.save(), diff);
            line("PRESTIGE", "the stats are exactly what they were before the confirm", diff.isEmpty(),
                    diff.isEmpty() ? "identical NBT (list order ignored)" : diff.size() + " differ: "
                            + String.join("; ", diff.subList(0, Math.min(12, diff.size()))));
            line("PRESTIGE", "the reply says it failed and nothing was taken (no success summary)",
                    reply.contains("didn't go through") && reply.contains("nothing was taken")
                            && !reply.contains("Lifetime prestiges"), plain(reply));
            String replay = PrestigeSystem.confirmFromGui(player, token);
            line("PRESTIGE", "the used confirm token cannot run a prestige again",
                    replay.contains("expired") && PrestigeSystem.getHeld(player) == 0, plain(replay));

            // Fresh attempt behaves like a first one and succeeds.
            String good = PrestigeSystem.armGuiConfirm(player);
            String ok = PrestigeSystem.confirmFromGui(player, good);
            line("PRESTIGE", "a fresh confirm after the failure prestiges normally (held 1, lifetime 1, level reset)",
                    PrestigeSystem.getHeld(player) == 1 && PrestigeSystem.getCompleted(player) == 1
                            && data.getLevel() < required && ok.contains("Lifetime prestiges"),
                    "held " + PrestigeSystem.getHeld(player) + ", lifetime " + PrestigeSystem.getCompleted(player)
                            + ", level " + data.getLevel() + " | " + plain(ok));
            String again = PrestigeSystem.confirmFromGui(player, good);
            line("PRESTIGE", "replaying the successful click does nothing", again.contains("expired")
                    && PrestigeSystem.getHeld(player) == 1, plain(again));
            String missing = PrestigeSystem.confirmFromGui(player, "");
            line("PRESTIGE", "a confirm without the page's token does nothing", missing.contains("expired")
                    && PrestigeSystem.getHeld(player) == 1, plain(missing));

            // Chat path: prompt, forced failure on the confirm, next click is a fresh prompt.
            PrestigeSystem.setHeldPublic(player, 0);
            PrestigeSystem.setCompletedPublic(player, 0);
            if (raiseLevel(data, PrestigeSystem.requiredLevel(player))) {
                PrestigeSystem.confirmOrPrompt(player);
                PrestigeSystem.testFailNextReset(true);
                String chatFail = PrestigeSystem.confirmOrPrompt(player);
                String next = PrestigeSystem.confirmOrPrompt(player);
                line("PRESTIGE", "chat confirm: a failed reset grants nothing and the next click is a fresh prompt",
                        chatFail.contains("didn't go through") && next.contains("Prestige now?")
                                && PrestigeSystem.getHeld(player) == 0,
                        plain(chatFail) + " | " + plain(next));
            }
        } finally {
            PrestigeSystem.testFailNextReset(false);
            data.copyFrom(statsWas);
            data.getSkills().copyFrom(skillsWas);
            for (String k : PRESTIGE_KEYS) {
                root.m_128473_(k);
                if (keysWas.m_128441_(k)) {
                    root.m_128365_(k, keysWas.m_128423_(k).m_6426_());
                }
            }
            PrestigeSystem.pushHeldToCap(player);
            com.dragonminez.common.network.NetworkHandler.sendToTrackingEntityAndSelf(
                    new com.dragonminez.common.network.S2C.StatsSyncS2C(player), player);
            line("PRESTIGE", "held put back", PrestigeSystem.getHeld(player) == heldWas, String.valueOf(heldWas));
        }
    }

    /** Every path where two NBT trees differ (missing keys, different values), with both values. */
    private static void diffTags(String path, net.minecraft.nbt.Tag a, net.minecraft.nbt.Tag b, java.util.List<String> out) {
        if (a instanceof CompoundTag ca && b instanceof CompoundTag cb) {
            java.util.Set<String> keys = new java.util.TreeSet<>(ca.m_128431_());
            keys.addAll(cb.m_128431_());
            for (String k : keys) {
                diffTags(path.isEmpty() ? k : path + "." + k, ca.m_128423_(k), cb.m_128423_(k), out);
            }
            return;
        }
        // DMZ keeps skills (and other lists) in a map: a loaded map writes its list back in another order. The order
        // means nothing, so lists compare as multisets; any entry present on one side only is reported.
        if (a instanceof net.minecraft.nbt.ListTag la && b instanceof net.minecraft.nbt.ListTag lb) {
            java.util.List<net.minecraft.nbt.Tag> rest = new java.util.ArrayList<>(lb);
            java.util.List<String> gone = new java.util.ArrayList<>();
            for (net.minecraft.nbt.Tag t : la) {
                if (!rest.remove(t)) {
                    gone.add(clip(t));
                }
            }
            if (!gone.isEmpty() || !rest.isEmpty()) {
                out.add(path + " lost " + gone + " gained " + rest.stream().map(V4815BoostPrestige::clip).toList());
            }
            return;
        }
        if (a == null || b == null || !a.equals(b)) {
            out.add(path + " was " + clip(a) + " now " + clip(b));
        }
    }

    private static String clip(net.minecraft.nbt.Tag t) {
        String s = String.valueOf(t);
        return s.length() > 80 ? s.substring(0, 80) + "..." : s;
    }

    /** Raise the main stats until DMZ's level reaches {@code required}. */
    private static boolean raiseLevel(StatsData data, int required) {
        var s = data.getStats();
        int v = Math.max(1000, s.getStrength());
        for (int i = 0; i < 24 && data.getLevel() < required; i++) {
            v = (int) Math.min(Integer.MAX_VALUE / 8L, v * 2L);
            s.setStrength(v);
            s.setStrikePower(v);
            s.setResistance(v);
            s.setVitality(v);
            s.setKiPower(v);
            s.setEnergy(v);
        }
        return data.getLevel() >= required;
    }

    private static String plain(String s) {
        return s == null ? "" : s.replaceAll("§.", "").replace('\n', ' ');
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4815 " + area + " " + what + ": " + (ok ? "PASS" : "FAIL") + " | " + detail);
    }
}
