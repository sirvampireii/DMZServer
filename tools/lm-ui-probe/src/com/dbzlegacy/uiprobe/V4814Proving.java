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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.eventbus.api.EventPriority;

/**
 * LM 4.8.14 probe (test only): Royal Proving foes pay a fraction of DMZ's kill TP.
 *
 * <p>Real deaths of a 1,000,000 HP mob killed by the probe player, who shares with a party member and a fusion
 * partner. The mob carries Ultra's Proving tag ({@code RoyalProving.FOE}, a boolean, as Ultra sets it), a chamber
 * tag, both, or none. What DMZ posts for all three players ({@code TPGainEvent}, before any listener changes it) is
 * recorded with what lands in the earner's balance. Lines: {@code V4814 PROVING <AREA> <what>: PASS|FAIL | detail}.
 * Config, party, fusion and TP are put back.
 */
public final class V4814Proving {
    private V4814Proving() {}

    private static final float FOE_HP = 1_000_000f;

    private static Consumer<String> note;
    private static ServerPlayer player;

    private record Gain(UUID who, int amount) {}

    private static final List<Gain> GAINS = new ArrayList<>();
    private static boolean recording;

    private static void onGain(DMZEvent.TPGainEvent e) {
        if (recording) {
            GAINS.add(new Gain(e.getPlayer().m_20148_(), e.getTpGain()));
        }
    }

    private record Kill(double balance, int earner, int party, int fusion, int posts) {
        @Override
        public String toString() {
            return "balance +" + (long) balance + ", posted earner " + earner + " party " + party + " fusion " + fusion;
        }
    }

    /** Which tags the victim carries. */
    private enum Tags { NONE, PROVING, CHAMBER, BOTH }

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        DifficultyConfig cfg = DifficultyConfig.get();
        double chamberWas = cfg.chamberKillTpMultiplier;
        double provingWas = cfg.provingKillTpMultiplier;
        Consumer<DMZEvent.TPGainEvent> listener = V4814Proving::onGain;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, DMZEvent.TPGainEvent.class, listener);
        try {
            line("CONFIG", "a config file without the new key gets 0.005 for the Royal Proving", provingWas == 0.005,
                    String.valueOf(provingWas));
            kills(cfg);
        } catch (Throwable t) {
            Throwable c = t.getCause() == null ? t : t.getCause();
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4814 proving", t);
            line("KILL", "ran to the end", false, c.toString());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            recording = false;
            cfg.chamberKillTpMultiplier = chamberWas;
            cfg.provingKillTpMultiplier = provingWas;
        }
    }

    private static void kills(DifficultyConfig cfg) throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerPlayer mate = fake("V4814Mate");
        ServerPlayer partner = fake("V4814Fuse");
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
            cfg.provingKillTpMultiplier = 0.005;
            Kill plain = kill(Tags.NONE, mate, partner);
            boolean shares = plain.earner > 0 && plain.party == 2 * plain.earner && plain.fusion == plain.earner / 2;
            line("KILL", "an untagged mob pays DMZ's full kill TP (party 200%, fusion 50% of it)",
                    shares && plain.balance >= FOE_HP * 0.5, plain.toString());
            int half = want(plain, 0.005);
            int two = want(plain, 0.02);

            Kill proving = kill(Tags.PROVING, mate, partner);
            line("KILL", "a Proving foe pays 0.5%: earner, party (200% of it) and fusion (50% of it) all from the"
                    + " scaled amount", scaled(proving, half), proving + " | want earner " + half);
            cfg.provingKillTpMultiplier = 1.0;
            Kill full = kill(Tags.PROVING, mate, partner);
            line("KILL", "Proving key 1: a Proving foe pays exactly what the untagged mob paid", full.equals(plain),
                    full.toString());
            cfg.provingKillTpMultiplier = 0.0;
            Kill none = kill(Tags.PROVING, mate, partner);
            line("KILL", "Proving key 0: nothing is deposited for anyone (no 1 TP floor, no event)",
                    none.balance == 0.0 && none.posts == 0, none + ", events " + none.posts);
            Kill after = kill(Tags.NONE, mate, partner);
            line("KILL", "Proving key 0 leaves an untagged mob alone", after.equals(plain), after.toString());

            cfg.chamberKillTpMultiplier = 0.005;
            cfg.provingKillTpMultiplier = 1.0;
            Kill chamber = kill(Tags.CHAMBER, mate, partner);
            line("KEYS", "a chamber foe still uses the chamber key (0.5%) when the Proving key is 1", scaled(chamber, half),
                    chamber.toString());
            cfg.provingKillTpMultiplier = 0.0;
            Kill chamberZero = kill(Tags.CHAMBER, mate, partner);
            line("KEYS", "a chamber foe ignores a Proving key of 0", scaled(chamberZero, half), chamberZero.toString());
            cfg.chamberKillTpMultiplier = 1.0;
            cfg.provingKillTpMultiplier = 0.02;
            Kill provingAlone = kill(Tags.PROVING, mate, partner);
            line("KEYS", "a Proving foe uses the Proving key (2%) when the chamber key is 1", scaled(provingAlone, two),
                    provingAlone + " | want earner " + two);
            cfg.chamberKillTpMultiplier = 0.0;
            Kill provingChamberZero = kill(Tags.PROVING, mate, partner);
            line("KEYS", "a Proving foe ignores a chamber key of 0", scaled(provingChamberZero, two),
                    provingChamberZero.toString());

            cfg.chamberKillTpMultiplier = 0.02;
            cfg.provingKillTpMultiplier = 0.005;
            Kill both = kill(Tags.BOTH, mate, partner);
            int stacked = (int) Math.floor(two * 0.005 + 1e-6);
            line("BOTH", "a foe with both tags is scaled once, by the chamber key (2%), never 2% of 0.5%",
                    scaled(both, two), both + " | want earner " + two + ", stacked would be " + stacked);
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

    private static int want(Kill plain, double mult) {
        return (int) Math.floor(plain.earner * mult + 1e-6);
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
            json.addProperty("provingKillTpMultiplier", 0.03);
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            server.m_129892_().m_230957_(server.m_129893_(), "lm admin reload");
            Kill k = kill(Tags.PROVING, mate, partner);
            int want = want(plain, 0.03);
            line("RELOAD", "0.03 written to the file applies after lm admin reload, no restart",
                    scaled(k, want) && DifficultyConfig.get().provingKillTpMultiplier == 0.03,
                    k + " | want " + want + ", key " + DifficultyConfig.get().provingKillTpMultiplier);
        } finally {
            Files.writeString(file, was, StandardCharsets.UTF_8);
            server.m_129892_().m_230957_(server.m_129893_(), "lm admin reload");
        }
    }

    private static Kill kill(Tags tags, ServerPlayer mate, ServerPlayer partner) {
        ServerLevel level = player.m_284548_();
        Mob mob = EntityType.f_20510_.m_20615_(level);   // pig: no loot rules, no hostile difficulty scaling
        mob.m_7678_(player.m_20185_() + 2, player.m_20186_(), player.m_20189_(), 0f, 0f);
        if (tags == Tags.PROVING || tags == Tags.BOTH) {
            mob.getPersistentData().m_128379_(ChamberKillTp.PROVING_FOE, true);   // as RoyalProving sets it
        }
        if (tags == Tags.CHAMBER || tags == Tags.BOTH) {
            mob.getPersistentData().m_128362_(ChamberKillTp.WAVE_FOE, player.m_20148_());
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

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4814 PROVING " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
