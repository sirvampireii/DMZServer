package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.dojo.PracticeSpar;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.PracticeSparScreen;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

/**
 * LM 4.8.9 probe (test only): the practice shadow can't die and only fights its own player.
 *
 * <p>(1) A lethal hit on the shadow at 25 / 50 / 75 / 100% heals it to full, the bout goes on and no result opens; a
 * death by another path (die) does the same. (3) The shadow knocking out the player is the shadow's win and ends it.
 * (4) Stopping mid-bout doesn't count. (2 + B) A real 5-minute bout to the clock with damage both ways and a second
 * player standing beside the ring: it counts (+1 friendly spar, Sparring Home's line moves); the shadow's target is its
 * player on every tick; forced retargets onto the bystander and a revenge memory of them are overridden at once; the
 * bystander takes no damage from the shadow (melee, ki, a ki blast with no causing entity); the shadow still lands hits
 * on its player within 10 s on its own. (5) The shadow is gone after every end. (6) The practice page (idle, running,
 * result) fits 300 px (kept for the GUI 3 and 4 screenshots).
 *
 * <p>Lines: {@code V489 PRACTICE <AREA> <what>: PASS|FAIL | detail}.
 */
public final class V489Practice {
    private V489Practice() {}

    private record Step(int at, Runnable work) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int now;
    private static Runnable onDone;

    private static ServerPlayer player;
    private static Consumer<String> note;
    private static BiConsumer<String, List<GuiOpenPacket>> keep;
    private static ServerPlayer bystander;
    private static final List<String> madeDojos = new ArrayList<>();
    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();
    private static GameType savedMode;
    private static boolean savedHud;
    private static int savedUnranked;

    // The long bout's watch: every tick while on.
    private static boolean watching;
    private static int ticksWatched;
    private static int ticksOff;
    private static int ticksNull;
    private static String offWho = "";
    private static boolean scripted;
    private static int byAttempts;
    private static int byScriptedAttempts;
    private static double byDamage;
    private static String byWhat = "";
    private static boolean listening;
    private static double lastLiveTp;

    private static void later(int ticks, Runnable r) {
        int last = STEPS.isEmpty() ? now : STEPS.peekLast().at();
        STEPS.add(new Step(last + ticks, r));
    }

