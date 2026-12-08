package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.util.LmChat;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * LM 4.8.4 (Part A): the six dojo trophies. 4.8.11 (addendum 3): each one the dojo holds gives every member +2% TP
 * gain and +2% mastery gain ({@link TrophyBonus}); a trophy changes no stat, points, clout or prestige. Each is earned once, the first time its condition is met, and kept on the dojo record ({@link Dojo#trophies}:
 * which, when, which dojo), so a closed and reopened dojo keeps them and a disbanded dojo loses them with its record.
 *
 * <p>In the trophy hall each earned trophy stands on its own plinth (the layout's {@link DojoLayout#trophyPlinths},
 * one per trophy in enum order): the plinth block, the trophy item on top (an item display entity with a fixed UUID
 * per dojo and trophy, so a re-place never doubles it), and a waxed plaque sign on the plinth's face toward the room
 * (what, when, which dojo). Placed by code after every build of the plot, from the record, never from the structure
 * files, like the hall's banners ({@link DojoPlacer#putBanner}). The trophies are part of the build signature
 * ({@link DojoState#trophies}), so a newly earned one goes up at the next build check without rebuilding a part.
 */
public final class DojoTrophies {
    private DojoTrophies() {}

    /** The six trophies, in plinth order. Thresholds are owner picks (Spar Host 100, Ranked Force 100). */
    public enum Trophy {
        FIRST_BLOOD("first_blood", "First Blood", "minecraft:iron_sword", "Win your first war bout."),
        WAR_CHAMPION("war_champion", "War Champion", "minecraft:golden_sword", "Win a dojo war."),
        FLAWLESS_WAR("flawless_war", "Flawless War", "minecraft:diamond_sword", "Win a war without losing a bout."),
        SPAR_HOST("spar_host", "Spar Host", "minecraft:bell", "Host " + 100 + " board spars in your rings."),
        RANKED_FORCE("ranked_force", "Ranked Force", "minecraft:totem_of_undying",
                "Members win " + 100 + " ranked spars."),
        SEASON_CHAMPION("season_champion", "Season Champion", "minecraft:nether_star",
                "Finish a season first in clout.");

        public final String id;
        public final String label;
        public final String item;
        public final String condition;

        Trophy(String id, String label, String item, String condition) {
            this.id = id;
            this.label = label;
            this.item = item;
            this.condition = condition;
        }

        public static Trophy of(String id) {
            for (Trophy t : values()) {
                if (t.id.equals(id)) {
                    return t;
                }
            }
            return null;
        }
    }

    /** Spar Host: board spars hosted in the dojo's rings (the dojo's {@code hostedSpars} counter). */
    public static final int SPAR_HOST_SPARS = 100;
    /** Ranked Force: ranked spars won by members (the dojo-level {@code memberRankedWins} counter). */
    public static final int RANKED_FORCE_WINS = 100;
    /** The tag every trophy display entity carries. */
    public static final String TAG = "lm_trophy";

    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    // ------------------------------------------------------------------ the record

    /** The trophy {@code t} as {@code d} earned it, or null. */
    public static DojoStore.Trophy earned(Dojo d, Trophy t) {
        if (d == null || d.trophies == null) {
            return null;
        }
        for (DojoStore.Trophy r : d.trophies) {
            if (r != null && t.id.equals(r.id)) {
                return r;
            }
        }
        return null;
    }

    public static boolean has(Dojo d, Trophy t) {
        return earned(d, t) != null;
    }

    /** One bit per earned trophy (enum ordinal); the build signature carries it. */
    public static int mask(Dojo d) {
        int m = 0;
        for (Trophy t : Trophy.values()) {
            if (has(d, t)) {
                m |= 1 << t.ordinal();
            }
        }
        return m;
    }

    public static int count(Dojo d) {
        return Integer.bitCount(mask(d));
    }

    /** 4.8.5: the trophy toast opens Dojo &gt; Trophies. */
    public static final String TROPHIES_ACTION = "go:dojo|dojo_trophies";

    /**
     * Give {@code d} trophy {@code t} if it has not got it: the record (now, this dojo), a line to members online, and
     * a build check so it goes up in the trophy hall. Re-earning a trophy later does nothing. True when it was new.
     */
    public static boolean award(MinecraftServer server, Dojo d, Trophy t) {
        if (record(d, t) == null) {
            return false;
        }
        DojoStore.get().markDirty();
        AdaptiveDifficultyMod.LOGGER.info("[{}] dojo {} earned the {} trophy", AdaptiveDifficultyMod.MOD_ID, d.name,
                t.label);
        if (server == null) {
            server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        }
        if (server != null) {
            String line = LmChat.info("Dojo", UltraStyle.VALUE + d.name + UltraStyle.LABEL + " earned the "
                    + UltraStyle.VALUE + t.label + UltraStyle.LABEL + " trophy. "
                    + (DojoService.tier(d, DojoCatalog.TROPHY) > 0 ? "It now stands in your trophy hall."
                    : "Build the trophy hall to put it on display."));
            List<String> members = new ArrayList<>(DojoService.disciples(d));
            members.add(0, d.masterUuid);
            for (String u : members) {
                try {
                    ServerPlayer p = server.m_6846_().m_11259_(UUID.fromString(u));
                    if (p != null) {
                        // 4.8.5 (E2): a HUD player reads the same words as a dojo toast that opens the Trophies page.
                        com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.toastOrChat(p, line,
                                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR,
                                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.accentOf("dojo"), TROPHIES_ACTION,
                                com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.WAR_TOAST_MS);
                    }
                } catch (IllegalArgumentException ignored) {
                    // not a UUID: skip
                }
            }
            if (d.open) {
                DojoWorld.ensureBuilt(server, d);
            }
        }
        return true;
    }

    /** Add {@code t} to {@code d}'s record (now, this dojo) unless it is there; the new entry, or null. No side effects. */
    static DojoStore.Trophy record(Dojo d, Trophy t) {
        if (d == null || t == null || has(d, t)) {
            return null;
        }
        if (d.trophies == null) {
            d.trophies = new ArrayList<>();
        }
        DojoStore.Trophy r = new DojoStore.Trophy();
        r.id = t.id;
        r.at = System.currentTimeMillis();
        r.dojo = d.masterUuid;
        r.dojoName = d.name;
        d.trophies.add(r);
        return r;
    }

    // ------------------------------------------------------------------ unlock hooks

    /** First Blood: a war bout won by {@code d}'s side (DojoWar bout recording). */
    public static void onWarBoutWon(MinecraftServer server, Dojo d) {
        award(server, d, Trophy.FIRST_BLOOD);
    }

    /** War Champion, and Flawless War when the losing side won no bout (DojoWar.endWar). */
    public static void onWarWon(MinecraftServer server, Dojo d, int loserScore) {
        award(server, d, Trophy.WAR_CHAMPION);
        if (loserScore == 0) {
            award(server, d, Trophy.FLAWLESS_WAR);
        }
    }

    /** Spar Host: after {@code d}'s hosted board spar counter went up. */
    public static void onHosted(MinecraftServer server, Dojo d) {
        if (d != null && d.hostedSpars >= SPAR_HOST_SPARS) {
            award(server, d, Trophy.SPAR_HOST);
        }
    }

    /** Ranked Force: a ranked spar won by a member of {@code d}; counts it on the dojo, then checks the trophy. */
    public static void onRankedWin(MinecraftServer server, Dojo d) {
        if (d == null) {
            return;
        }
        d.memberRankedWins++;
        DojoStore.get().markDirty();
        if (d.memberRankedWins >= RANKED_FORCE_WINS) {
            award(server, d, Trophy.RANKED_FORCE);
        }
    }

    /** Season Champion: {@code top} finished the season first in clout (checked before the clout is archived). */
    public static void onSeasonTop(MinecraftServer server, Dojo top) {
        if (top != null && top.clout > 0) {
            award(server, top, Trophy.SEASON_CHAMPION);
        }
    }

    // ------------------------------------------------------------------ Dojo Home

    /** "28 Nov 2026" for a trophy's time, in the server's zone. */
    public static String date(long at) {
        return DATE.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()));
    }

    /** The condition of a locked trophy, with the progress where there is a count. */
    public static String progress(Dojo d, Trophy t) {
        return switch (t) {
            case SPAR_HOST -> "host " + SPAR_HOST_SPARS + " board spars (" + Math.min(d.hostedSpars, SPAR_HOST_SPARS)
                    + " so far)";
            case RANKED_FORCE -> "members win " + RANKED_FORCE_WINS + " ranked spars ("
                    + Math.min(d.memberRankedWins, RANKED_FORCE_WINS) + " so far)";
            case FIRST_BLOOD -> "win a war bout";
            case WAR_CHAMPION -> "win a dojo war";
            case FLAWLESS_WAR -> "win a war without losing a bout";
            case SEASON_CHAMPION -> "finish a season first in clout";
        };
    }

    /**
     * The Dojo Home trophy lines: a header with the count, then every trophy, earned (with its date) or locked (with
     * its condition), and where they are shown.
     */
    public static List<String> homeLines(Dojo d) {
        List<String> out = new ArrayList<>();
        // 4.8.11 (addendum 3): what the trophies give, the dojo's total, and +2% on each one held.
        double total = TrophyBonus.forDojo(d);
        out.add(UltraStyle.header("Trophies") + UltraStyle.LABEL + " - " + count(d) + " of " + Trophy.values().length
                + " earned, " + TrophyBonus.percent(total) + " TP and mastery");
        out.add(UltraStyle.LABEL + "Each trophy held gives every member " + TrophyBonus.percent(TrophyBonus.PER_TROPHY)
                + " TP and " + TrophyBonus.percent(TrophyBonus.PER_TROPHY) + " mastery.");
        for (Trophy t : Trophy.values()) {
            DojoStore.Trophy r = earned(d, t);
            out.add(r != null
                    ? UltraStyle.VALUE + t.label + UltraStyle.LABEL + " - earned " + date(r.at) + UltraStyle.GREEN + ", "
                            + TrophyBonus.percent(TrophyBonus.PER_TROPHY)
                    : UltraStyle.dim(t.label + " - locked: " + progress(d, t)));
        }
        if (count(d) > 0 && DojoService.tier(d, DojoCatalog.TROPHY) <= 0) {
            out.add(UltraStyle.LABEL + "Build the trophy hall (Upgrades) to show them in your dojo.");
        }
        return out;
    }

    // ------------------------------------------------------------------ in the world

    /** The fixed UUID of {@code master}'s display entity for trophy {@code t}. */
    public static UUID entityId(String master, Trophy t) {
        return UUID.nameUUIDFromBytes(("lm-trophy|" + master + "|" + t.id).getBytes(StandardCharsets.UTF_8));
    }

    /** Plot position of trophy {@code t}'s plinth, or null when the layout has no spot for it. */
    public static int[] plinth(Trophy t) {
        DojoLayout l = DojoLayout.get();
        return l == null || t.ordinal() >= l.trophyPlinths.size() ? null : l.trophyPlinths.get(t.ordinal());
    }

    /** The side of a plinth its plaque hangs on: toward the middle of the trophy hall, along the longer offset. */
    public static Direction face(int[] plinth) {
        DojoLayout l = DojoLayout.get();
        List<int[]> boxes = l == null ? null : l.boxes.get("trophy_hall");
        if (boxes == null || boxes.isEmpty()) {
            return Direction.NORTH;
        }
        int[] b = boxes.get(0);
        double dx = (b[0] + b[3]) / 2.0 - plinth[0];
        double dz = (b[2] + b[5]) / 2.0 - plinth[2];
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? Direction.EAST : Direction.WEST;
        }
        return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /**
     * Put {@code d}'s earned trophies up in its trophy hall on plot {@code d.plot}: first every trophy display of this
     * plot is taken down (by its fixed UUID and by tag inside the trophy hall), then, when the trophy hall is built,
     * each earned trophy gets its lit plinth (a light over it), item and plaque, and (4.8.5 D5) each trophy not earned
     * yet its unlit plinth and a "Not earned yet" plaque, so the hall shows at a distance what is still to win. Runs
     * after every build of the plot (DojoWorld.ensureBuilt); placing again sets the same blocks. Returns how many
     * trophies stand.
     */
    public static int place(ServerLevel level, Dojo d) {
        DojoLayout l = DojoLayout.get();
        if (level == null || l == null || d == null || d.plot < 0) {
            return 0;
        }
        BlockPos c = DojoWorld.plotCorner(d.plot);
        for (Trophy t : Trophy.values()) {
            Entity e = level.m_8791_(entityId(d.masterUuid, t));
            if (e != null) {
                e.m_146870_();
            }
        }
        List<int[]> boxes = l.boxes.get("trophy_hall");
        if (boxes != null) {
            for (int[] b : boxes) {
                AABB box = new AABB(c.m_123341_() + b[0], c.m_123342_() + b[1], c.m_123343_() + b[2],
                        c.m_123341_() + b[3] + 1, c.m_123342_() + b[4] + 2, c.m_123343_() + b[5] + 1);
                for (Entity e : level.m_6249_(null, box, x -> x.m_19880_().contains(TAG))) {
                    e.m_146870_();
                }
            }
        }
        if (DojoService.tier(d, DojoCatalog.TROPHY) <= 0) {
            return 0;
        }
        int n = 0;
        for (Trophy t : Trophy.values()) {
            DojoStore.Trophy r = earned(d, t);
            int[] at = plinth(t);
            if (at == null) {
                continue;
            }
            try {
                // 4.8.5 D5: every trophy has its plinth, so an unearned one reads at a distance: earned is the lit
                // plinth (chiseled quartz, a light over it, the item, the plaque); unearned the unlit one (polished
                // blackstone, no item, no light, a "Not earned yet" plaque). Both re-placed on every build.
                BlockPos pos = c.m_7918_(at[0], at[1], at[2]);
                level.m_7731_(pos, (r != null ? Blocks.f_50282_ : Blocks.f_50734_).m_49966_(), 3);
                level.m_7731_(pos.m_6630_(1), (r != null ? Blocks.f_152480_ : Blocks.f_50016_).m_49966_(), 3);
                Direction f = face(at);
                BlockPos signAt = pos.m_121945_(f);
                BlockState sign = Blocks.f_50160_.m_49966_().m_61124_(WallSignBlock.f_58064_, f);
                level.m_7731_(signAt, sign, 3);
                BlockEntity be = level.m_7702_(signAt);
                if (be != null) {
                    be.m_142466_(TagParser.m_129359_(r != null ? signNbt(t, r) : lockedNbt(t)));
                    be.m_6596_();
                    level.m_7260_(signAt, sign, sign, 3);
                }
                if (r == null) {
                    continue;
                }
                spawnItem(level, d, t, pos);
                n++;
            } catch (Exception e) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] trophy {} for {} not placed: {}", AdaptiveDifficultyMod.MOD_ID,
                        t.id, d.name, e.toString());
            }
        }
        return n;
    }

    /** The trophy item standing on top of the plinth at {@code plinth}: an item display that turns to face viewers. */
    static void spawnItem(ServerLevel level, Dojo d, Trophy t, BlockPos plinth) throws Exception {
        UUID id = entityId(d.masterUuid, t);
        long most = id.getMostSignificantBits(), least = id.getLeastSignificantBits();
        String snbt = "{id:\"minecraft:item_display\",UUID:[I;" + (int) (most >> 32) + "," + (int) most + ","
                + (int) (least >> 32) + "," + (int) least + "],Pos:[" + (plinth.m_123341_() + 0.5) + "d,"
                + (plinth.m_123342_() + 1.5) + "d," + (plinth.m_123343_() + 0.5) + "d],Tags:[\"" + TAG + "\"],"
                + "billboard:\"vertical\",item_display:\"fixed\",item:{id:\"" + t.item + "\",Count:1b},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                + "scale:[0.8f,0.8f,0.8f]}}";
        CompoundTag tag = TagParser.m_129359_(snbt);
        Entity e = EntityType.m_20642_(tag, level).orElse(null);
        if (e == null || !level.m_7967_(e)) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] trophy {} item for {} did not spawn", AdaptiveDifficultyMod.MOD_ID,
                    t.id, d.name);
        }
    }

    /** The plaque: the trophy, the day it was earned, and the dojo that earned it (waxed, so nobody edits it). */
    static String signNbt(Trophy t, DojoStore.Trophy r) {
        String name = r.dojoName == null || r.dojoName.isBlank() ? "a dojo" : r.dojoName;
        String[] lines = {t.label, date(r.at), "", ""};
        String[] by = wrap(name, 15);
        lines[2] = by[0];
        lines[3] = by[1];
        StringBuilder sb = new StringBuilder("{is_waxed:1b,front_text:{color:\"black\",has_glowing_text:0b,messages:[");
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('\'').append(json(lines[i])).append('\'');
        }
        sb.append("]},back_text:{color:\"black\",has_glowing_text:0b,messages:['\"\"','\"\"','\"\"','\"\"']}}");
        return sb.toString();
    }

    /** 4.8.5 D5: what a locked trophy's plaque says (two sign lines), short enough for a sign. */
    static String[] lockedLines(Trophy t) {
        return switch (t) {
            case FIRST_BLOOD -> new String[] {"Win a war", "bout"};
            case WAR_CHAMPION -> new String[] {"Win a dojo", "war"};
            case FLAWLESS_WAR -> new String[] {"Win a war", "losing no bout"};
            case SPAR_HOST -> new String[] {"Host 100", "board spars"};
            case RANKED_FORCE -> new String[] {"Members win 100", "ranked spars"};
            case SEASON_CHAMPION -> new String[] {"Top a season", "in clout"};
        };
    }

    /** 4.8.5 D5: the plaque on an unearned trophy's unlit plinth: the trophy, "Not earned yet", how to earn it (grey). */
    static String lockedNbt(Trophy t) {
        String[] how = lockedLines(t);
        String[] lines = {t.label, "Not earned yet", how[0], how[1]};
        StringBuilder sb = new StringBuilder("{is_waxed:1b,front_text:{color:\"gray\",has_glowing_text:0b,messages:[");
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('\'').append(json(lines[i])).append('\'');
        }
        sb.append("]},back_text:{color:\"black\",has_glowing_text:0b,messages:['\"\"','\"\"','\"\"','\"\"']}}");
        return sb.toString();
    }

    /** {@code text} on two sign lines of {@code w} characters (broken at a space when it can; cut with "..."). */
    static String[] wrap(String text, int w) {
        String s = text.trim();
        if (s.length() <= w) {
            return new String[] {s, ""};
        }
        int cut = s.lastIndexOf(' ', w);
        if (cut <= 0) {
            cut = w;
        }
        String a = s.substring(0, cut).trim();
        String b = s.substring(cut).trim();
        if (b.length() > w) {
            b = b.substring(0, w - 3).trim() + "...";
        }
        return new String[] {a, b};
    }

    /** {@code s} as a JSON text component, escaped for a single-quoted SNBT string. */
    static String json(String s) {
        StringBuilder sb = new StringBuilder("{\"text\":\"");
        for (char ch : s.toCharArray()) {
            // JSON escapes " and \ with a backslash; SNBT (single quotes) then escapes each backslash and the '
            if (ch == '"') {
                sb.append("\\\\\"");
            } else if (ch == '\\') {
                sb.append("\\\\\\\\");
            } else if (ch == '\'') {
                sb.append("\\'");
            } else if (ch >= 32) {
                sb.append(ch);
            }
        }
        return sb.append("\"}").toString();
    }

    /** Self-test (mod load): six trophies with their own plinths, the once-only rule, and the plaque text. */
    public static String selfTest() {
        if (Trophy.values().length != 6 || SPAR_HOST_SPARS != 100 || RANKED_FORCE_WINS != 100) {
            return "FAIL six trophies, Spar Host 100, Ranked Force 100";
        }
        Dojo d = new Dojo();
        d.masterUuid = "00000000-0000-0000-0000-000000000000";
        d.name = "Self Test Dojo";
        d.open = false;
        if (record(d, Trophy.FIRST_BLOOD) == null || record(d, Trophy.FIRST_BLOOD) != null || d.trophies.size() != 1
                || mask(d) != 1) {
            return "FAIL a trophy is awarded once";
        }
        if (!wrap("The Very Long Dojo Name Here", 15)[0].equals("The Very Long")
                || wrap("Short", 15)[1].length() != 0) {
            return "FAIL plaque wrap";
        }
        for (Trophy t : Trophy.values()) {
            String[] how = lockedLines(t);
            if (how.length != 2 || how[0].length() > 15 || how[1].length() > 15 || t.label.length() > 15
                    || !lockedNbt(t).contains("Not earned yet")) {
                return "FAIL locked plaque for " + t.id;
            }
        }
        DojoLayout l = DojoLayout.get();
        if (l != null) {
            java.util.Set<String> spots = new java.util.HashSet<>();
            for (int[] p : l.trophyPlinths) {
                spots.add(p[0] + "," + p[1] + "," + p[2]);
            }
            if (spots.size() < Trophy.values().length) {
                return "FAIL " + spots.size() + " distinct plinths";
            }
        }
        return "OK (6 trophies, " + (l == null ? 0 : l.trophyPlinths.size()) + " plinths"
                + (l != null && l.trophyPlinthsFromIndex ? " from the index" : " (fallback)") + ")";
    }
}
