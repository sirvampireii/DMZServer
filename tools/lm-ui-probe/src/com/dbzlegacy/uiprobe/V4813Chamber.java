package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.progression.ChamberKillTp;
import com.dragonminez.common.events.DMZEvent;
import com.dragonminez.common.quest.PartyManager;
import com.dragonminez.common.stats.StatsData;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * LM 4.8.13 Part B probe (test only): chamber kill TP and Mr. Popo's 200% limit.
 *
 * <ul>
 *   <li>KILL: real deaths of a 1,000,000 HP mob by the probe player, who shares with a party member and a fusion
 *       partner. What DMZ posts for all three is recorded ({@code TPGainEvent}, before any listener changes it) along
 *       with what lands in the earner's balance.</li>
 *   <li>RELOAD: the multiplier changed in the file applies after {@code lm admin reload}.</li>
 *   <li>POPO / WHIS: real {@code GodChamberWaves.start} calls by fake players beside each host, first wave spawned.</li>
 *   <li>MENU: the real client opens Popo's and Whis's screens and taps every + and - to the end (see UiClient).</li>
 * </ul>
 *
 * <p>Ultra is not on the probe's compile classpath, so it is reached by reflection. Lines:
 * {@code V4813 CHAMBER <AREA> <what>: PASS|FAIL | detail}. Config, party, fusion and TP are put back.
 */
public final class V4813Chamber {
    private V4813Chamber() {}

    private static final String DIV = "com.dmzultra.divine.";
    private static final float FOE_HP = 1_000_000f;

    private static Consumer<String> note;
    private static ServerPlayer player;
    /** Client cues still to send, and the ticks left to wait for the current answer. */
    private static final List<String> CUES = new ArrayList<>();
    private static int wait;
    private static boolean active;
    /** Ticks until the wave starts: a chunk's entities can only be found some ticks after it is loaded. */
    private static int startsIn;

    /** What DMZ posted for one player during a kill. */
    private record Gain(UUID who, int amount) {}

    private static final List<Gain> GAINS = new ArrayList<>();
    private static boolean recording;

