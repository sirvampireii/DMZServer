package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore.Dojo;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * LM 4.8.6 (B): will a purchase destroy the master's builds? A master may build in their own plot
 * ({@link DojoWorldRules#buildDenial}), and a purchase that rebuilds part of the plot overwrites whatever stands there.
 * Nothing records player-placed blocks, so this is computed: the purchase's {@link DojoPlacer#plan} gives the cells
 * the rebuild writes (a room's boxes for a room upgrade, the whole plot for a hall refit, a style or a banner); every
 * such cell whose world block is not what the current build placed there (base plus every built part, as
 * {@code plan(null, was)} places them) is one of the master's builds and is at risk.
 *
 * <p>Not counted: air (a broken generated block comes back, nothing of theirs is lost), a block the rebuild puts back
 * the same, the barrier shell, the trophy plinths and plaques (placed by code after each build), banners on a banner
 * spot (recoloured by code), and blocks that change by themselves (fluids, fire, snow, growing plants, grass and dirt
 * turning into each other). Blocks only; entities are out of scope.
 *
 * <p>A page that shows the warning stashes what it showed (per player and purchase, with the dojo's built
 * signature); the buy re-checks with a fresh scan and goes ahead only when everything at risk now was on the page.
 */
public final class DojoBuildRisk {
    private DojoBuildRisk() {}

    /** What a purchase would destroy: whole-hall or not, blocks per part (part id, "hall" for none), the total. */
    public record Risk(boolean wholeHall, Map<String, Integer> parts, int total) {
        public boolean any() {
            return total > 0;
        }

        /** "training_hall=3, hall=2" for logs. */
        public String logText() {
            return total == 0 ? "no builds at risk" : total + " blocks of the master's builds at risk ("
                    + (wholeHall ? "whole hall: " : "") + parts + ")";
        }
    }

    public static final Risk NONE = new Risk(false, Map.of(), 0);

    /** The stash and cache key of a room or ring upgrade. */
    public static String upgradeKey(String upgrade) {
        return "up:" + upgrade;
    }

    public static String styleKey(String styleId) {
        return "style:" + (styleId == null ? "" : styleId.toUpperCase(java.util.Locale.ROOT));
    }

    public static final String BANNER_KEY = "banner";

    // ------------------------------------------------------------------ the purchases as states
    /** The built state, or null when it can't be read against today's structures (no build, or an old hall shape). */
    static DojoState built(Dojo d) {
        DojoState was = DojoState.parse(d.builtSignature);
        return was == null || was.hall != DojoState.currentHall() ? null : was;
    }

    /** {@code d}'s state as its signature says, capacity kept (it feeds the hall tier only). */
    static DojoState copy(Dojo d) {
        DojoState now = DojoState.of(d);
        DojoState s = DojoState.parse(now.signature());
        s.capacity = now.capacity;
        return s;
    }

    /** The state after buying {@code upgrade}, or null when nothing would be bought. */
    static DojoState afterUpgrade(Dojo d, String upgrade) {
        return DojoCatalog.UPGRADES.contains(upgrade) ? DojoState.of(d).next(upgrade) : null;
    }

    static DojoState afterStyle(Dojo d, String styleId) {
        DojoCatalog.Style s = DojoCatalog.Style.of(styleId);
        if (s == null) {
            return null;
        }
        DojoState out = copy(d);
        out.style = s.name().toLowerCase(java.util.Locale.ROOT);
        return out;
    }

    /** Any new banner places the whole plot (DojoPlacer.plan), whatever the design. */
    static DojoState afterBanner(Dojo d) {
        DojoState out = copy(d);
        out.banner = DojoState.NO_BANNER.equals(out.banner) ? "new" : out.banner + "~new";
        return out;
    }

    static DojoState after(Dojo d, String key) {
        if (key.startsWith("up:")) {
            return afterUpgrade(d, key.substring(3));
        }
        if (key.startsWith("style:")) {
            return afterStyle(d, key.substring(6));
        }
        return BANNER_KEY.equals(key) ? afterBanner(d) : null;
    }

    // ------------------------------------------------------------------ the check
    /** Cached checks: master|builtSignature|key. Dropped when the master changes a block in their plot. */
    private static final Map<String, Risk> CACHE = new ConcurrentHashMap<>();

    /**
     * What buying {@code key} (see {@link #upgradeKey}, {@link #styleKey}, {@link #BANNER_KEY}) would destroy now,
     * cached per (dojo, built signature, purchase): reopening a page does not scan again. {@link #NONE} when the
     * dojo world is not loaded, a build is running, or the dojo has no build this can be read against.
     */
    public static Risk check(MinecraftServer server, Dojo d, String key) {
        if (d == null) {
            return NONE;
        }
        String ck = d.masterUuid + "|" + d.builtSignature + "|" + key;
        Risk r = CACHE.get(ck);
        if (r == null) {
            r = scan(server, d, key);
            CACHE.put(ck, r);
        }
        return r;
    }

    /** The check without the cache (the buy-time re-check); the result replaces the cached one. */
    public static Risk fresh(MinecraftServer server, Dojo d, String key) {
        if (d == null) {
            return NONE;
        }
        Risk r = scan(server, d, key);
        CACHE.put(d.masterUuid + "|" + d.builtSignature + "|" + key, r);
        return r;
    }

    /** A block changed in the plot at {@code pos} (dojo world): that dojo's cached checks go. */
    public static void touched(BlockPos pos) {
        Dojo d = DojoWorld.dojoOnPlot(DojoWorld.plotIndexAt(pos));
        if (d != null) {
            String prefix = d.masterUuid + "|";
            CACHE.keySet().removeIf(k -> k.startsWith(prefix));
        }
    }

    static Risk scan(MinecraftServer server, Dojo d, String key) {
        ServerLevel level = DojoWorld.level(server);
        DojoLayout l = DojoLayout.get();
        if (level == null || l == null || d.plot < 0 || DojoPlacer.busy(d.masterUuid)
                || DojoWorld.PENDING.containsKey(d.masterUuid)) {
            return NONE;
        }
        DojoState was = built(d);
        DojoState now = after(d, key);
        if (was == null || now == null) {
            return NONE;
        }
        return scan(level, d, was, DojoPlacer.plan(was, now));
    }

    /**
     * 4.8.6 (B), staff {@code /lm admin dojo rebuild}: what a whole rebuild of {@code d} would destroy (logged on
     * the rebuild line; staff get no warning page). Call it before the rebuild clears the built signature.
     */
    public static Risk forRebuild(MinecraftServer server, Dojo d) {
        ServerLevel level = DojoWorld.level(server);
        if (d == null || level == null || DojoLayout.get() == null || d.plot < 0 || DojoPlacer.busy(d.masterUuid)) {
            return NONE;
        }
        DojoState was = built(d);
        return was == null ? NONE : scan(level, d, was, DojoPlacer.plan(null, DojoState.of(d)));
    }

    /**
     * The scan: the cells {@code steps} write (the rebuild) against the blocks {@code was} placed (the current
     * build) and the world. Each at-risk block is counted in the first part whose boxes hold it ("hall" if none).
     */
    static Risk scan(ServerLevel level, Dojo d, DojoState was, List<DojoPlacer.Step> steps) {
        DojoLayout l = DojoLayout.get();
        if (steps.isEmpty()) {
            return NONE;
        }
        int sx = l.sx, sy = l.sy, sz = l.sz;
        Block[] put = new Block[sx * sy * sz];
        if (!overlay(steps, put, l)) {
            return NONE;
        }
        Block[] had = new Block[put.length];
        if (!overlay(DojoPlacer.plan(null, was), had, l)) {
            return NONE;
        }
        boolean[] code = codePlaced(l);
        boolean whole = steps.get(0).within() == null && steps.get(0).path().endsWith("/base");
        BlockPos c = DojoWorld.plotCorner(d.plot);
        Map<String, Integer> parts = new LinkedHashMap<>();
        int total = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < sz; z++) {
            for (int x = 0; x < sx; x++) {
                LevelChunk chunk = null;
                for (int y = 0; y < sy; y++) {
                    int i = (y * sz + z) * sx + x;
                    Block next = put[i];
                    if (next == null || code[i]) {
                        continue;
                    }
                    if (chunk == null) {
                        chunk = level.m_6325_((c.m_123341_() + x) >> 4, (c.m_123343_() + z) >> 4);
                    }
                    pos.m_122178_(c.m_123341_() + x, c.m_123342_() + y, c.m_123343_() + z);
                    BlockState st = chunk.m_8055_(pos);
                    if (!theirs(st, had[i], next)) {
                        continue;
                    }
                    String part = partAt(l, x, y, z);
                    parts.merge(part, 1, Integer::sum);
                    total++;
                }
            }
        }
        return total == 0 ? NONE : new Risk(whole, java.util.Collections.unmodifiableMap(parts), total);
    }

    /** Every cell {@code steps} write, in order (a later step wins), as its block; false if a structure is missing. */
    private static boolean overlay(List<DojoPlacer.Step> steps, Block[] out, DojoLayout l) {
        int sx = l.sx, sy = l.sy, sz = l.sz;
        for (DojoPlacer.Step step : steps) {
            DojoPlacer.Template t = DojoPlacer.template(step.path());
            if (t == null) {
                return false;
            }
            int[] at = step.at();
            List<int[]> within = step.within();
            for (int i = 0; i < t.cells.length; i++) {
                int cell = t.cells[i];
                int x = at[0] + (cell & 0xFF), y = at[1] + ((cell >> 8) & 0xFF), z = at[2] + ((cell >> 16) & 0xFF);
                if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz
                        || (within != null && !DojoPlacer.inside(within, x, y, z))) {
                    continue;
                }
                out[(y * sz + z) * sx + x] = t.palette[t.state[i]].m_60734_();
            }
        }
        return true;
    }

    /** Cells LM fills by code after a build (trophy plinths, the light over them, their plaques). */
    private static boolean[] codePlaced(DojoLayout l) {
        boolean[] out = new boolean[l.sx * l.sy * l.sz];
        for (DojoTrophies.Trophy t : DojoTrophies.Trophy.values()) {
            int[] p = DojoTrophies.plinth(t);
            if (p == null) {
                continue;
            }
            BlockPos at = new BlockPos(p[0], p[1], p[2]);
            for (BlockPos q : new BlockPos[] {at, at.m_7494_(), at.m_121945_(DojoTrophies.face(p))}) {
                int x = q.m_123341_(), y = q.m_123342_(), z = q.m_123343_();
                if (x >= 0 && y >= 0 && z >= 0 && x < l.sx && y < l.sy && z < l.sz) {
                    out[(y * l.sz + z) * l.sx + x] = true;
                }
            }
        }
        return out;
    }

    /**
     * True when {@code st} (the world) is one of the master's builds that the rebuild ({@code next} there) would
     * destroy: not air, not what the current build placed ({@code had}, null for nothing), not put back the same,
     * and not a block that changes by itself.
     */
    static boolean theirs(BlockState st, Block had, Block next) {
        if (st.m_60795_()) {
            return false;
        }
        Block b = st.m_60734_();
        if (b == had || b == next || b == Blocks.f_50375_) {      // as built, put back the same, the barrier shell
            return false;
        }
        if (b instanceof AbstractBannerBlock && (had instanceof AbstractBannerBlock || next instanceof AbstractBannerBlock)) {
            return false;                                       // a banner spot, recoloured by code
        }
        if (b instanceof LiquidBlock || b instanceof BaseFireBlock || b instanceof SnowLayerBlock
                || b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock || b instanceof SugarCaneBlock
                || b instanceof VineBlock || b instanceof CactusBlock || b instanceof GrowingPlantBlock) {
            return false;                                       // flows, burns, falls or grows by itself
        }
        return !(soil(b) && (soil(had) || soil(next)));          // grass spreading, farmland drying
    }

    private static boolean soil(Block b) {
        return b == Blocks.f_50493_ || b == Blocks.f_50440_ || b == Blocks.f_50546_ || b == Blocks.f_50599_
                || b == Blocks.f_50195_ || b == Blocks.f_152549_ || b == Blocks.f_50093_ || b == Blocks.f_152481_;
    }

    /** The part whose boxes hold plot cell (x, y, z), in placing order; "hall" when none does. */
    static String partAt(DojoLayout l, int x, int y, int z) {
        for (String part : DojoPlacer.parts(new DojoState()).keySet()) {
            List<int[]> boxes = l.boxes.containsKey(part) ? DojoPlacer.boxesOf(l, part) : null;
            if (boxes != null && DojoPlacer.inside(boxes, x, y, z)) {
                return part;
            }
        }
        return "hall";
    }

    // ------------------------------------------------------------------ what the page showed, and the buy
    /** What a page showed: the dojo's built signature then and the risk on the page. */
    record Shown(String builtSignature, Risk risk) {}

    private static final Map<UUID, Map<String, Shown>> SHOWN = new ConcurrentHashMap<>();

    /** The page for {@code key} showed {@code r} to {@code p} (the buy compares against it). */
    public static void shown(ServerPlayer p, Dojo d, String key, Risk r) {
        if (p == null || d == null) {
            return;
        }
        SHOWN.computeIfAbsent(p.m_20148_(), k -> new ConcurrentHashMap<>()).put(key, new Shown(d.builtSignature, r));
    }

    /** Logout: nothing to compare against any more. */
    public static void forget(UUID id) {
        if (id != null) {
            SHOWN.remove(id);
        }
    }

    /** True when everything in {@code now} was on the page ({@code shown}): no part more, no part with more blocks. */
    static boolean covers(Risk shown, Risk now) {
        if (!now.any()) {
            return true;
        }
        if (shown == null || !shown.any() || (now.wholeHall() && !shown.wholeHall())) {
            return false;
        }
        for (Map.Entry<String, Integer> e : now.parts().entrySet()) {
            Integer was = shown.parts().get(e.getKey());
            if (was == null || e.getValue() > was) {
                return false;
            }
        }
        return true;
    }

    /** The buy refusal when the builds changed since the page opened; the page then reopens with the new warning. */
    public static final String STALE = "The builds in your dojo changed since this page opened. The page now shows "
            + "what this will destroy - check it before you buy.";

    /**
     * The buy-time re-check for {@code key}: a fresh scan; null when the buy may go ahead (nothing at risk, or
     * everything at risk was on the page {@code p} saw for the same built signature), else {@link #STALE}. A buy
     * that goes ahead clears what the page showed.
     */
    public static String recheck(ServerPlayer p, Dojo d, String key) {
        Risk now = fresh(p.m_20194_(), d, key);
        Map<String, Shown> mine = SHOWN.get(p.m_20148_());
        Shown s = mine == null ? null : mine.get(key);
        boolean ok = covers(s != null && s.builtSignature().equals(d.builtSignature) ? s.risk() : null, now);
        if (!ok) {
            AdaptiveDifficultyMod.LOGGER.info("[{}] dojo {} purchase {} refused for {}: {} (page showed {})",
                    AdaptiveDifficultyMod.MOD_ID, d.name, key, p.m_7755_().getString(), now.logText(),
                    s == null ? "nothing" : s.risk().logText());
            return STALE;
        }
        if (mine != null) {
            mine.remove(key);
        }
        if (now.any()) {
            AdaptiveDifficultyMod.LOGGER.info("[{}] dojo {} purchase {} by {} goes ahead as warned: {}",
                    AdaptiveDifficultyMod.MOD_ID, d.name, key, p.m_7755_().getString(), now.logText());
        }
        return null;
    }

    // ------------------------------------------------------------------ the warning line
    /** A part as players call it. */
    public static String partName(String part) {
        if (part.startsWith("arena_")) {
            return "ring " + part.substring(6);
        }
        return switch (part) {
            case "training_hall" -> "training hall";
            case "meditation" -> "meditation room";
            case "trophy_hall" -> "trophy hall";
            case "quarters" -> "master quarters";
            case "spectator" -> "spectator balcony";
            case "garden" -> "garden";
            default -> "hall";
        };
    }

    /**
     * The warning body (plain text, the page adds the Notice head), or null when nothing is at risk. {@code what}
     * names the purchase ("upgrade", "style change", "new banner"); {@code master} says "your builds", otherwise
     * "the master's builds" (an elite buying an upgrade).
     */
    public static String warning(Risk r, String what, boolean master) {
        if (r == null || !r.any()) {
            return null;
        }
        String whose = master ? "your builds" : "the master's builds";
        String count = " (about " + r.total() + (r.total() == 1 ? " block)." : " blocks).");
        if (r.wholeHall()) {
            return "This " + what + " refits the whole hall, and " + whose + " in the dojo will be destroyed" + count;
        }
        List<String> names = new java.util.ArrayList<>();
        for (String part : r.parts().keySet()) {
            String n = partName(part);
            if (!names.contains(n)) {
                names.add(n);
            }
        }
        String where = names.size() == 1 ? names.get(0)
                : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
        return "This " + what + " rebuilds the " + where + ", and " + whose + " there will be destroyed" + count;
    }

    /** Self-test (mod load): the covers rule and the warning copy. */
    public static String selfTest() {
        Risk room = new Risk(false, Map.of("training_hall", 3), 3);
        Risk more = new Risk(false, Map.of("training_hall", 4), 4);
        Risk other = new Risk(false, Map.of("meditation", 1), 1);
        Risk whole = new Risk(true, Map.of("hall", 2, "garden", 1), 3);
        if (!covers(null, NONE) || !covers(room, room) || !covers(more, room) || covers(room, more)
                || covers(room, other) || covers(null, room) || covers(NONE, room) || covers(room, whole)) {
            return "FAIL covers";
        }
        String w = warning(room, "upgrade", true);
        if (!"This upgrade rebuilds the training hall, and your builds there will be destroyed (about 3 blocks)."
                .equals(w)) {
            return "FAIL room line " + w;
        }
        String h = warning(whole, "upgrade", true);
        if (h == null || !h.startsWith("This upgrade refits the whole hall, and your builds in the dojo will be destroyed")
                || warning(NONE, "upgrade", true) != null) {
            return "FAIL whole line " + h;
        }
        if (!theirs(Blocks.f_50069_.m_49966_(), Blocks.f_50016_, Blocks.f_50016_)
                || theirs(Blocks.f_50016_.m_49966_(), Blocks.f_50069_, Blocks.f_50069_)
                || theirs(Blocks.f_50069_.m_49966_(), Blocks.f_50069_, Blocks.f_50016_)
                || theirs(Blocks.f_50440_.m_49966_(), Blocks.f_50493_, Blocks.f_50493_)) {
            return "FAIL block rule";
        }
        return "OK (covers, warning copy, block rule)";
    }
}
