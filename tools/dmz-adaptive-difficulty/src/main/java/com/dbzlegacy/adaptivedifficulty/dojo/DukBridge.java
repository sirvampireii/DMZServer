package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 (Addenda 5 and 6): every call LM makes into DUK (dmzultimatekey), by reflection only, the same pattern as
 * {@code LmNativeNetwork.isDukAgent}: class and method names are string constants, each {@link Method} is cached, a
 * failed lookup is remembered (never retried per call), and any failure (DUK absent, a method missing or changed, the
 * call throws) answers null / false. LM never imports DUK code and needs no DUK to load.
 *
 * <p>Signatures checked with javap on the live DUK 10.3.3 jar (2026-12-09):
 * {@code StrikeBook.combo(ServerPlayer, String weapon, String variation) -> List<String>},
 * {@code StrikeBook.teach(UUID, String) -> boolean} (grants a learnable strike; no daily learn count),
 * {@code StrikeBook.set(ServerPlayer, String weapon, String variation, List<String>) -> List<String>} (the validation
 * errors, empty when saved). DUK's own mentor bridge passes the weapon {@code "unarmed"}. {@code DukKits} is not in
 * 10.3.3 (DUK builds it first on test): its absence is expected and silent.
 */
public final class DukBridge {
    private DukBridge() {}

    public static final String DUK_MOD_ID = "dmzultimatekey";
    static final String STRIKE_BOOK = "com.dmzlegacy.ultimatekey.combat.StrikeBook";
    static final String DUK_KITS = "com.dmzlegacy.ultimatekey.combat.kits.DukKits";
    /** DUK's weapon key for fists (MentorCombatBridge passes it to every StrikeBook call). */
    public static final String UNARMED = "unarmed";

    private static final Map<String, Method> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> FAILED = new ConcurrentHashMap<>();

    /** True when DUK is loaded (Forge ModList); false off a Forge server (self-tests). */
    public static boolean dukLoaded() {
        try {
            return net.minecraftforge.fml.ModList.get() != null
                    && net.minecraftforge.fml.ModList.get().isLoaded(DUK_MOD_ID);
        } catch (Throwable t) {
            return false;
        }
    }

    /** The cached static method, or null (DUK absent, the class or method missing, or not static). */
    static Method method(String cls, String name, Class<?>... args) {
        String key = cls + "#" + name + "/" + args.length;
        Method m = CACHE.get(key);
        if (m != null || FAILED.containsKey(key)) {
            return m;
        }
        try {
            m = Class.forName(cls).getMethod(name, args);
            if (!Modifier.isStatic(m.getModifiers())) {
                FAILED.put(key, Boolean.TRUE);
                return null;
            }
            CACHE.put(key, m);
            return m;
        } catch (ReflectiveOperationException | LinkageError e) {
            FAILED.put(key, Boolean.TRUE);
            return null;
        }
    }

    static Method comboMethod() {
        return method(STRIKE_BOOK, "combo", ServerPlayer.class, String.class, String.class);
    }

    static Method teachMethod() {
        return method(STRIKE_BOOK, "teach", UUID.class, String.class);
    }

    static Method setMethod() {
        return method(STRIKE_BOOK, "set", ServerPlayer.class, String.class, String.class, List.class);
    }

    /** True when the three StrikeBook calls a dojo style needs all resolve. */
    public static boolean strikeBookReady() {
        return dukLoaded() && comboMethod() != null && teachMethod() != null && setMethod() != null;
    }