    private static void onGain(DMZEvent.TPGainEvent e) {
        if (recording) {
            GAINS.add(new Gain(e.getPlayer().m_20148_(), e.getTpGain()));
        }
    }

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        active = true;
        DifficultyConfig cfg = DifficultyConfig.get();
        double killWas = cfg.chamberKillTpMultiplier;
        int powerWas = cfg.popoWaveMaxPowerPct;
        Consumer<DMZEvent.TPGainEvent> listener = V4813Chamber::onGain;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, DMZEvent.TPGainEvent.class, listener);
        try {
            line("CONFIG", "a config file without the new keys gets 0.005 kill TP and 200% for Popo",
                    killWas == 0.005 && powerWas == 200, killWas + ", " + powerWas);
            kills(cfg);
        } catch (Throwable t) {
            error("KILL", t);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            cfg.chamberKillTpMultiplier = killWas;
        }
        try {
            load(level("TimeChamber"));
            load(level("GodChamberRealm"));
        } catch (Throwable t) {
            error("POPO", t);
        }
        startsIn = 60;
        CUES.add("popo");
        CUES.add("whis");
        wait = 0;
    }

    // ---- kill TP

    private record Kill(double balance, int earner, int party, int fusion, int posts) {
        @Override
        public String toString() {
            return "balance +" + (long) balance + ", posted earner " + earner + " party " + party + " fusion " + fusion;
        }
    }

    private static void kills(DifficultyConfig cfg) throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerPlayer mate = fake("V4813Mate");
        ServerPlayer partner = fake("V4813Fuse");
        StatsData mine = DmzProgression.stats(player);
        double tpWas = mine.getResources().getTrainingPointsExact();
        int itWas = mine.getSkills().getSkillLevel("instant_transmission");
        GameType modeWas = player.f_8941_.m_9290_();
        online(server, mate, true);
        online(server, partner, true);
        try {
            player.m_143403_(GameType.SURVIVAL);
            for (ServerPlayer f : List.of(mate, partner)) {
                f.m_143403_(GameType.SURVIVAL);
                f.m_7678_(player.m_20185_(), player.m_20186_(), player.m_20189_(), 0f, 0f);
                DmzProgression.stats(f).getStatus().setHasCreatedCharacter(true);
            }
            // DMZ shares party TP only from an earner with Instant Transmission in range.
            mine.getSkills().setSkillLevel("instant_transmission", 5);
            PartyManager.getOrCreateParty(player);
            PartyManager.requestInvite(player, mate);
            PartyManager.acceptInvite(mate, true);
            mine.getStatus().setFused(true);
            mine.getStatus().setFusionLeader(true);
            mine.getStatus().setFusionPartnerUUID(partner.m_20148_());

            cfg.chamberKillTpMultiplier = 0.005;
            Kill plain = kill(null, mate, partner);
            boolean shares = plain.earner > 0 && plain.party == 2 * plain.earner && plain.fusion == plain.earner / 2;
            line("KILL", "an untagged mob pays DMZ's full kill TP (party 200%, fusion 50% of it)",
                    shares && plain.balance >= FOE_HP * 0.5, plain.toString());
            int want = (int) Math.floor(plain.earner * 0.005 + 1e-6);

            Kill wave = kill(ChamberKillTp.WAVE_FOE, mate, partner);
            line("KILL", "a wave foe pays 0.5%: earner, party (200% of it) and fusion (50% of it) all from the scaled"
                            + " amount", scaled(wave, want), wave + " | want earner " + want);
            Kill echo = kill(ChamberKillTp.AUDIENCE_FOE, mate, partner);
            line("KILL", "the Angel audience echo scales the same way", scaled(echo, want), echo.toString());
            cfg.chamberKillTpMultiplier = 1.0;
            Kill full = kill(ChamberKillTp.WAVE_FOE, mate, partner);
            line("KILL", "multiplier 1: a wave foe pays exactly what the untagged mob paid", full.equals(plain),
                    full.toString());
            cfg.chamberKillTpMultiplier = 0.0;
            Kill none = kill(ChamberKillTp.WAVE_FOE, mate, partner);
            line("KILL", "multiplier 0: nothing is deposited for anyone (no 1 TP floor, no event)",
                    none.balance == 0.0 && none.posts == 0, none + ", events " + none.posts);
            Kill after = kill(null, mate, partner);
            line("KILL", "multiplier 0 leaves an untagged mob alone", after.equals(plain), after.toString());
            reload(server, mate, partner, plain);
        } finally {
            recording = false;
            mine.getStatus().setFused(false);
            mine.getStatus().setFusionLeader(false);
            mine.getStatus().setFusionPartnerUUID(null);
            PartyManager.leaveParty(mate);
            PartyManager.leaveParty(player);
            mine.getSkills().setSkillLevel("instant_transmission", itWas);
            mine.getResources().setTrainingPointsExact(tpWas);
            online(server, mate, false);
            online(server, partner, false);
            player.m_143403_(modeWas);
        }
    }

    private static boolean scaled(Kill k, int want) {
        return want > 0 && k.earner == want && k.party == 2 * want && k.fusion == want / 2 && k.balance == want;
    }

    /** Change the key in the config file, run the real reload command, kill again; then put the file back. */
    private static void reload(MinecraftServer server, ServerPlayer mate, ServerPlayer partner, Kill plain)
            throws Exception {
        Path file = Path.of("config", "legacymechanics.json");
        String was = Files.readString(file, StandardCharsets.UTF_8);
        try {
            JsonObject json = JsonParser.parseString(was).getAsJsonObject();
            json.addProperty("chamberKillTpMultiplier", 0.02);
            json.addProperty("popoWaveMaxPowerPct", 150);
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            server.m_129892_().m_230957_(server.m_129893_(), "lm admin reload");
            Kill k = kill(ChamberKillTp.WAVE_FOE, mate, partner);
            int want = (int) Math.floor(plain.earner * 0.02 + 1e-6);
            line("RELOAD", "0.02 and 150% written to the file apply after lm admin reload, no restart",
                    scaled(k, want) && DifficultyConfig.get().popoWaveMaxPowerPct == 150,
                    k + " | want " + want + ", popo " + DifficultyConfig.get().popoWaveMaxPowerPct);
        } finally {
            Files.writeString(file, was, StandardCharsets.UTF_8);
            server.m_129892_().m_230957_(server.m_129893_(), "lm admin reload");
        }
    }

    private static Kill kill(String tag, ServerPlayer mate, ServerPlayer partner) {
        ServerLevel level = player.m_284548_();
        Mob mob = EntityType.f_20510_.m_20615_(level);   // pig: no loot rules, no hostile difficulty scaling
        mob.m_7678_(player.m_20185_() + 2, player.m_20186_(), player.m_20189_(), 0f, 0f);
        if (tag != null) {
            mob.getPersistentData().m_128362_(tag, player.m_20148_());
        }
        level.m_7967_(mob);
        mob.m_21051_(Attributes.f_22276_).m_22100_(FOE_HP);
        mob.m_21153_(mob.m_21233_());
        var res = DmzProgression.stats(player).getResources();
        res.setTrainingPointsExact(0.0);   // far from any cap, so the balance shows the whole deposit
        GAINS.clear();
        recording = true;
        mob.m_6667_(level.m_269111_().m_269075_(player));   // die(playerAttack): the death alone, no per-hit TP
        recording = false;
        double balance = res.getTrainingPointsExact();
        mob.m_146870_();
        return new Kill(balance, sum(player), sum(mate), sum(partner), GAINS.size());
    }

    private static int sum(ServerPlayer p) {
        return GAINS.stream().filter(g -> g.who.equals(p.m_20148_())).mapToInt(Gain::amount).sum();
    }

    // ---- wave starts

    private record Run(int power, int waves, int perWave, float foeHp, List<String> said) {}

    private static void starts(DifficultyConfig cfg) throws Exception {
        ServerLevel chamber = level("TimeChamber");
        ServerLevel realm = level("GodChamberRealm");
        line("POPO", "Time Chamber and God Chamber realm are loaded", chamber != null && realm != null, "");
        if (chamber == null || realm == null) {
            return;
        }
        Entity popo = host(chamber, ForgeRegistries.ENTITY_TYPES.getValue(
                new ResourceLocation("dragonminez", "master_popo")), null);
        Entity whis = host(realm, EntityType.f_20529_, "Whis");
        try {
            cfg.popoWaveMaxPowerPct = 200;
            Run at200 = start(chamber, 5, 10, 200);
            Run at400 = start(chamber, 5, 10, 400);
            Run at300 = start(chamber, 8, 30, 300);
            cfg.popoWaveMaxPowerPct = 400;
            Run open = start(chamber, 5, 10, 400);
            line("POPO", "asked for 400%, the run is at 200% and its foes have the 200% HP",
                    at400.power == 200 && at400.foeHp > 0 && at400.foeHp == at200.foeHp, at400 + " vs " + at200);
            line("POPO", "control: with the limit at 400% the same start runs at 400% with twice that HP",
                    open.power == 400 && Math.abs(open.foeHp / at200.foeHp - 2.0) < 0.02, open.toString());
            line("POPO", "asked for 300%, 30 waves, 8 foes: 200%, 10, 5, and one line says so",
                    at300.power == 200 && at300.waves == 10 && at300.perWave == 5
                            && at300.said.stream().filter(s -> s.contains("capped at")).count() == 1
                            && at300.said.contains("Wave count capped at 10. Enemies per wave capped at 5."
                                    + " Enemy power capped at 200%."), at300.said.toString());
            line("POPO", "asked for 200%: nothing capped, no line",
                    at200.power == 200 && at200.said.stream().noneMatch(s -> s.contains("capped at")), "");
            cfg.popoWaveMaxPowerPct = 260;
            Run between = start(chamber, 5, 10, 400);
            line("POPO", "a limit between steps (260) runs at the step below (200), never the nearer 300",
                    between.power == 200, "power " + between.power);
            cfg.popoWaveMaxPowerPct = 200;
            Run w = start(realm, 5, 10, 400);
            line("WHIS", "Whis's training still runs at 400%", w.power == 400 && w.foeHp > at200.foeHp, w.toString());
        } finally {
            if (popo != null) {
                popo.m_146870_();
            }
            if (whis != null) {
                whis.m_146870_();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Run start(ServerLevel level, int perWave, int waves, int power) throws Exception {
        Class<?> gcw = Class.forName(DIV + "GodChamberWaves");
        Class<?> conf = Class.forName(DIV + "GodChamberWaves$Config");
        Recorder fp = new Recorder(level, new GameProfile(UUID.randomUUID(), "lm4813wave"));
        fp.m_7678_(0.5, 120.0, 2.5, 0f, 0f);
        Object config = conf.getConstructor(boolean.class, int.class, int.class, int.class, int.class)
                .newInstance(false, perWave, waves, 0, power);
        gcw.getMethod("start", ServerPlayer.class, conf).invoke(null, fp, config);
        Field sessions = gcw.getDeclaredField("SESSIONS");
        sessions.setAccessible(true);
        Object session = ((Map<UUID, ?>) sessions.get(null)).get(fp.m_20148_());
        if (session == null) {
            return new Run(-1, -1, -1, 0f, fp.said);
        }
        Field cf = session.getClass().getDeclaredField("config");
        cf.setAccessible(true);
        Object ran = cf.get(session);
        Field next = session.getClass().getDeclaredField("nextSpawnAt");
        next.setAccessible(true);
        gcw.getMethod("stepForTest", ServerPlayer.class, long.class).invoke(null, fp, next.getLong(session) + 1L);
        float hp = 0f;
        for (UUID id : (Set<UUID>) gcw.getMethod("foesForTest", ServerPlayer.class).invoke(null, fp)) {
            if (level.m_8791_(id) instanceof LivingEntity foe) {
                hp = Math.max(hp, foe.m_21233_());
            }
        }
        Run run = new Run(num(conf, ran, "powerPct"), num(conf, ran, "waves"), num(conf, ran, "perWave"), hp, fp.said);
        gcw.getMethod("stop", ServerPlayer.class, boolean.class).invoke(null, fp, false);
        return run;
    }

    private static int num(Class<?> c, Object o, String name) throws Exception {
        return (int) c.getMethod(name).invoke(o);
    }

    @SuppressWarnings("unchecked")
    private static ServerLevel level(String cls) throws Exception {
        return player.m_20194_().m_129880_((ResourceKey<Level>) Class.forName(DIV + cls).getField("DIMENSION").get(null));
    }

    private static void load(ServerLevel level) {
        if (level == null) {
            return;
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                level.m_8602_(x, z, true);   // forced, so the spawned foes can be read back
                level.m_6325_(x, z);
            }
        }
    }

    private static Entity host(ServerLevel level, EntityType<?> type, String name) {
        Entity e = type == null ? null : type.m_20615_(level);
        if (e == null) {
            return null;
        }
        e.m_7678_(0.5, 120.0, 0.5, 0f, 0f);
        e.m_20242_(true);
        if (name != null) {
            e.m_6593_(Component.m_237113_(name));
        }
        return level.m_7967_(e) ? e : null;
    }

    // ---- the real menu

    /** UiProbe calls this every server tick; true while the client still has a menu to report. */
    public static boolean tick(Runnable done) {
        if (!active) {
            return false;
        }
        if (startsIn > 0) {
            if (--startsIn == 0) {
                DifficultyConfig cfg = DifficultyConfig.get();
                int powerWas = cfg.popoWaveMaxPowerPct;
                try {
                    starts(cfg);
                } catch (Throwable t) {
                    error("POPO", t);
                } finally {
                    cfg.popoWaveMaxPowerPct = powerWas;
                }
            }
            return true;
        }
        if (wait > 0) {
            if (--wait == 0) {
                line("MENU", CUES.get(0) + " menu report from the client", false, "no answer in 30 s");
                CUES.remove(0);
            }
            return true;
        }
        if (CUES.isEmpty()) {
            active = false;
            done.run();
            return false;
        }
        boolean popo = "popo".equals(CUES.get(0));
        wait = 20 * 30;
        try {
            player.m_213846_(Component.m_237113_("uichamber " + CUES.get(0)));
            Method send = Class.forName(DIV + (popo ? "TimeChamber" : "GodChamber"))
                    .getMethod("sendState", ServerPlayer.class, boolean.class, Component.class);
            send.invoke(null, player, true, null);
        } catch (Throwable t) {
            error("MENU", t);
            CUES.remove(0);
            wait = 0;
        }
        return true;
    }

    /** "uichamberrec popo steps=6 max=10/5/200 min=1/1/25 ...", from UiClient. */
    public static void clientReport(String raw) {
        if (note == null || CUES.isEmpty()) {
            return;
        }
        if (raw.contains(" popo ")) {
            line("MENU", "Popo's menu, every + tapped to the end: 10 waves, 5 foes, 200%; the server sent 6 power steps"
                    + " (no 300 or 400)", raw.contains("steps=6 ") && raw.contains("max=10/5/200 "), raw);
            line("MENU", "Popo's menu, every - tapped to the end: 1 wave (no endless), 1 foe, 25%",
                    raw.contains("min=1/1/25 "), raw);
        } else {
            line("MENU", "Whis's menu still goes to 400% (30 waves, 8 foes as before)",
                    raw.contains("steps=8 ") && raw.contains("max=30/8/400 ") && raw.contains("min=0/1/25 "), raw);
        }
        CUES.remove(0);
        wait = 0;
    }

    // ---- helpers

    private static final class Recorder extends FakePlayer {
        final List<String> said = new ArrayList<>();

        Recorder(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override
        public void m_5661_(Component message, boolean actionBar) {
            said.add(message.getString());
        }
    }

    private static ServerPlayer fake(String name) {
        return FakePlayerFactory.get(player.m_284548_(), new GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe:" + name).getBytes(StandardCharsets.UTF_8)), name));
    }

    @SuppressWarnings("unchecked")
    private static void online(MinecraftServer server, ServerPlayer p, boolean on) throws Exception {
        Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11196_");
        f.setAccessible(true);
        List<ServerPlayer> list = (List<ServerPlayer>) f.get(server.m_6846_());
        Field g = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11197_");
        g.setAccessible(true);
        Map<UUID, ServerPlayer> by = (Map<UUID, ServerPlayer>) g.get(server.m_6846_());
        list.remove(p);
        by.remove(p.m_20148_());
        if (on) {
            list.add(p);
            by.put(p.m_20148_(), p);
        }
    }

    private static void error(String area, Throwable t) {
        Throwable c = t.getCause() == null ? t : t.getCause();
        org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4813 chamber", t);
        line(area, "ran to the end", false, c.toString());
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4813 CHAMBER " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
