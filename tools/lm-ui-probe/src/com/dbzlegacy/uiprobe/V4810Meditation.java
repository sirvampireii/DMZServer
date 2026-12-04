package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoRoomEffects;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.progression.Momentum;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import com.dragonminez.common.config.ConfigManager;
import com.dragonminez.common.config.FormConfig;
import com.dragonminez.common.init.MainEffects;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.character.Character;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;

/**
 * LM 4.8.10 probe (test only): the mastery boost effect applies to Living World meditation mastery.
 *
 * <p>Needs the live Living World jar and DMZ Revamp on the rig. GRANT lines call Living World's own grant method
 * ({@code DMZTrainingBridge.gainActiveFormMastery}); SESSION and BREAKTHROUGH lines run a real {@code /meditate} session
 * on player ticks, moved to Transcendent through its own saved counters. Living World is called by reflection.
 *
 * <p>Lines: {@code V4810 <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V4810Meditation {
    private V4810Meditation() {}

    private record Step(int at, Runnable work) {}

    /** What one measured meditation window gave. */
    private record Window(double mastery, double tp, int stats, String fx) {}

    private static final String BRIDGE = "com.kunyo.dbzmeditation.DMZTrainingBridge";
    private static final double AMOUNT = 0.1;
    /** Five one-second mastery pulses and one 5-second TP reward. */
    private static final int WINDOW = 100;

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;
    private static ServerPlayer player;
    private static Consumer<String> note;
    private static DojoStore.Dojo dojo;
    private static Integer savedTier;
    private static int savedPrestige;
    private static GameType savedMode;
    private static String[] form;
    private static double startTp;
    private static int startStats;
    private static Window base;
    private static Window roll;

    private static void later(int ticks, Runnable r) {
        int last = STEPS.isEmpty() ? now : STEPS.peekLast().at();
        STEPS.add(new Step(last + ticks, r));
    }

    public static boolean tick(Runnable done) {
        if (STEPS.isEmpty()) {
            if (onDone != null) {
                Runnable r = onDone;
                onDone = null;
                r.run();
            }
            return false;
        }
        onDone = done;
        now++;
        while (!STEPS.isEmpty() && STEPS.peekFirst().at() <= now) {
            Step s = STEPS.pollFirst();
            try {
                s.work().run();
            } catch (Throwable t) {
                line("STEP error " + t, false, "");
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4810 step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V4810 " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    // ------------------------------------------------------------------ helpers

    private static StatsData data() {
        return DmzProgression.stats(player);
    }

    private static Character ch() {
        return data().getCharacter();
    }

    private static double mastery() {
        return ch().getFormMasteries().getMastery(form[0], form[1]);
    }

    private static double tp() {
        return data().getResources().getTrainingPointsExact();
    }

    private static int prestige(Integer set) throws Exception {
        Class<?> c = Class.forName("com.dmzrevamp.revamp.prestige.PrestigeSystem");
        if (set != null) {
            c.getMethod("setCount", StatsData.class, int.class).invoke(null, data(), set);
        }
        return (Integer) c.getMethod("count", StatsData.class).invoke(null, data());
    }

    private static double prestigeMult() throws Exception {
        return (Double) Class.forName("com.dmzrevamp.revamp.prestige.PrestigeSystem")
                .getMethod("masteryMultiplier", StatsData.class).invoke(null, data());
    }

    private static void clearFx() {
        player.m_21195_(MainEffects.MASTERY_GAIN.get());
        player.m_21195_(MainEffects.TP_GAIN.get());
    }

    /** A bought boost as the store gives it: 2x is amplifier 3. */
    private static void bought() {
        player.m_7292_(new MobEffectInstance(MainEffects.MASTERY_GAIN.get(), 12000, 3, false, true, true));
    }

    private static String fx() {
        MobEffectInstance m = player.m_21124_(MainEffects.MASTERY_GAIN.get());
        return m == null ? "no boost" : "amp " + m.m_19564_() + "/" + m.m_19557_() + "t";
    }

    private static boolean near(double got, double want) {
        return Math.abs(got - want) <= 1e-3 * Math.max(1e-3, Math.abs(want));
    }

    private static String f(double d) {
        return String.format(Locale.ROOT, "%.6f", d);
    }

    private static void at(double x, double y, double z) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        double[] w = DojoWorld.world(dojo.plot, x, y, z);
        DojoWorld.teleport(player, level, w[0], w[1], w[2], 0f);
    }

    /** Flight allowed, or vanilla kicks the probe player for floating while the dojo's chunks load on the client. */
    private static void fly(boolean on) {
        player.m_150110_().f_35936_ = on;
        player.m_150110_().f_35935_ = on;
        player.m_6885_();
    }

    private static void toRoom() {
        int[] b = DojoLayout.get().boxes.get(DojoCatalog.MEDITATION).get(0);
        at((b[0] + b[3]) / 2.0 + 0.5, DojoLayout.get().floorY, (b[2] + b[5]) / 2.0 + 0.5);
    }

    /** The yard of the same dojo, outside the meditation room. */
    private static void toYard() {
        at(59.5, DojoLayout.get().floorY, 105.5);
    }

    private static void hold() {
        if (!form[1].equals(ch().getActiveForm()) || !form[0].equals(ch().getActiveFormGroup())) {
            ch().setActiveForm(form[0], form[1]);
        }
        data().getResources().setCurrentEnergy(data().getMaxEnergy());
        player.m_21153_(player.m_21233_());
    }

    private static TreeSet<String> changed(Map<String, Double> a, Map<String, Double> b) {
        TreeSet<String> out = new TreeSet<>();
        b.forEach((k, v) -> {
            if (Math.abs(v - a.getOrDefault(k, 0.0)) > 1e-12) {
                out.add(k);
            }
        });
        return out;
    }

    /** Mastery one Living World grant of {@link #AMOUNT} adds to the active form. */
    private static double grant() throws Exception {
        hold();
        Method m = Class.forName(BRIDGE).getMethod("gainActiveFormMastery", ServerPlayer.class, double.class);
        double before = mastery();
        m.invoke(null, player, AMOUNT);
        return mastery() - before;
    }

    /** The form with the lowest ki drain (DMZ drops a form at 5% ki, and the probe's character is low level). */
    private static String findCheapForm(String race) {
        Map<String, FormConfig> groups = ConfigManager.getAllFormsForRace(race);
        String best = null;
        double drain = Double.MAX_VALUE;
        for (Map.Entry<String, FormConfig> g : groups.entrySet()) {
            if (g.getValue() == null || g.getValue().getForms() == null) {
                continue;
            }
            for (Map.Entry<String, FormConfig.FormData> e : g.getValue().getForms().entrySet()) {
                if (e.getValue() != null && e.getValue().getMaxMastery() >= 50.0
                        && e.getValue().getEnergyDrain() < drain) {
                    drain = e.getValue().getEnergyDrain();
                    best = g.getKey() + "|" + e.getKey();
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ run

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        STEPS.clear();
        now = 0;
        try {
            Class.forName(BRIDGE);
            Class.forName("com.dmzrevamp.revamp.prestige.PrestigeSystem");
        } catch (Throwable t) {
            note.accept("V4810 skipped: needs Living World and DMZ Revamp on the rig (" + t + ")");
            return;
        }
        try {
            savedMode = player.f_8941_.m_9290_();
            player.m_143403_(GameType.SURVIVAL);
            savedPrestige = prestige(null);
            String first = findCheapForm(ch().getRaceName());
            form = first == null ? null : first.split("\\|");
            if (form == null) {
                line("SETUP a form to train", false, "race " + ch().getRaceName());
                return;
            }
            ch().setActiveForm(form[0], form[1]);
            if (DojoService.dojoOf(player) == null) {
                DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            }
            dojo = DojoService.dojoOf(player);
            if (dojo == null) {
                line("SETUP a dojo", false, "");
                return;
            }
            savedTier = dojo.upgrades.get(DojoCatalog.MEDITATION);
            dojo.upgrades.put(DojoCatalog.MEDITATION, 2);
            dojo.builtSignature = "";
            DojoWorld.ensureBuilt(player.m_20194_(), dojo);
            DojoPlacer.finishNow();
            Momentum.clear(player);
            note.accept("V4810 SETUP form " + form[0] + "." + form[1] + " prestige " + savedPrestige
                    + ", tier-2 meditation room (1.5x)");
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            return;
        }
        fly(true);
        toYard();
        later(40, V4810Meditation::grants);
        session("SESSION no boost (baseline)", false, null, 1.0, false);
        session("SESSION bought 2x boost: 2x mastery, same TP", false, V4810Meditation::bought, 2.0, false);
        session("SESSION in the tier-2 meditation room: 1.5x mastery", true, null, 1.5, false);
        session("SESSION bought 2x in the meditation room: 2x, never 3x", true, V4810Meditation::bought, 2.0, false);
        session("BREAKTHROUGH no boost (baseline)", false, null, 1.0, true);
        session("BREAKTHROUGH bought 2x boost: its form mastery doubles, TP is the same", false,
                V4810Meditation::bought, 2.0, true);
        later(20, V4810Meditation::cleanup);
    }

    /** One grant each way, at prestige 0 and prestige 3: the boost multiplies on top of the prestige multiplier. */
    private static void grants() {
        double plain = 0;
        for (int count : new int[] {0, 3}) {
            try {
                prestige(count);
                double pm = prestigeMult();
                String at = "GRANT prestige " + count + " (x" + pm + ") ";
                toYard();
                clearFx();
                Map<String, Double> m0 = ch().getFormMasteries().entries();
                double b = grant();
                TreeSet<String> plainForms = changed(m0, ch().getFormMasteries().entries());
                if (count == 0) {
                    plain = b;
                }
                line(at + "no boost = baseline" + (count == 0 ? "" : " x prestige"),
                        b > 0 && near(b, plain * pm) && (count == 0 || pm > 1.0), f(b));
                Momentum.bank(player);
                double bank = grant();
                Momentum.clear(player);
                line(at + "banked Momentum does not count", near(bank, b), f(bank));
                bought();
                m0 = ch().getFormMasteries().entries();
                double two = grant();
                TreeSet<String> boostForms = changed(m0, ch().getFormMasteries().entries());
                line(at + "bought 2x = 2x baseline", near(two, 2 * b), f(two) + " " + fx());
                line(at + "only the forms an unboosted grant trains change", boostForms.equals(plainForms),
                        plainForms + " / " + boostForms);
                clearFx();
                toRoom();
                DojoRoomEffects.apply(player);
                double room = grant();
                line(at + "meditation room only = 1.5x", near(room, 1.5 * b), f(room) + " " + fx());
                clearFx();
                bought();
                DojoRoomEffects.apply(player);
                double both = grant();
                line(at + "bought 2x in the room = 2x, never 3x", near(both, 2 * b), f(both) + " " + fx());
                clearFx();
            } catch (Throwable t) {
                line("GRANT prestige " + count + " " + t, false, "");
            }
        }
        try {
            prestige(0);
        } catch (Throwable t) {
            line("GRANT reset " + t, false, "");
        }
    }

    /**
     * A real {@code /meditate} session at Transcendent: {@value #WINDOW} ticks with no breakthrough roll in them, or (with
     * {@code breakthrough}) 100 ticks around one roll that always hits.
     */
    private static void session(String what, boolean room, Runnable boost, double want, boolean breakthrough) {
        later(20, () -> {
            clearFx();
            if (room) {
                toRoom();
            } else {
                toYard();
            }
        });
        later(40, () -> {
            hold();
            if (boost != null) {
                boost.run();
            }
            PersistentDataAccess.get(player).m_128405_("dbzm_cooldown", 0);
            cmd("meditate start");
        });
        later(60, () -> {
            hold();
            CompoundTag d = PersistentDataAccess.get(player);
            d.m_128405_("dbzm_ticks", 20_000);
            d.m_128405_("dbzm_last_stage", 4);
            d.m_128405_("dbzm_reward_timer", 0);
            d.m_128405_("dbzm_tp_carry", 0);
            d.m_128405_("dbzm_lifetime_ticks", breakthrough ? 1150 : 10);
            chance(breakthrough ? 100.0 : 0.0);
            // Living World's own total of what its grants added (DMZ's passive form mastery is not in it).
            d.m_128347_("dbzm_session_mastery_gain", 0.0);
            startTp = tp();
            startStats = data().getStats().getTotalStats();
        });
        for (int i = 1; i < WINDOW; i++) {
            later(1, V4810Meditation::hold);
        }
        later(1, () -> {
            boolean on = PersistentDataAccess.get(player).m_128471_("dbzm_active")
                    && form[1].equals(ch().getActiveForm());
            Window w = new Window(PersistentDataAccess.get(player).m_128459_("dbzm_session_mastery_gain"), tp() - startTp, data().getStats().getTotalStats() - startStats, fx());
            cmd("meditate stop");
            String detail = "mastery " + f(w.mastery()) + ", TP " + f(w.tp()) + ", stat points " + w.stats() + ", "
                    + w.fx() + (on ? "" : ", session or form dropped");
            if (!breakthrough) {
                if (base == null) {
                    base = w;
                    line(what, on && w.mastery() > 0 && w.tp() > 0, detail);
                    return;
                }
                // The room sits in the dojo, whose training hall may raise TP; TP is compared outside it only.
                line(what, on && near(w.mastery(), want * base.mastery()) && (room || near(w.tp(), base.tp())), detail
                        + ", x" + f(w.mastery() / base.mastery()));
                return;
            }
            // The breakthrough's own mastery is 0.75 + 0.01 per stat point gained (at most 1.5) before racial and boost.
            double perUnit = base.mastery() / (5 * 0.1 / 60.0);
            double expect = want * (base.mastery() + perUnit * Math.min(1.5, 0.75 + 0.01 * w.stats()));
            if (roll == null) {
                roll = w;
            }
            line(what, on && w.stats() > 0 && near(w.mastery(), expect) && near(w.tp(), roll.tp()), detail + ", expected "
                    + f(expect));
        });
    }

    private static void cmd(String c) {
        player.m_20194_().m_129892_().m_230957_(player.m_20203_(), c);
    }

    /** Live rolls every 60 s at 100%; the rig sets the chance itself so a window has exactly one roll or none. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void chance(double percent) {
        try {
            Object server = Class.forName("com.kunyo.dbzmeditation.MeditationConfig").getField("SERVER").get(null);
            java.lang.reflect.Field f = server.getClass().getDeclaredField("statBreakthroughChancePercent");
            f.setAccessible(true);
            ((net.minecraftforge.common.ForgeConfigSpec.ConfigValue) f.get(server)).set(percent);
        } catch (Throwable t) {
            line("SETUP breakthrough chance " + t, false, "");
        }
    }

    private static void cleanup() {
        try {
            clearFx();
            prestige(savedPrestige);
            ch().clearActiveForm();
            if (savedTier == null) {
                dojo.upgrades.remove(DojoCatalog.MEDITATION);
            } else {
                dojo.upgrades.put(DojoCatalog.MEDITATION, savedTier);
            }
            dojo.builtSignature = "";
            DojoWorld.ensureBuilt(player.m_20194_(), dojo);
            DojoPlacer.finishNow();
            fly(false);
            player.m_143403_(savedMode);
        } catch (Throwable t) {
            note.accept("V4810 cleanup " + t);
        }
    }
}