    /** The player's current unarmed string for {@code variation}, or null (none, or DUK unavailable). */
    @SuppressWarnings("unchecked")
    public static List<String> combo(ServerPlayer p, String variation) {
        Method m = dukLoaded() ? comboMethod() : null;
        if (m == null || p == null) {
            return null;
        }
        try {
            Object r = m.invoke(null, p, UNARMED, variation);
            if (!(r instanceof List<?> l) || l.isEmpty()) {
                return null;
            }
            List<String> out = new ArrayList<>();
            for (Object o : l) {
                if (o != null) {
                    out.add(o.toString());
                }
            }
            return out.isEmpty() ? null : out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Grant {@code strike} to {@code player} (DUK ignores ids it can't teach). False when DUK is unavailable. */
    public static boolean teach(UUID player, String strike) {
        Method m = dukLoaded() ? teachMethod() : null;
        if (m == null || player == null || strike == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(null, player, strike));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Write {@code strikes} into the player's unarmed {@code variation} (validated by DUK as /combo set is). Returns
     * DUK's errors (empty when saved), or a one-item list when DUK is unavailable or the call failed.
     */
    public static List<String> set(ServerPlayer p, String variation, List<String> strikes) {
        Method m = dukLoaded() ? setMethod() : null;
        if (m == null || p == null) {
            return List.of("the combo system isn't available");
        }
        try {
            Object r = m.invoke(null, p, UNARMED, variation, new ArrayList<>(strikes));
            List<String> out = new ArrayList<>();
            if (r instanceof List<?> l) {
                for (Object o : l) {
                    if (o != null) {
                        out.add(o.toString());
                    }
                }
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return List.of("the combo system refused the change");
        }
    }

    // ------------------------------------------------------------------ Combo Kits (Addendum 6, B2 / B3)

    static Method kitsOpenMethod() {
        return method(DUK_KITS, "open", ServerPlayer.class, String.class);
    }

    static Method kitsCountMethod() {
        return method(DUK_KITS, "count", String.class);
    }

    static Method kitsChangedMethod() {
        return method(DUK_KITS, "dojoChanged", String.class);
    }

    /** Open DUK's Combo Kits screen for {@code dojoId}. False when DukKits is not there (the caller says so). */
    public static boolean openKits(ServerPlayer p, String dojoId) {
        Method m = dukLoaded() ? kitsOpenMethod() : null;
        if (m == null || p == null || dojoId == null) {
            return false;
        }
        try {
            m.invoke(null, p, dojoId);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** The number of kits DUK lists for {@code dojoId}, or -1 when DukKits does not answer. */
    public static int kitCount(String dojoId) {
        Method m = dukLoaded() ? kitsCountMethod() : null;
        if (m == null || dojoId == null) {
            return -1;
        }
        try {
            Object r = m.invoke(null, dojoId);
            return r instanceof Number n ? n.intValue() : -1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    /** Tell DUK a dojo was deleted (disband). One log line either way; never throws. */
    public static void dojoChanged(String dojoId) {
        Method m = dukLoaded() ? kitsChangedMethod() : null;
        if (m == null) {
            if (dukLoaded()) {
                AdaptiveDifficultyMod.LOGGER.info("[{}] Combo Kits: dojo {} deleted; DUK has no kit hook yet",
                        AdaptiveDifficultyMod.MOD_ID, dojoId);
            }
            return;
        }
        try {
            m.invoke(null, dojoId);
            AdaptiveDifficultyMod.LOGGER.info("[{}] Combo Kits: told DUK dojo {} was deleted",
                    AdaptiveDifficultyMod.MOD_ID, dojoId);
        } catch (ReflectiveOperationException | RuntimeException e) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] Combo Kits: DUK's dojoChanged failed for {}: {}",
                    AdaptiveDifficultyMod.MOD_ID, dojoId, e.toString());
        }
    }

    /**
     * Boot self-test pin (same idea as the DUK agent exemption test): the targets are exactly these names, bad input
     * fails closed, and with DUK loaded the three StrikeBook calls resolve (the boot log says so if DUK ever renames
     * them). DukKits may be absent.
     */
    public static String selfTest() {
        check(STRIKE_BOOK.equals("com.dmzlegacy.ultimatekey.combat.StrikeBook"), "StrikeBook class name");
        check(DUK_KITS.equals("com.dmzlegacy.ultimatekey.combat.kits.DukKits"), "DukKits class name");
        check(combo(null, "light") == null && !teach(null, "x") && !set(null, "light", List.of()).isEmpty(),
                "null player fails closed");
        check(!openKits(null, "x") && kitCount(null) == -1, "kits fail closed");
        if (!dukLoaded()) {
            return "DUK not loaded: style slotting and Combo Kits are off";
        }
        boolean book = strikeBookReady();
        if (!book) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] DUK is loaded but StrikeBook.combo/teach/set did not resolve; dojo"
                    + " styles record progress without slotting", AdaptiveDifficultyMod.MOD_ID);
        }
        return "DUK loaded: StrikeBook " + (book ? "ok" : "MISSING") + ", DukKits "
                + (kitsOpenMethod() != null ? "ok" : "absent (expected until DUK ships it)");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalStateException("DukBridge self-test failed: " + what);
        }
    }
}
