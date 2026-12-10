package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.LineageStep;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.PlayerRecord;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.StyleProgress;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.TaughtStyle;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 (Addendum 5): named dojo styles, taught by sparring.
 *
 * <p>A master or elite snapshots a set of unarmed combo strings (their current DUK loadout, or a dojo style they fully
 * learned) under a name. Disciples of that dojo learn it a tier at a time by sparring its creator: every counted board
 * spar (the {@link BoardSpar#countedRule}) rolls {@link #LEARN_CHANCE}; at most {@link #PER_SPAR} step a spar,
 * {@link #PER_DAY} a day per style, {@link #COOLDOWN_MS} after a success (DUK 10.3.3's mentor teaching numbers:
 * learnChance 0.06, learnPerSpar 1, learnPerDay 2, learnCooldownMinutes 10). Each unlocked tier is taught (each strike
 * first, which grants ownership, as DUK's MentorCombatBridge.teach does) and then slotted into the disciple's unarmed
 * loadout, overwriting those variations the same way /combo style does.
 *
 * <p>Tiers are DUK's mentor-style groups as the 10.3.3 jar's {@code mentor_styles.json} lists them, minus stance and
 * passive (a dojo style carries strike strings only).
 */
public final class DojoStyles {
    private DojoStyles() {}

    public static final double LEARN_CHANCE = 0.06;
    public static final int PER_SPAR = 1;
    public static final int PER_DAY = 2;
    public static final long COOLDOWN_MS = 10L * 60L * 1000L;
    public static final int NAME_MIN = 3;
    public static final int NAME_MAX = 24;
    /** Styles one dojo may hold. */
    public static final int MAX_PER_DOJO = 20;
    static final long DAY_MS = 24L * 60L * 60L * 1000L;

    /** The tier groups, in teaching order (DUK 10.3.3 mentor_styles.json "groups"). */
    public static final String[][] TIERS = {
        {"light", "heavy"},
        {"fwd_light", "back_light", "air_light", "air_heavy", "kick", "fwd_heavy", "back_heavy"},
        {"light>power", "kick>power"},
        {"fwd_light>power"},
    };
    public static final String[] TIER_NAMES = {"Basics", "Variations", "Finishers", "Secret move"};

    /** Every variation a style can carry, in tier order. */
    public static List<String> allVariations() {
        List<String> out = new ArrayList<>();
        for (String[] t : TIERS) {
            out.addAll(List.of(t));
        }
        return out;
    }

    /** "forward light", "light finisher": a variation as a player says it. */
    public static String variationName(String v) {
        if (v == null) {
            return "";
        }
        boolean fin = v.endsWith(">power");
        String base = fin ? v.substring(0, v.length() - ">power".length()) : v;
        String words = base.replace("fwd_", "forward ").replace("back_", "back ").replace("air_", "air ")
                .replace('_', ' ');
        return fin ? words + " finisher" : words + " string";
    }

    // ------------------------------------------------------------------ lookups

    /** The style with {@code id} in any dojo, or null. */
    public static TaughtStyle find(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        for (Dojo d : DojoStore.get().dojos.values()) {
            for (TaughtStyle s : d.taughtStyles) {
                if (id.equals(s.id)) {
                    return s;
                }
            }
        }
        return null;
    }

    /** The dojo holding style {@code id}, or null. */
    public static Dojo dojoOfStyle(String id) {
        for (Dojo d : DojoStore.get().dojos.values()) {
            for (TaughtStyle s : d.taughtStyles) {
                if (s.id.equals(id)) {
                    return d;
                }
            }
        }
        return null;
    }

    /** True when the style has strings for tier {@code t}. */
    public static boolean hasTier(TaughtStyle s, int t) {
        for (String v : TIERS[t]) {
            List<String> l = s.combos.get(v);
            if (l != null && !l.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** The next tier to learn after {@code learned} passed groups, or -1 when the style is finished. */
    public static int nextTier(TaughtStyle s, int learned) {
        for (int t = Math.max(0, learned); t < TIERS.length; t++) {
            if (hasTier(s, t)) {
                return t;
            }
        }
        return -1;
    }

    public static StyleProgress progress(UUID player, String styleId) {
        PlayerRecord r = player == null ? null : DojoStore.get().players.get(player.toString());
        return r == null || r.dojoStyles == null ? null : r.dojoStyles.get(styleId);
    }

    public static int learned(UUID player, TaughtStyle s) {
        StyleProgress p = progress(player, s.id);
        return p == null ? 0 : p.learned;
    }

    public static boolean finished(UUID player, TaughtStyle s) {
        return nextTier(s, learned(player, s)) < 0;
    }

    /** True while the creator is still master or elite of the style's dojo (it teaches); false: dormant. */
    public static boolean teaching(Dojo d, TaughtStyle s) {
        try {
            return d != null && d.open && DojoService.canManage(UUID.fromString(s.creatorUuid), d);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Steps learned today on {@code s} (0 on a new UTC day). */
    public static int today(UUID player, TaughtStyle s, long now) {
        StyleProgress p = progress(player, s.id);
        return p == null || p.day != now / DAY_MS ? 0 : p.today;
    }

    /** Players who passed tier {@code t} of {@code s} (the creator's students line). */
    public static int studentsPast(TaughtStyle s, int t) {
        int n = 0;
        for (Map.Entry<String, PlayerRecord> e : DojoStore.get().players.entrySet()) {
            if (e.getKey().equals(s.creatorUuid) || e.getValue().dojoStyles == null) {
                continue;
            }
            StyleProgress p = e.getValue().dojoStyles.get(s.id);
            if (p != null && p.learned > t) {
                n++;
            }
        }
        return n;
    }

    /** Styles {@code player} fully learned, from any dojo, newest first. */
    public static List<TaughtStyle> learnedStyles(UUID player) {
        List<TaughtStyle> out = new ArrayList<>();
        PlayerRecord r = player == null ? null : DojoStore.get().players.get(player.toString());
        if (r == null || r.dojoStyles == null) {
            return out;
        }
        for (String id : r.dojoStyles.keySet()) {
            TaughtStyle s = find(id);
            if (s != null && finished(player, s)) {
                out.add(0, s);
            }
        }
        return out;
    }

    /** "Wolf Fang Style (mentor Yamcha) > Tiger Fist (Dragon Hall, Bob)"; "" for none. */
    public static String lineageText(TaughtStyle s) {
        StringBuilder b = new StringBuilder();
        for (LineageStep st : s.lineage) {
            if (b.length() > 0) {
                b.append(" > ");
            }
            b.append(st.style);
            if ("mentor".equals(st.kind)) {
                b.append(st.place.isBlank() ? " (a mentor style)" : " (mentor " + st.place + ")");
            } else {
                b.append(" (").append(st.place).append(st.teacher.isBlank() ? "" : ", " + st.teacher).append(")");
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ creation

    /** Why {@code name} can't name a new style in {@code d}, or null. */
    public static String nameProblem(Dojo d, String name) {
        String n = name == null ? "" : name.trim();
        if (n.length() < NAME_MIN || n.length() > NAME_MAX) {
            return "A style name is " + NAME_MIN + " to " + NAME_MAX + " characters. Type one in the Name box.";
        }
        if (!n.matches("[A-Za-z0-9' -]+")) {
            return "Use letters, numbers, spaces, dashes or apostrophes in the name.";
        }
        if (d != null) {
            for (TaughtStyle s : d.taughtStyles) {
                if (s.name.equalsIgnoreCase(n)) {
                    return d.name + " already has a style called " + s.name + ". Pick another name.";
                }
            }
        }
        return null;
    }

    /**
     * Create a style in {@code d} for {@code p}. {@code sourceId} empty: the player's current unarmed loadout; else a
     * dojo style they fully learned (its strings and lineage). {@code basedOnId}: a learned dojo style the loadout is
     * based on (ignored when {@code sourceId} is set); {@code mentorStyle}: a mentor style name they typed (used when
     * neither id is set). Returns the new style, or null with the reason in {@code why[0]}.
     */
    public static TaughtStyle create(ServerPlayer p, Dojo d, String name, String sourceId, String basedOnId,
            String mentorStyle, String[] why) {
        UUID me = p.m_20148_();
        if (d == null || !d.open) {
            why[0] = "Your dojo is closed, so it can't take a new style.";
            return null;
        }
        if (!DojoService.canManage(me, d)) {
            why[0] = "Only the master or an elite can create a style.";
            return null;
        }
        if (d.taughtStyles.size() >= MAX_PER_DOJO) {
            why[0] = d.name + " already has " + MAX_PER_DOJO + " styles, the most a dojo can hold.";
            return null;
        }
        String bad = nameProblem(d, name);
        if (bad != null) {
            why[0] = bad;
            return null;
        }
        TaughtStyle s = new TaughtStyle();
        s.id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString(ThreadLocalRandom.current().nextInt(1296),
                36);
        s.name = name.trim();
        s.creatorUuid = me.toString();
        s.creatorName = p.m_7755_().getString();
        s.createdAt = System.currentTimeMillis();
        TaughtStyle from = sourceId == null || sourceId.isBlank() ? null : find(sourceId);
        if (sourceId != null && !sourceId.isBlank()) {
            if (from == null || !finished(me, from)) {
                why[0] = "You can only copy a dojo style you have fully learned.";
                return null;
            }
            s.source = "style:" + from.id;
            for (Map.Entry<String, List<String>> e : from.combos.entrySet()) {
                s.combos.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
        } else {
            if (!DukBridge.strikeBookReady()) {
                why[0] = "The combo system isn't on this server right now, so your loadout can't be read.";
                return null;
            }
            s.source = "loadout";
            for (String v : allVariations()) {
                List<String> l = DukBridge.combo(p, v);
                if (l != null && !l.isEmpty()) {
                    s.combos.put(v, l);
                }
            }
            if (s.combos.isEmpty()) {
                why[0] = "Your loadout has no unarmed strings to copy. Set some with /combo set first.";
                return null;
            }
        }
        TaughtStyle base = from != null ? from : basedOnId == null || basedOnId.isBlank() ? null : find(basedOnId);
        if (base != null && from == null && !finished(me, base)) {
            why[0] = "A style can only be based on a dojo style you have fully learned.";
            return null;
        }
        if (base != null) {
            Dojo bd = dojoOfStyle(base.id);
            for (LineageStep st : base.lineage) {
                s.lineage.add(copy(st));
            }
            LineageStep st = new LineageStep();
            st.style = base.name;
            st.place = bd == null ? "a disbanded dojo" : bd.name;
            st.teacher = base.creatorName;
            st.kind = "dojo";
            s.lineage.add(st);
            s.basedOn = base.name;
        } else if (mentorStyle != null && !mentorStyle.isBlank()) {
            s.lineage.add(mentorStep(mentorStyle.trim()));
            s.basedOn = mentorStyle.trim();
        }
        d.taughtStyles.add(s);
        DojoStore.get().markDirty();
        AdaptiveDifficultyMod.LOGGER.info("[{}] dojo style {} '{}' created in {} by {} from {} ({} strings, lineage {})",
                AdaptiveDifficultyMod.MOD_ID, s.id, s.name, d.name, s.creatorName, s.source, s.combos.size(),
                s.lineage.size());
        return s;
    }

    static LineageStep copy(LineageStep o) {
        LineageStep st = new LineageStep();
        st.style = o.style;
        st.place = o.place;
        st.teacher = o.teacher;
        st.kind = o.kind;
        return st;
    }

    /** A typed mentor style: matched against DUK's mentor_styles.json (style name or mentor) when it is there. */
    static LineageStep mentorStep(String typed) {
        LineageStep st = new LineageStep();
        st.kind = "mentor";
        st.style = typed.length() > 40 ? typed.substring(0, 40) : typed;
        try {
            Path f = net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get()
                    .resolve("dmzultimatekey/yami/mentor_styles.json");
            if (Files.isRegularFile(f)) {
                try (Reader r = Files.newBufferedReader(f)) {
                    JsonElement root = JsonParser.parseReader(r);
                    JsonObject styles = root.isJsonObject() && root.getAsJsonObject().has("styles")
                            ? root.getAsJsonObject().getAsJsonObject("styles") : null;
                    String want = typed.toLowerCase(Locale.ROOT).replace(" ", "");
                    if (styles != null) {
                        for (Map.Entry<String, JsonElement> e : styles.entrySet()) {
                            if (!e.getValue().isJsonObject()) {
                                continue;
                            }
                            String name = e.getValue().getAsJsonObject().has("name")
                                    ? e.getValue().getAsJsonObject().get("name").getAsString() : e.getKey();
                            if (e.getKey().equalsIgnoreCase(want)
                                    || name.toLowerCase(Locale.ROOT).replace(" ", "").equals(want)) {
                                st.style = name;
                                st.place = Character.toUpperCase(e.getKey().charAt(0)) + e.getKey().substring(1);
                                st.teacher = st.place;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Exception | LinkageError ignored) {
            // the typed name stands as it is
        }
        return st;
    }

    // ------------------------------------------------------------------ teaching

    /** The open dojo {@code player} is a disciple of (through their master bond), or null. */
    public static Dojo discipleDojo(UUID player) {
        SparStore.MentorBond b = player == null ? null : SparStore.get().bondsByPlayer.get(player.toString());
        if (b == null || b.mentorUuid == null || b.mentorUuid.isBlank()) {
            return null;
        }
        Dojo d = DojoService.byMaster(b.mentorUuid);
        return d != null && d.open && DojoService.disciples(d).contains(player.toString()) ? d : null;
    }

    /** BoardSpar.settle, a counted spar: either fighter may be the other's teacher. */
    public static void onCountedSpar(MinecraftServer server, UUID a, UUID b) {
        DoubleSupplier rng = () -> ThreadLocalRandom.current().nextDouble();
        if (tryTeach(server, a, b, rng, System.currentTimeMillis()) == null) {
            tryTeach(server, b, a, rng, System.currentTimeMillis());
        }
    }

    /**
     * One counted spar between {@code teacher} and {@code learner}: roll each unfinished style the teacher created in
     * the learner's dojo, oldest first, and stop at the first success ({@link #PER_SPAR}). Returns the style that
     * advanced, or null. {@code rng} and {@code now} are injectable for the probe.
     */
    public static TaughtStyle tryTeach(MinecraftServer server, UUID teacher, UUID learner, DoubleSupplier rng, long now) {
        if (teacher == null || learner == null || teacher.equals(learner)) {
            return null;
        }
        Dojo d = discipleDojo(learner);
        if (d == null || !DojoService.canManage(teacher, d)) {
            return null;
        }
        PlayerRecord rec = null;
        int steps = 0;
        for (TaughtStyle s : new ArrayList<>(d.taughtStyles)) {
            if (steps >= PER_SPAR || !s.creatorUuid.equals(teacher.toString()) || finished(learner, s)) {
                continue;
            }
            if (rec == null) {
                rec = DojoStore.get().player(learner.toString(), null);
            }
            StyleProgress pr = rec.dojoStyles.computeIfAbsent(s.id, k -> new StyleProgress());
            long day = now / DAY_MS;
            if (pr.day != day) {
                pr.day = day;
                pr.today = 0;
            }
            if (pr.today >= PER_DAY || (pr.lastLearnAt > 0 && now - pr.lastLearnAt < COOLDOWN_MS)) {
                continue;
            }
            if (rng.getAsDouble() >= LEARN_CHANCE) {
                continue;
            }
            int tier = nextTier(s, pr.learned);
            pr.learned = tier + 1;
            pr.today++;
            pr.lastLearnAt = now;
            steps++;
            DojoStore.get().markDirty();
            AdaptiveDifficultyMod.LOGGER.info("[{}] dojo style {} '{}': {} learned {} from {}",
                    AdaptiveDifficultyMod.MOD_ID, s.id, s.name, learner, TIER_NAMES[tier], s.creatorName);
            ServerPlayer on = server == null ? null : server.m_6846_().m_11259_(learner);
            slotPending(on, learner, rec, s, pr);
            return s;
        }
        return null;
    }

    /** Teach and slot every learned tier of {@code s} not yet in the player's loadout. */
    public static void slotPending(ServerPlayer p, UUID learner, PlayerRecord rec, TaughtStyle s, StyleProgress pr) {
        if (pr.slotted >= pr.learned) {
            return;
        }
        if (p == null) {
            return;                                         // offline: slotted at their next login
        }
        if (!DukBridge.strikeBookReady()) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] dojo style {}: DUK's StrikeBook is not available; {} keeps the"
                    + " progress, nothing slotted", AdaptiveDifficultyMod.MOD_ID, s.id, p.m_7755_().getString());
            if (!rec.styleSlotWarned) {
                rec.styleSlotWarned = true;
                DojoStore.get().markDirty();
                tell(p, "You learned part of " + s.name + " from " + s.creatorName + ". The combo system isn't on this"
                        + " server right now, so it goes into your moves once it's back.");
            }
            return;
        }
        for (int t = pr.slotted; t < pr.learned; t++) {
            if (!hasTier(s, t)) {
                continue;
            }
            List<String> failed = new ArrayList<>();
            for (String v : TIERS[t]) {
                List<String> l = s.combos.get(v);
                if (l != null) {
                    for (String strike : l) {
                        DukBridge.teach(learner, strike);   // ownership first, as DUK's mentor bridge does
                    }
                }
            }
            for (String v : TIERS[t]) {
                List<String> l = s.combos.get(v);
                if (l == null || l.isEmpty()) {
                    continue;
                }
                List<String> errs = DukBridge.set(p, v, l);
                if (!errs.isEmpty()) {
                    failed.add(variationName(v) + " (" + errs.get(0) + ")");
                    AdaptiveDifficultyMod.LOGGER.warn("[{}] dojo style {}: slotting {} for {} failed: {}",
                            AdaptiveDifficultyMod.MOD_ID, s.id, v, p.m_7755_().getString(), errs);
                }
            }
            String what = s.name + "'s " + TIER_NAMES[t].toLowerCase(Locale.ROOT);
            if (failed.isEmpty()) {
                tell(p, "You picked up " + what + " from " + s.creatorName + " - slotted into your moves.");
            } else {
                tell(p, "You picked up " + what + " from " + s.creatorName + ", but some strings couldn't go into your"
                        + " moves: " + String.join(", ", failed) + ". The rest are slotted.");
            }
        }
        pr.slotted = pr.learned;
        DojoStore.get().markDirty();
    }

    /** Login: slot any learned tier that missed its slot (offline at the spar's end, or DUK was away). */
    public static void onLogin(ServerPlayer p) {
        if (p == null || !DukBridge.strikeBookReady()) {
            return;
        }
        PlayerRecord rec = DojoStore.get().players.get(p.m_20148_().toString());
        if (rec == null || rec.dojoStyles == null) {
            return;
        }
        for (Map.Entry<String, StyleProgress> e : new LinkedHashMap<>(rec.dojoStyles).entrySet()) {
            TaughtStyle s = find(e.getKey());
            if (s != null && e.getValue().slotted < e.getValue().learned) {
                slotPending(p, p.m_20148_(), rec, s, e.getValue());
            }
        }
    }

    /** Disband: the dojo's styles and everyone's progress on them are gone. Returns how many styles. */
    public static int forgetDojo(Dojo d) {
        if (d == null || d.taughtStyles.isEmpty()) {
            return 0;
        }
        List<String> ids = new ArrayList<>();
        for (TaughtStyle s : d.taughtStyles) {
            ids.add(s.id);
        }
        for (PlayerRecord r : DojoStore.get().players.values()) {
            if (r.dojoStyles != null) {
                r.dojoStyles.keySet().removeAll(ids);
            }
        }
        d.taughtStyles.clear();
        DojoStore.get().markDirty();
        return ids.size();
    }

    static void tell(ServerPlayer p, String text) {
        com.dbzlegacy.adaptivedifficulty.util.DmzRewards.msg(p,
                com.dbzlegacy.adaptivedifficulty.util.LmChat.info("Dojo", text));
    }

    /** Boot self-test: tier order and skipping, names, the lineage text. */
    public static void selfTest() {
        TaughtStyle s = new TaughtStyle();
        s.combos.put("light", List.of("jab_l"));
        s.combos.put("light>power", List.of("hammer"));
        check(nextTier(s, 0) == 0 && nextTier(s, 1) == 2 && nextTier(s, 3) == -1, "tiers skip an empty group");
        check(TIERS.length == 4 && TIER_NAMES.length == 4 && allVariations().size() == 12, "tier groups");
        check(LEARN_CHANCE == 0.06 && PER_SPAR == 1 && PER_DAY == 2 && COOLDOWN_MS == 600_000L, "DUK mentor numbers");
        check(nameProblem(null, "ab") != null && nameProblem(null, "Tiger Fist") == null
                && nameProblem(null, "bad_name!") != null, "names");
        check("forward light string".equals(variationName("fwd_light"))
                && "kick finisher".equals(variationName("kick>power")), "variation names");
        LineageStep m = new LineageStep();
        m.kind = "mentor";
        m.style = "Wolf Fang Style";
        m.place = "Yamcha";
        LineageStep k = new LineageStep();
        k.style = "Tiger Fist";
        k.place = "Dragon Hall";
        k.teacher = "Bob";
        s.lineage.add(m);
        s.lineage.add(k);
        check("Wolf Fang Style (mentor Yamcha) > Tiger Fist (Dragon Hall, Bob)".equals(lineageText(s)), "lineage text");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalStateException("DojoStyles self-test failed: " + what);
        }
    }
}
