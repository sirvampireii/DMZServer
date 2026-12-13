package com.dbzlegacy.adaptivedifficulty.progression.end;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;

/**
 * 4.8.15: the Ender Dragons in The End, kept up to date by entity join / leave events so nothing on the hurt,
 * target-change or per-tick path has to walk every End entity.
 *
 * <p>Invalidation: a dragon enters on {@link EntityJoinLevelEvent} (fresh summon and chunk load alike) and leaves
 * on {@link EntityLeaveLevelEvent} (death removal, despawn/discard, chunk unload, dimension change). Reads also drop
 * anything removed or dead, so a missed leave can never report a dragon that is gone. The index belongs to one End
 * level instance: a new End level (restart, reload) or {@link LevelEvent.Unload} of the End clears it and the next
 * read primes it with a single full scan. A slow reconcile (one full scan per {@link #RECONCILE_MS}) catches a join
 * a hybrid server might not have posted; it never runs on the hurt or target-change path.
 */
public final class EndDragonIndex {

    /** Full End entity scans (prime + reconcile) since start. Probes read it to prove the hot paths do none. */
    public static volatile long fullScans;

    static final long RECONCILE_MS = 60_000L;

    private static final Set<EnderDragon> DRAGONS = ConcurrentHashMap.newKeySet();
    private static volatile ServerLevel primedFor;
    private static volatile long lastReconcileAt;

    static {
        try {
            MinecraftForge.EVENT_BUS.addListener(
                    EventPriority.LOWEST, false, EntityJoinLevelEvent.class, EndDragonIndex::onJoin);
            MinecraftForge.EVENT_BUS.addListener(
                    EventPriority.LOWEST, true, EntityLeaveLevelEvent.class, EndDragonIndex::onLeave);
            MinecraftForge.EVENT_BUS.addListener(
                    EventPriority.LOWEST, true, LevelEvent.Unload.class, EndDragonIndex::onLevelUnload);
        } catch (Throwable ignored) {
        }
    }

    private EndDragonIndex() {}

    private static void onJoin(EntityJoinLevelEvent event) {
        try {
            if (event.getEntity() instanceof EnderDragon dragon
                    && event.getLevel() instanceof ServerLevel level
                    && level == primedFor) {
                DRAGONS.add(dragon);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void onLeave(EntityLeaveLevelEvent event) {
        try {
            if (event.getEntity() instanceof EnderDragon dragon) {
                DRAGONS.remove(dragon);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        try {
            if (event.getLevel() == primedFor) {
                reset();
            }
        } catch (Throwable ignored) {
        }
    }

    static void reset() {
        DRAGONS.clear();
        primedFor = null;
        lastReconcileAt = 0L;
    }

    /** One full scan the first time this End level is asked about (no per-tick or per-hit scans). */
    private static void ensurePrimed(ServerLevel end) {
        if (end == primedFor) {
            return;
        }
        DRAGONS.clear();
        primedFor = end;
        scanInto(end);
        lastReconcileAt = System.currentTimeMillis();
    }

    private static void scanInto(ServerLevel end) {
        fullScans++;
        try {
            for (Entity e : end.m_8583_()) {
                if (e instanceof EnderDragon dragon && dragon.m_6084_()) {
                    DRAGONS.add(dragon);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called from the End pulse; at most one full scan per {@link #RECONCILE_MS}. */
    static void reconcile(ServerLevel end, long now) {
        if (end == null) {
            return;
        }
        ensurePrimed(end);
        if (now - lastReconcileAt < RECONCILE_MS) {
            return;
        }
        lastReconcileAt = now;
        scanInto(end);
    }

    /** True when no dragon is tracked: callers skip all dragon work. Primes on first use. */
    static boolean isEmpty(ServerLevel end) {
        if (end == null) {
            return true;
        }
        ensurePrimed(end);
        if (DRAGONS.isEmpty()) {
            return true;
        }
        DRAGONS.removeIf(d -> d == null || d.m_213877_() || d.m_9236_() != end);
        return DRAGONS.isEmpty();
    }

    /** Living dragons in {@code end}, same contract as the old full scan (alive only). */
    static List<EnderDragon> living(ServerLevel end) {
        List<EnderDragon> out = new ArrayList<>();
        if (isEmpty(end)) {
            return out;
        }
        for (EnderDragon d : DRAGONS) {
            if (d != null && d.m_6084_() && !d.m_213877_() && d.m_9236_() == end) {
                out.add(d);
            }
        }
        return out;
    }

    /** Tracked dragon count (probe / telemetry). */
    public static int trackedCount() {
        return DRAGONS.size();
    }
}