    /** UiProbe calls this every server tick; true while steps remain. {@code done} runs once at the end. */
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
        if (watching) {
            watchTick();
        }
        while (!STEPS.isEmpty() && STEPS.peekFirst().at() <= now) {
            Step s = STEPS.pollFirst();
            try {
                s.work().run();
            } catch (Throwable t) {
                line("STEP error " + t, false, "");
                org.slf4j.LoggerFactory.getLogger("uiprobe").error("v489 practice step", t);
            }
        }
        return true;
    }

    private static void line(String what, boolean ok, String detail) {
        note.accept("V489 PRACTICE " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    // ------------------------------------------------------------------ helpers

    @SuppressWarnings("unchecked")
    private static void online(MinecraftServer server, ServerPlayer p, boolean on) throws Exception {
        java.lang.reflect.Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11196_");
        f.setAccessible(true);
        List<ServerPlayer> list = (List<ServerPlayer>) f.get(server.m_6846_());
        java.lang.reflect.Field g = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11197_");
        g.setAccessible(true);
        Map<UUID, ServerPlayer> by = (Map<UUID, ServerPlayer>) g.get(server.m_6846_());
        if (on) {
            if (!list.contains(p)) {
                list.add(p);
            }
            by.put(p.m_20148_(), p);
        } else {
            list.remove(p);
            by.remove(p.m_20148_());
        }
    }

    /** The level's own player list, so mob AI looking for the nearest player sees the bystander. */
    @SuppressWarnings("unchecked")
    private static void inLevel(ServerLevel level, ServerPlayer p, boolean on) throws Exception {
        java.lang.reflect.Field f = ServerLevel.class.getDeclaredField("f_8546_");
        f.setAccessible(true);
        List<ServerPlayer> list = (List<ServerPlayer>) f.get(level);
        if (on) {
            if (!list.contains(p)) {
                list.add(p);
            }
        } else {
            list.remove(p);
        }
    }

    /**
     * A bystander that can be hurt: a fake player is invulnerable to everything, so this one is not (it takes damage
     * through the real path, which is what the probe watches).
     */
    private static ServerPlayer hurtableFake(ServerLevel level, String name) throws Exception {
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe489p:" + name).getBytes(StandardCharsets.UTF_8)), name);
        ServerPlayer p = new net.minecraftforge.common.util.FakePlayer(level, gp) {
            @Override
            public boolean m_6673_(DamageSource source) {
                return false;
            }
        };
        p.m_150110_().f_35934_ = false;
        // ServerPlayer.spawnInvulnerableTime (60 ticks) only counts down in tick(), which a fake player never runs: without
        // this every hit on the bystander is dropped before any attack event fires.
        java.lang.reflect.Field spawnInv = ServerPlayer.class.getDeclaredField("f_8921_");
        spawnInv.setAccessible(true);
        spawnInv.setInt(p, 0);
        online(level.m_7654_(), p, true);
        return p;
    }

    private static List<GuiOpenPacket> seen(List<GuiOpenPacket> got) {
        if (got != null) {
            SEEN.addAll(got);
        }
        return got;
    }

    private static GuiOpenPacket open(String screen, String page) {
        return last(seen(UltraScreenSpec.captureSends(() -> UltraGui.open(player, screen, page))));
    }

    private static GuiOpenPacket click(String screen, String page, String actionId) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        return last(seen(UltraScreenSpec.captureSends(
                () -> UltraGuiActions.dispatch(player, screen, actionId, args.toString()))));
    }

    private static GuiOpenPacket shot(String tag, GuiOpenPacket g) {
        if (g != null && keep != null) {
            keep.accept("v489practice " + tag, List.of(g));
        }
        return g;
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static String page(GuiOpenPacket p) {
        return p == null ? "none" : p.screenId() + "|" + p.pageId();
    }

    private static List<String> lines(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
            out.add(el.isJsonPrimitive() ? el.getAsString().replaceAll("§.", "").trim() : "");
        }
        return out;
    }

    private static String text(GuiOpenPacket p) {
        return p == null ? "" : String.join(" ", lines(p)).replace("\\u0027", "'");
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return text(p).contains(t);
    }

    private static double tp(ServerPlayer p) {
        return DmzProgression.stats(p).getResources().getTrainingPointsExact();
    }

    private static int unranked() {
        return BoardSpar.unranked(player.m_20148_());
    }

    private static void setUnranked(int n) {
        DojoStore.get().player(player.m_20148_().toString(), player.m_7755_().getString()).unrankedSpars = n;
        DojoStore.get().markDirty();
    }

    private static PracticeSpar.Practice pr() {
        return PracticeSpar.practice(player.m_20148_());
    }

    private static LivingEntity dummy(PracticeSpar.Practice pr) {
        LivingEntity d = pr == null ? null : pr.dummyRef;
        return d != null && !d.m_213877_() && d.m_6084_() ? d : null;
    }

    private static boolean noShadowLeft(UUID dummyId) {
        ServerLevel level = DojoWorld.level(player.m_20194_());
        if (level == null) {
            return false;
        }
        Entity e = dummyId == null ? null : level.m_8791_(dummyId);
        if (e != null && e.m_6084_() && !e.m_213877_()) {
            return false;
        }
        for (Entity x : level.m_8583_()) {
            if (com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess.flag(x, PracticeSpar.TAG) && x.m_6084_()) {
                return false;
            }
        }
        return true;
    }

    /** A melee-style hit through the real damage path. */
    private static void hit(LivingEntity from, LivingEntity to, float amount) {
        hurt(to, from.m_269291_().m_269333_(from), amount);
    }

    private static void hurt(LivingEntity to, DamageSource src, float amount) {
        if (to instanceof ServerPlayer sp) {
            sp.m_150110_().f_35934_ = false;
        }
        to.f_19802_ = 0;
        to.m_6469_(src, amount);
        to.m_20334_(0.0, 0.0, 0.0);
        to.f_19864_ = true;
    }

    private static String start(int share) {
        click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_SHARE + ":" + share);
        GuiOpenPacket g = click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_START);
        return text(g);
    }

    private static String describe(PracticeSpar.Result r) {
        return r == null ? "no result" : "how=" + r.how() + " won=" + r.won() + " draw=" + r.draw() + " dur=" + r.durMs()
                + " dmg " + (long) r.playerDmg() + "/" + (long) r.dummyDmg() + " counted=" + r.counted() + " spars "
                + r.unrankedBefore() + "->" + r.unrankedAfter();
    }

    /** Every attack and damage on the bystander while the long bout runs (canceled ones too). */
    private static void onAttack(LivingAttackEvent e) {
        if (!watching || bystander == null || e.getEntity() != bystander) {
            return;
        }
        Entity who = PracticeSpar.attackerOf(e.getSource());
        if (who != null && PracticeSpar.isPracticeDummy(who)) {
            if (scripted) {
                byScriptedAttempts++;
            } else {
                byAttempts++;
                byWhat = e.getSource().m_19385_();
            }
        }
    }

    private static void onDamage(LivingDamageEvent e) {
        if (!watching || bystander == null || e.getEntity() != bystander) {
            return;
        }
        byDamage += e.getAmount();
        byWhat = e.getSource().m_19385_() + " by " + PracticeSpar.attackerOf(e.getSource());
    }

    private static void watchTick() {
        PracticeSpar.Practice pr = pr();
        if (pr != null) {
            // TP on the last tick the practice is live (DMZ's passive TP after the end is not a practice payout).
            lastLiveTp = tp(player);
        }
        LivingEntity d = dummy(pr);
        if (!(d instanceof Mob mob)) {
            return;
        }
        ticksWatched++;
        LivingEntity t = mob.m_5448_();
        if (t == null) {
            ticksNull++;
        } else if (t != player) {
            ticksOff++;
            offWho = t.m_7755_().getString();
        }
    }

    // ------------------------------------------------------------------ run

    public static void run(ServerPlayer p, Consumer<String> out, BiConsumer<String, List<GuiOpenPacket>> k) {
        player = p;
        note = out;
        keep = k;
        STEPS.clear();
        now = 0;
        madeDojos.clear();
        SEEN.clear();
        watching = false;
        List<String> st = PracticeSparScreen.selfTest();
        line("SELFTEST lethal heal, a full bout to the clock counts, player KO is the shadow's win (PracticeSpar.selfTest)",
                st.isEmpty(), st.isEmpty() ? "clean" : st.toString());
        try {
            setup();
        } catch (Throwable t) {
            line("SETUP " + t, false, "");
            return;
        }
        later(5, V489Practice::lethal);
    }

    private static void setup() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel level = DojoWorld.level(server);
        if (level == null) {
            throw new IllegalStateException("the dojo world is not loaded");
        }
        savedMode = player.f_8941_.m_9290_();
        player.m_143403_(GameType.SURVIVAL);
        savedHud = LmHud.enabled(player);
        LmHud.set(player, true);
        SparringTutorial.markDone(player);
        if (DojoService.dojoOf(player) == null) {
            DojoService.found(player, player.m_7755_().getString() + "'s Dojo", "MELEE", "", List.of());
            madeDojos.add(player.m_20148_().toString());
        }
        DojoWorld.ensureBuilt(server, DojoService.dojoOf(player));
        DojoPlacer.finishNow();
        savedUnranked = unranked();
        setUnranked(0);
        bystander = hurtableFake(level, "V489Bystander");
        if (!listening) {
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, true,
                    LivingAttackEvent.class, V489Practice::onAttack);
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, true,
                    LivingDamageEvent.class, V489Practice::onDamage);
            listening = true;
        }
        GuiOpenPacket idle = shot("page", open("spar", PracticeSparScreen.PAGE));
        line("PAGE the practice page says the shadow won't go down",
                has(idle, "Your shadow won't go down. Spar it until the 5-minute clock runs out."),
                String.join(" / ", lines(idle)));
        note.accept("V489 PRACTICE SETUP mine=" + DojoService.dojoOf(player).name + " unranked was " + savedUnranked);
    }

    /** (1) At each share: a lethal hit heals the shadow to full, the bout goes on, no result; then stop (no count). */
    private static void lethal() {
        int[] shares = PracticeSpar.SHARES;
        for (int i = 0; i < shares.length; i++) {
            final int share = shares[i];
            final UUID[] id = {null};
            final PracticeSpar.Result[] before = {null};
            final double[] hp0 = {0};
            final double[] dmg0 = {0};
            final int[] spars = {0};
            later(i == 0 ? 1 : 30, () -> {
                before[0] = PracticeSpar.result(player.m_20148_());
                spars[0] = unranked();
                start(share);
                PracticeSpar.Practice pr = pr();
                id[0] = pr == null ? null : pr.dummy;
            });
            later(20, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                if (d == null) {
                    line("LETHAL " + share + "% the shadow is up", false, "no practice or shadow");
                    return;
                }
                hp0[0] = d.m_21223_();
                dmg0[0] = pr.playerDmg;
                player.m_21153_(player.m_21233_());
                hit(player, d, 1.0e9f);
            });
            later(5, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                boolean full = d != null && Math.abs(d.m_21223_() - d.m_21233_()) < 0.01f;
                boolean noResult = PracticeSpar.result(player.m_20148_()) == before[0];
                line("LETHAL " + share + "% a killing blow heals the shadow to full; the bout goes on, no result page",
                        pr != null && d != null && full && noResult && pr.playerDmg - dmg0[0] >= hp0[0] - 0.01,
                        "running=" + (pr != null) + " hp " + (d == null ? "none" : d.m_21223_() + "/" + d.m_21233_())
                                + " counted for you " + (pr == null ? "-" : String.format("%.1f", pr.playerDmg - dmg0[0]))
                                + " (shadow had " + String.format("%.1f", hp0[0]) + ") newResult=" + !noResult);
                if (share == 25 && d != null) {
                    // Another death path (die called straight, as a kill that skips the damage hook would).
                    d.m_21153_(1.0f);
                    d.m_6667_(player.m_269291_().m_269075_(player));
                }
            });
            if (share == 25) {
                later(5, () -> {
                    PracticeSpar.Practice pr = pr();
                    LivingEntity d = dummy(pr);
                    line("DEATH a death by another path (die) heals the shadow to full and the bout goes on",
                            pr != null && d != null && Math.abs(d.m_21223_() - d.m_21233_()) < 0.01f
                                    && PracticeSpar.result(player.m_20148_()) == before[0],
                            "running=" + (pr != null) + " hp " + (d == null ? "none" : d.m_21223_() + "/" + d.m_21233_()));
                });
            }
            later(10, () -> {
                GuiOpenPacket g = click("spar", PracticeSparScreen.PAGE, "do:" + PracticeSpar.ACT_FORFEIT);
                PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
                line("STOP " + share + "% stopping mid-bout doesn't count; the shadow is gone",
                        pr() == null && r != null && r != before[0] && "FORFEIT".equals(r.how()) && !r.counted()
                                && unranked() == spars[0] && noShadowLeft(id[0]),
                        page(g) + " " + describe(r) + " gone=" + noShadowLeft(id[0]));
            });
        }
        later(10, V489Practice::playerKo);
    }

    /** (3) The shadow knocks the player out: the shadow's win, the bout ends, the shadow is gone. */
    private static void playerKo() {
        final UUID[] id = {null};
        final int[] spars = {0};
        later(1, () -> {
            spars[0] = unranked();
            start(50);
            id[0] = pr() == null ? null : pr().dummy;
        });
        later(40, () -> {
            LivingEntity d = dummy(pr());
            if (d != null) {
                hit(player, d, 5f);
                hit(d, player, 1.0e9f);
            }
        });
        later(10, () -> {
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            line("KO the shadow knocking the player out is the shadow's win and ends the bout; the shadow is gone",
                    pr() == null && r != null && "KO".equals(r.how()) && !r.won() && !r.draw() && !r.counted()
                            && unranked() == spars[0] && noShadowLeft(id[0]) && player.m_6084_(),
                    describe(r) + " alive=" + player.m_6084_() + " gone=" + noShadowLeft(id[0]));
            player.m_21153_(player.m_21233_());
            later(20, V489Practice::fullBout);
        });
    }

    /**
     * (2) + B: a real 5-minute bout to the clock, a second player standing beside the ring the whole time. The shadow
     * fights on its own for the first 10 s, then hits both ways every 2 s; every 10 s the probe tries to pull the
     * shadow onto the bystander (a forced target, a revenge memory) and has the shadow attack them (melee, ki, a ki
     * blast with no causing entity).
     */
    private static void fullBout() {
        final int before = unranked();
        final UUID[] id = {null};
        final double[] aiDmg = {0};
        final double[] tp0 = {0};
        final int[] forced = {0};
        final int[] forcedHeld = {0};
        final int[] revengeHeld = {0};
        final int[] revenge = {0};
        final String[] forcedWho = {""};
        final float[] byHp0 = {0};
        later(1, () -> {
            tp0[0] = tp(player);
            lastLiveTp = tp0[0];
            start(50);
            PracticeSpar.Practice pr = pr();
            id[0] = pr == null ? null : pr.dummy;
            LivingEntity d = dummy(pr);
            if (pr == null || d == null) {
                line("BOUT the full bout starts", false, "no practice");
                return;
            }
            ServerLevel level = DojoWorld.level(player.m_20194_());
            try {
                inLevel(level, bystander, true);
            } catch (Exception e) {
                line("BOUT bystander in the level " + e, false, "");
            }
            bystander.m_143403_(GameType.SURVIVAL);
            bystander.m_6034_(pr.cx + DojoWorld.RING_OUT_HALF + 1.5, DojoWorld.FLOOR_Y + 1, pr.cz + 1.0);
            bystander.m_21153_(bystander.m_21233_());
            byHp0[0] = bystander.m_21223_();
            ticksWatched = 0;
            ticksOff = 0;
            ticksNull = 0;
            byAttempts = 0;
            byScriptedAttempts = 0;
            byDamage = 0;
            byWhat = "";
            watching = true;
            DojoWorld.teleport(player, level, pr.cx + 3, DojoWorld.FLOOR_Y + 1, pr.cz, 90f);
            hit(player, d, 5f);
            shot("page-running", open("spar", PracticeSparScreen.PAGE));
        });
        later(20 * 10, () -> {
            PracticeSpar.Practice pr = pr();
            aiDmg[0] = pr == null ? -1 : pr.dummyDmg;
            line("BYSTANDER-FIGHT the shadow still fights its player on its own (damage on them within 10 s)",
                    aiDmg[0] > 0, "shadow dealt " + String.format("%.1f", aiDmg[0]) + " in the first 10 s");
        });
        // 5 minutes from the start: 145 steps of 2 s after the first 10 s, then a few seconds for the clock.
        final int[] flip = {1};
        for (int i = 0; i < 150; i++) {
            final int k = i;
            later(40, () -> {
                PracticeSpar.Practice pr = pr();
                LivingEntity d = dummy(pr);
                if (pr == null || d == null) {
                    return;
                }
                flip[0] = -flip[0];
                DojoWorld.teleport(player, DojoWorld.level(player.m_20194_()), pr.cx + 2 * flip[0],
                        DojoWorld.FLOOR_Y + 1, pr.cz, 0f);
                hit(player, d, 6f);
                scripted = true;
                hit(d, player, 3f);
                scripted = false;
                player.m_21153_(player.m_21233_());
                // Keep the bystander standing beside the ring.
                bystander.m_6034_(pr.cx + DojoWorld.RING_OUT_HALF + 1.5, DojoWorld.FLOOR_Y + 1, pr.cz + 1.0);
                if (k % 5 == 2 && d instanceof Mob mob) {
                    forced[0]++;
                    mob.m_6710_(bystander);
                    if (mob.m_5448_() == player) {
                        forcedHeld[0]++;
                    } else {
                        forcedWho[0] = mob.m_5448_() == null ? "nobody" : mob.m_5448_().m_7755_().getString();
                    }
                    revenge[0]++;
                    mob.m_6703_(bystander);
                    scripted = true;
                    hit(d, bystander, 10f);
                    hurt(bystander, com.dragonminez.common.init.MainDamageTypes.kiblast(d.m_9236_(), d, d), 10f);
                    hurt(bystander, com.dragonminez.common.init.MainDamageTypes.kiblast(d.m_9236_(), d, null), 10f);
                    scripted = false;
                }
                if (k % 5 == 3 && d instanceof Mob mob && mob.m_5448_() == player) {
                    revengeHeld[0]++;
                }
            });
        }
        later(10, () -> {
            watching = false;
            PracticeSpar.Result r = PracticeSpar.result(player.m_20148_());
            line("BOUT a full bout runs to the 5-minute clock with damage both ways and counts: friendly spars +1",
                    pr() == null && r != null && "TIMEOUT".equals(r.how()) && r.counted()
                            && r.durMs() >= DojoCatalog.BOUT_TIMEOUT_MS && unranked() == before + 1
                            && r.playerDmg() >= DojoCatalog.MIN_FIGHT_DAMAGE && r.dummyDmg() >= DojoCatalog.MIN_FIGHT_DAMAGE,
                    describe(r) + " unranked " + before + " -> " + unranked());
            line("GONE the shadow is gone after the clock ran out", noShadowLeft(id[0]), "dummy " + id[0]);
            GuiOpenPacket res = shot("result-timeout", open("spar", PracticeSparScreen.PAGE_RESULT));
            line("BOUT the result page says it counted", has(res, "Counted toward ranked"), String.join(" / ", lines(res)));
            GuiOpenPacket home = shot("home", open("spar", "main"));
            line("BOUT Sparring Home's count line moved to " + (before + 1) + " of 3",
                    has(home, "Friendly spars " + (before + 1) + " of 3 for ranked"), String.join(" / ", lines(home)));
            line("NOPAY the full bout paid no TP (read on the bout's last live tick)", lastLiveTp - tp0[0] < 1.0,
                    "TP " + tp0[0] + " -> " + lastLiveTp + " (now " + tp(player) + ")");
            line("TARGET the shadow's target was its player on every tick of the bout (bystander beside the ring)",
                    ticksWatched > 5000 && ticksOff == 0,
                    ticksWatched + " ticks watched, on someone else " + ticksOff + (offWho.isEmpty() ? "" : " (" + offWho
                            + ")") + ", on nobody " + ticksNull);
            line("TARGET a target forced onto the bystander is put back on the player at once",
                    forced[0] > 0 && forcedHeld[0] == forced[0], forcedHeld[0] + " of " + forced[0]
                            + (forcedWho[0].isEmpty() ? "" : " last stuck on " + forcedWho[0]));
            line("TARGET a revenge memory of the bystander doesn't pull the shadow off its player",
                    revenge[0] > 0 && revengeHeld[0] == revenge[0], revengeHeld[0] + " of " + revenge[0]);
            float byHp = bystander.m_21223_();
            line("BYSTANDER the bystander took no damage from the shadow (melee, ki, ki with no causing entity)",
                    byDamage == 0 && byHp >= byHp0[0] - 0.01f && byScriptedAttempts > 0,
                    "damage " + byDamage + " hp " + byHp0[0] + " -> " + byHp + " (" + byScriptedAttempts
                            + " scripted attacks blocked" + (byWhat.isEmpty() ? "" : ", last " + byWhat) + ")");
            line("BYSTANDER the shadow never attacked the bystander on its own (no swing or ki at them in 5 minutes)",
                    byAttempts == 0, byAttempts + " attacks" + (byWhat.isEmpty() ? "" : ", last " + byWhat));
            try {
                inLevel(DojoWorld.level(player.m_20194_()), bystander, false);
            } catch (Exception ignored) {
            }
            later(5, V489Practice::fit);
        });
    }

    /** (6) Every practice page opened here fits the 300 px budget. */
    private static void fit() {
        later(1, () -> {
            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            StringBuilder hs = new StringBuilder();
            for (GuiOpenPacket g : SEEN) {
                hs.append(g.pageId()).append('=').append(UltraScreenSelfTest.nativePanelHeight(g)).append(' ');
            }
            line("FIT every page opened here (practice page idle and running, result, Home) fits the 300 px budget",
                    over.isEmpty(), SEEN.size() + " pages" + (over.isEmpty() ? "" : " " + over) + " | " + hs);
            cleanup();
        });
    }

    private static void cleanup() {
        try {
            watching = false;
            MinecraftServer server = player.m_20194_();
            if (pr() != null) {
                PracticeSpar.apply(player, PracticeSpar.ACT_FORFEIT, "");
            }
            PracticeSpar.apply(player, PracticeSpar.ACT_SHARE, "100");
            setUnranked(savedUnranked);
            if (bystander != null) {
                try {
                    inLevel(DojoWorld.level(server), bystander, false);
                } catch (Exception ignored) {
                }
                online(server, bystander, false);
            }
            for (String id : madeDojos) {
                DojoStore.get().dojos.remove(id);
            }
            madeDojos.clear();
            DojoStore.get().markDirty();
            player.m_143403_(savedMode == null ? GameType.SURVIVAL : savedMode);
            LmHud.set(player, savedHud);
            player.m_21153_(player.m_21233_());
            note.accept("V489 PRACTICE CLEANUP done");
        } catch (Throwable t) {
            note.accept("V489 PRACTICE CLEANUP error " + t);
        }
    }
}
