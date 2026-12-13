package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.progression.dummy.ShadowDummyLimiter;
import com.dbzlegacy.adaptivedifficulty.progression.end.EndDimensionStrength;
import com.dbzlegacy.adaptivedifficulty.progression.end.EndDragonIndex;
import com.dbzlegacy.adaptivedifficulty.scaling.MobScaling;
import com.dbzlegacy.adaptivedifficulty.util.PersistentDataAccess;
import com.dragonminez.common.init.MainEntities;
import com.dragonminez.common.stats.StatsData;
import com.dragonminez.common.stats.character.Status;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * LM 4.8.15 probe (test only), audit fixes 12 and 13: no End entity walk on the hurt / target-change path, and no
 * per-tick dimension walk for the shadow dummy or the dragon pulse.
 *
 * <p>(12) {@link EndDragonIndex#fullScans} counts every full End scan. Hurts and target changes between the probe
 * player and a zombie (both ways, plus a direct retarget) run with no dragon and must not move it. A player-summoned
 * dragon (stamped as the summon stamps it) is then found from the index with no scan, only for its summoner; it stops
 * counting when it dies and leaves the index when removed. A reset of the index (what a new End level does) primes it
 * with exactly one scan. The dragon extra-attack pulse with no dragon scans nothing.
 * (13) {@link ShadowDummyLimiter#dummyLookups} counts dummy lookups (now one O(1) lookup each): a real shadow dummy is
 * accepted (protected), the accepted steady state does no lookup, the 3 s protect window does one per pulse, and a
 * second dummy inside the cooldown is denied and removed. Lines: {@code V4815 PERF <AREA> <what>: PASS|FAIL | detail}.
 * Config, cooldown keys, dummy state and the forced End chunk are put back.
 */
public final class V4815Perf {
    private V4815Perf() {}

    private static Consumer<String> note;
    private static ServerPlayer player;

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        try {
            end();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 perf end", t);
            line("END", "ran to the end", false, t.toString());
        }
        try {
            dummy();
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 perf dummy", t);
            line("DUMMY", "ran to the end", false, t.toString());
        }
    }

    /* ------------------------------------------------------------------ fix 12 */

    private static void end() throws Exception {
        MinecraftServer server = player.m_20194_();
        ServerLevel end = server.m_129880_(Level.f_46430_);
        if (end == null) {
            line("END", "The End is loaded", false, "no End level");
            return;
        }
        ServerPlayer other = FakePlayerFactory.get(player.m_284548_(), new GameProfile(
                UUID.nameUUIDFromBytes("uiprobe:V4815Other".getBytes(StandardCharsets.UTF_8)), "V4815Other"));
        EndDimensionStrength.hasAliveSummonedDragon(player);   // primes the index once
        int tracked0 = EndDragonIndex.trackedCount();
        long s0 = EndDragonIndex.fullScans;

        GameType modeWas = player.f_8941_.m_9290_();
        float hpWas = player.m_21223_();
        ServerLevel here = player.m_284548_();
        Mob zombie = (Mob) EntityType.f_20501_.m_20615_(here);
        zombie.m_7678_(player.m_20185_() + 2, player.m_20186_(), player.m_20189_(), 0f, 0f);
        here.m_7967_(zombie);
        try {
            player.m_143403_(GameType.SURVIVAL);
            for (int i = 0; i < 20; i++) {
                zombie.m_6710_(player);                                        // target change -> player
                zombie.m_6710_(null);
                zombie.m_6469_(here.m_269111_().m_269075_(player), 0.5f);     // player hurts the hostile
                zombie.m_21153_(zombie.m_21233_());
                player.f_19802_ = 0;
                player.m_6469_(here.m_269111_().m_269333_(zombie), 0.5f);     // hostile hurts the player
                player.m_21153_(hpWas);
                MobScaling.retargetToPlayer(zombie, player);
            }
        } finally {
            zombie.m_146870_();
            player.m_143403_(modeWas);
            player.m_21153_(hpWas);
        }
        long s1 = EndDragonIndex.fullScans;
        line("HURT", "with no summoned dragon, 20 rounds of hurts both ways, target changes and retargets walk no End"
                + " entity", s1 == s0 && !EndDimensionStrength.hasAliveSummonedDragon(player),
                "full scans " + s0 + " -> " + s1 + ", tracked " + tracked0);

        callTick(end);
        line("TICK", "the dragon extra-attack pulse with no dragon scans nothing", EndDragonIndex.fullScans == s1,
                "full scans " + EndDragonIndex.fullScans);

        boolean forcedWas = !end.m_8602_(0, 0, true);   // true = this call forced it
        EnderDragon dragon = null;
        EnderDragon dragon2 = null;
        EnderDragon hidden = null;
        try {
            // Parity with the old full scan: a dragon joined into a loaded chunk that is not tracked yet is not
            // reported (getAllEntities() did not list it either), and its removal leaves no stale entry behind.
            end.m_6325_(62, 62);   // load chunk (62, 62) with no ticket: entities there are not tracked
            hidden = summonAt(end, 1000.5, 1000.5);
            boolean hiddenSeen = EndDimensionStrength.hasAliveSummonedDragon(player);
            boolean made = hidden != null;
            boolean lookupSees = made && end.m_8791_(hidden.m_20148_()) == hidden;
            if (hidden != null) {
                hidden.m_146870_();
            }
            boolean hiddenGone = EndDragonIndex.trackedCount() == tracked0;
            hidden = null;
            line("HIDDEN", "a dragon in a freshly loaded, unticketed chunk is reported exactly when the level's own entity"
                    + " lookup lists it (as the old full scan), and leaves no stale entry when removed",
                    made && hiddenSeen == lookupSees && hiddenGone && EndDragonIndex.fullScans == s1,
                    "spawned " + made + ", scans " + EndDragonIndex.fullScans + ", reported " + hiddenSeen + ", level lookup " + lookupSees + ", tracked " + EndDragonIndex.trackedCount());

            boolean ticking = makeEntityTicking(end);
            line("CHUNK", "the probe's End chunk becomes entity-ticking (the dragons below are real, tracked ones)",
                    ticking, "");
            dragon = summon(end);
            long s2 = EndDragonIndex.fullScans;
            boolean mine = EndDimensionStrength.hasAliveSummonedDragon(player);
            boolean theirs = EndDimensionStrength.hasAliveSummonedDragon(other);
            line("DRAGON", "a summoned dragon is found for its summoner only, from the index (no scan)",
                    dragon != null && mine && !theirs && EndDragonIndex.fullScans == s2 && s2 == s1,
                    "summoner " + mine + ", other " + theirs + ", tracked " + EndDragonIndex.trackedCount()
                            + ", scans " + s1 + " -> " + EndDragonIndex.fullScans);
            callTick(end);
            line("TICK", "the extra-attack pulse with a tracked dragon still scans nothing", EndDragonIndex.fullScans == s2,
                    "full scans " + EndDragonIndex.fullScans);

            if (dragon != null) {
                dragon.m_21153_(0f);
                boolean dead = !EndDimensionStrength.hasAliveSummonedDragon(player);
                dragon.m_146870_();
                boolean gone = EndDragonIndex.trackedCount() == tracked0;
                dragon = null;
                line("DRAGON", "a dead dragon stops counting at once and leaves the index when removed (no scan)",
                        dead && gone && EndDragonIndex.fullScans == s2 && !EndDimensionStrength.hasAliveSummonedDragon(player),
                        "dead " + dead + ", back to " + EndDragonIndex.trackedCount() + " tracked");
            }

            dragon2 = summon(end);
            Method reset = EndDragonIndex.class.getDeclaredMethod("reset");
            reset.setAccessible(true);
            reset.invoke(null);   // what a new End level (restart) does
            long s3 = EndDragonIndex.fullScans;
            boolean found = EndDimensionStrength.hasAliveSummonedDragon(player);
            for (int i = 0; i < 20; i++) {
                EndDimensionStrength.hasAliveSummonedDragon(player);
            }
            line("RESTART", "after a reset the first question primes the index with exactly one scan and finds the"
                    + " dragon; 20 more ask nothing of the End", found && EndDragonIndex.fullScans == s3 + 1,
                    "scans " + s3 + " -> " + EndDragonIndex.fullScans + ", found " + found);
        } finally {
            if (dragon != null) {
                dragon.m_146870_();
            }
            if (dragon2 != null) {
                dragon2.m_146870_();
            }
            if (hidden != null) {
                hidden.m_146870_();
            }
            if (!forcedWas) {
                end.m_8602_(0, 0, false);
            }
        }
        line("DRAGON", "with the probe's dragons removed, nobody has a summoned dragon",
                !EndDimensionStrength.hasAliveSummonedDragon(player), "tracked " + EndDragonIndex.trackedCount());
    }

    /** A player dragon, stamped the way the Difficulty GUI summon stamps it, joined with the summon flag on. */
    @SuppressWarnings("unchecked")
    private static EnderDragon summon(ServerLevel end) throws Exception {
        return summonAt(end, 8.5, 8.5);
    }

    /** Force-loaded chunk (0, 0) gets entity-ticking on the chunk system's main-thread tasks; pump them here. */
    private static boolean makeEntityTicking(ServerLevel end) {
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(8, 120, 8);
        end.m_6325_(0, 0);
        long until = System.currentTimeMillis() + 10_000L;
        while (!end.m_143340_(pos) && System.currentTimeMillis() < until) {
            if (!end.m_7726_().m_8466_()) {
                java.util.concurrent.locks.LockSupport.parkNanos(1_000_000L);
            }
        }
        return end.m_143340_(pos);
    }

    @SuppressWarnings("unchecked")
    private static EnderDragon summonAt(ServerLevel end, double x, double z) throws Exception {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("minecraft", "ender_dragon"));
        Entity e = type.m_20615_(end);
        if (!(e instanceof EnderDragon dragon)) {
            return null;
        }
        dragon.m_7678_(x, 120, z, 0f, 0f);
        CompoundTag tag = PersistentDataAccess.get(dragon);
        tag.m_128379_("end_dragon_player_summon", true);
        tag.m_128359_("end_dragon_summoner", player.m_20148_().toString());
        Field f = EndDimensionStrength.class.getDeclaredField("ALLOW_INTENTIONAL_DRAGON_SPAWN");
        f.setAccessible(true);
        ThreadLocal<Boolean> allow = (ThreadLocal<Boolean>) f.get(null);
        allow.set(true);
        try {
            end.m_7967_(dragon);
        } finally {
            allow.set(false);
        }
        return dragon;
    }

    private static void callTick(ServerLevel end) throws Exception {
        Method m = EndDimensionStrength.class.getDeclaredMethod("tickDragonExtraAttacks", ServerLevel.class, long.class);
        m.setAccessible(true);
        m.invoke(null, end, System.currentTimeMillis());
    }

    /* ------------------------------------------------------------------ fix 13 */

    @SuppressWarnings("unchecked")
    private static void dummy() throws Exception {
        DifficultyConfig cfg = DifficultyConfig.get();
        boolean enabledWas = cfg.enableShadowDummyLimiter;
        StatsData data = DmzProgression.stats(player);
        Status status = data.getStatus();
        UUID activeWas = status.getActiveShadowDummyUUID();
        int percentWas = status.getShadowDummyPercent();
        CompoundTag pdata = PersistentDataAccess.get(player);
        String[] keys = {"lm_shadow_dummy_cd_until", "dmz_minigame_shadow_dummy_cooldown_until"};
        Long[] cdWas = new Long[keys.length];
        for (int i = 0; i < keys.length; i++) {
            cdWas[i] = pdata.m_128441_(keys[i]) ? pdata.m_128454_(keys[i]) : null;
            pdata.m_128473_(keys[i]);
        }
        Field protectF = ShadowDummyLimiter.class.getDeclaredField("PROTECT_UNTIL");
        protectF.setAccessible(true);
        Map<UUID, Long> protect = (Map<UUID, Long>) protectF.get(null);
        Field acceptedF = ShadowDummyLimiter.class.getDeclaredField("LAST_ACCEPTED");
        acceptedF.setAccessible(true);
        Map<UUID, UUID> accepted = (Map<UUID, UUID>) acceptedF.get(null);
        UUID me = player.m_20148_();
        cfg.enableShadowDummyLimiter = true;
        ShadowDummyLimiter.clearPlayer(me);
        Mob first = null;
        Mob second = null;
        try {
            if (!ShadowDummyLimiter.shadowAvailable()) {
                line("DUMMY", "DragonMineZ's shadow dummy is on the rig", false, "absent");
                return;
            }
            first = spawnDummy();
            status.setActiveShadowDummyUUID(first.m_20148_());
            long l0 = ShadowDummyLimiter.dummyLookups;
            ShadowDummyLimiter.pulse(player);
            long l1 = ShadowDummyLimiter.dummyLookups;
            boolean took = first.m_20148_().equals(accepted.get(me)) && first.m_20147_();
            line("ACCEPT", "a new shadow dummy is accepted and protected with one lookup by its id",
                    took && l1 - l0 == 1, "accepted " + took + ", lookups " + (l1 - l0));

            for (int i = 0; i < 10; i++) {
                ShadowDummyLimiter.pulse(player);
            }
            long l2 = ShadowDummyLimiter.dummyLookups;
            line("PROTECT", "inside the 3 s protect window each pulse does one id lookup (the protect refresh) and keeps"
                    + " it protected", l2 - l1 == 10 && first.m_20147_(), "lookups " + (l2 - l1));

            protect.remove(me);   // the window has passed
            for (int i = 0; i < 20; i++) {
                ShadowDummyLimiter.pulse(player);
            }
            long l3 = ShadowDummyLimiter.dummyLookups;
            line("STEADY", "the accepted dummy after its window: 20 pulses, no lookup at all", l3 == l2,
                    "lookups " + (l3 - l2));

            second = spawnDummy();
            status.setActiveShadowDummyUUID(second.m_20148_());
            ShadowDummyLimiter.pulse(player);
            boolean denied = second.m_213877_() && status.getActiveShadowDummyUUID() == null;
            line("DENY", "a second dummy inside the cooldown is denied and removed", denied,
                    "removed " + second.m_213877_() + ", active " + status.getActiveShadowDummyUUID());
        } finally {
            if (first != null) {
                first.m_146870_();
            }
            if (second != null) {
                second.m_146870_();
            }
            try {
                Class<?> packet = Class.forName("com.dragonminez.common.network.C2S.SummonPlayerShadowDummyC2S");
                packet.getMethod("removePenalties", ServerPlayer.class, StatsData.class).invoke(null, player, data);
            } catch (Throwable ignored) {
            }
            status.setActiveShadowDummyUUID(activeWas);
            status.setShadowDummyPercent(percentWas);
            ShadowDummyLimiter.clearPlayer(me);
            for (int i = 0; i < keys.length; i++) {
                if (cdWas[i] == null) {
                    pdata.m_128473_(keys[i]);
                } else {
                    pdata.m_128356_(keys[i], cdWas[i]);
                }
            }
            cfg.enableShadowDummyLimiter = enabledWas;
        }
    }

    private static Mob spawnDummy() {
        ServerLevel level = player.m_284548_();
        Object typeObj = ((net.minecraftforge.registries.RegistryObject<?>) MainEntities.SHADOW_DUMMY).get();
        Mob dummy = (Mob) ((EntityType<?>) typeObj).m_20615_(level);
        dummy.m_7678_(player.m_20185_() + 3, player.m_20186_(), player.m_20189_(), 0f, 0f);
        PersistentDataAccess.get(dummy).m_128379_("dmz_player_shadow", true);
        level.m_7967_(dummy);
        return dummy;
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4815 PERF " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
