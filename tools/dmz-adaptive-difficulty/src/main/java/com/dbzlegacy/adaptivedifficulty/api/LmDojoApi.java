package com.dbzlegacy.adaptivedifficulty.api;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 (Addendum 6, B1): the read-only dojo lookup DUK's Combo Kits call by reflection, so neither mod needs the
 * other to load. A dojo id is its master's UUID string (dojos are keyed by it in dojos.json, so it is stable across
 * restarts; LM has no ownership transfer). Every method: server thread only, no side effects, fast, and it answers
 * null / false instead of throwing. Bump {@link #VERSION} when anything here changes.
 */
public final class LmDojoApi {
    private LmDojoApi() {}

    public static final int VERSION = 1;

    /**
     * The id of the dojo whose plot {@code p} is standing in, or null. Location, not membership: between plots, on the
     * war ring row or outside the dojo world is null.
     */
    public static String dojoAt(ServerPlayer p) {
        try {
            if (p == null || !DojoWorld.inDojoWorld(p)) {
                return null;
            }
            Dojo d = DojoWorld.dojoOnPlot(DojoWorld.plotIndexAt(p.m_20183_()));
            return d == null || d.masterUuid == null || d.masterUuid.isBlank() ? null : d.masterUuid;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The owner (master) UUID of {@code dojoId}, or null for a bad or unknown id. */
    public static UUID owner(String dojoId) {
        try {
            Dojo d = find(dojoId);
            return d == null ? null : UUID.fromString(d.masterUuid);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** True when {@code player} may publish or delist kits for {@code dojoId}: its master or an elite. */
    public static boolean canManage(String dojoId, UUID player) {
        try {
            Dojo d = find(dojoId);
            return d != null && player != null && DojoService.canManage(player, d);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The dojo's display name, or the id itself when unknown. */
    public static String name(String dojoId) {
        try {
            Dojo d = find(dojoId);
            return d == null || d.name == null || d.name.isBlank() ? dojoId : d.name;
        } catch (RuntimeException e) {
            return dojoId;
        }
    }

    /** True while {@code dojoId} exists in the dojo store (open or closed; gone after a disband). */
    public static boolean exists(String dojoId) {
        try {
            return find(dojoId) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The dojo for an id that parses as a UUID, or null. */
    static Dojo find(String dojoId) {
        if (dojoId == null || dojoId.isBlank()) {
            return null;
        }
        String id;
        try {
            id = UUID.fromString(dojoId.trim()).toString();
        } catch (IllegalArgumentException e) {
            return null;
        }
        return DojoStore.get().dojos.get(id);
    }

    /** Boot self-test (UltraScreenSelfTest): bad input answers null / false, never throws. */
    public static void selfTest() {
        check(dojoAt(null) == null, "dojoAt(null)");
        check(owner(null) == null && owner("not-a-uuid") == null, "owner(bad id)");
        check(!canManage(null, null) && !canManage("x", UUID.randomUUID()), "canManage(bad id)");
        check("x".equals(name("x")) && name(null) == null, "name(bad id)");
        check(!exists(null) && !exists("x") && !exists(UUID.randomUUID().toString()), "exists(unknown)");
        check(VERSION == 1, "VERSION");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalStateException("LmDojoApi self-test failed: " + what);
        }
    }
}
