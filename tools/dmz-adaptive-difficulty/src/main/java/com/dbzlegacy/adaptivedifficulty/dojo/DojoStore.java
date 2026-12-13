package com.dbzlegacy.adaptivedifficulty.dojo;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.ConfigPaths;
import com.dbzlegacy.adaptivedifficulty.data.StoreFiles;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * LM 4.7.68 dojo data ({@code config/legacymechanics/dojos.json}): every dojo (keyed by its master's UUID, so a
 * closed dojo reopens as the same dojo), each player's spar record for the ranked gate and milestones, war records,
 * wager escrow (so a crash refunds instead of losing stakes) and the spots players return to after a visit or a
 * fight. Mentor bonds stay in {@code sparring.json}; a dojo's members are its master's apprentices.
 */
public final class DojoStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DojoStore INSTANCE = new DojoStore();

    public final Map<String, Dojo> dojos = new ConcurrentHashMap<>();
    public final Map<String, PlayerRecord> players = new ConcurrentHashMap<>();
    public final List<WarRecord> wars = new ArrayList<>();
    public final Map<String, Escrow> escrow = new ConcurrentHashMap<>();
    public final Map<String, ReturnSpot> returns = new ConcurrentHashMap<>();
    /** Next free plot index in the dojo dimension (plots are never reused, so builds never overlap). */
    public int nextPlot;
    /** Next free war ring index. */
    public int nextRing;
    private final AtomicBoolean dirty = new AtomicBoolean();
    private final StoreFiles.Guard guard = new StoreFiles.Guard("Dojo data (dojos.json)");

    private DojoStore() {}

    public static DojoStore get() {
        return INSTANCE;
    }

    public static Path path() {
        return ConfigPaths.dataDir().resolve("dojos.json");
    }

    public void markDirty() {
        dirty.set(true);
    }

    /** One dojo: identity, style, economy, upgrades, elites, season clout. */
    public static final class Dojo {
        public String masterUuid = "";
        public String masterName = "";
        public String name = "";
        public boolean open = true;
        public long foundedAt;
        public long closedAt;
        public int timesReopened;
        public int plot = -1;
        /** Style focus id ({@link DojoCatalog.Style}), blank until the master picks one. */
        public String style = "";
        /** Active bonus id from the style catalog, blank for none. */
        public String bonus = "";
        public long bonusChangedAt;
        /** Dojo Points balance. */
        public int points;
        public int pointsEarnedTotal;
        /** Upgrade id to tier (rooms 0..3, arenas 1..6, capacity 0..5). */
        public Map<String, Integer> upgrades = new LinkedHashMap<>();
        /** Up to two elite disciples (UUID strings). */
        public List<String> elites = new ArrayList<>();
        /** Elites the master gave standing war rights (no sign-off needed). */
        public List<String> warRights = new ArrayList<>();
        /** Member UUID to the time they joined (for the elite minimum). */
        public Map<String, Long> joinedAt = new LinkedHashMap<>();
        public int clout;
        public int cloutSeason;
        /** Past seasons' clout, newest last (season id to clout). */
        public Map<String, Integer> cloutHistory = new LinkedHashMap<>();
        public int warWins;
        public int warLosses;
        public int hostedSpars;
        /** "source|day" to points or clout earned that day (daily caps). */
        public Map<String, Integer> daily = new LinkedHashMap<>();
        /** Upgrade tiers the plot was last built at, so a change rebuilds it. */
        public String builtSignature = "";
        /**
         * 4.8.16: the hall shape ({@link DojoLayout#hallVersion}) the master confirmed on the new-look page; a dojo built
         * as an older shape keeps it until then ({@link DojoLook}). 0 = never confirmed.
         */
        public int lookHall;
        /**
         * 4.7.78: the dojo's banner, copied from a banner the master picked (any crafted banner; the item is never
         * taken): the base colour id ({@code red}, {@code light_blue}, ...) and the patterns as {@code code:colour id},
         * in order. Blank base: no banner picked yet; 4.7.84 shows the style's default banner until one is picked.
         */
        public String bannerBase = "";
        public List<String> bannerPatterns = new ArrayList<>();
        /** 4.7.78: when the name, style or banner last changed after founding (one shared 12-hour cooldown). */
        public long identityChangedAt;
        /**
         * 4.8.11 (C): Ask to join requests that wait for the master (UUID to when it was asked, and to the asker's name).
         * Missing in older dojos.json: Gson keeps these empty maps. The master answers on Masters &amp; Disciples
         * ({@link DojoJoinRequests}).
         */
        public Map<String, Long> joinRequestAt = new LinkedHashMap<>();
        public Map<String, String> joinRequestName = new LinkedHashMap<>();
        /**
         * 4.8.2: the one free rename is spent. Missing in older dojos.json, so Gson leaves it false and every existing
         * dojo starts with its free rename available. The free rename skips the cost and the cooldown and starts none.
         */
        public boolean freeRenameUsed;
        /**
         * 4.8.4: ranked board spars won by this dojo's members while in it, counted once per win on the ranked-win
         * path (the Ranked Force trophy reads it; never a sum over members' records).
         */
        public int memberRankedWins;
        /**
         * 4.8.4: the trophies this dojo earned (display only: no stat, TP or prestige effect), each once. Kept on a
         * close and reopen (the record stays); gone with a disband (the record is deleted).
         */
        public List<Trophy> trophies = new ArrayList<>();
        /**
         * 4.8.11 (Addendum 5): named combo styles a master or elite made here ({@link DojoStyles}). Never {@link #style}
         * (that is the KI / MELEE / STRIKE / EVASION focus). Kept on a close and reopen; gone with a disband.
         */
        public List<TaughtStyle> taughtStyles = new ArrayList<>();
    }

    /** 4.8.11 (Addendum 5): one dojo style: strike strings per unarmed variation, snapshot when it was made. */
    public static final class TaughtStyle {
        /** Unique across every dojo (progress is keyed by it). */
        public String id = "";
        public String name = "";
        public String creatorUuid = "";
        public String creatorName = "";
        public long createdAt;
        /** "loadout" or "style:<id>" (the learned dojo style it was copied from). */
        public String source = "";
        /** The "based on" line as the creator gave it (empty: none). */
        public String basedOn = "";
        /** Oldest first: where this style's teaching came from. Empty for a style founded from a bare loadout. */
        public List<LineageStep> lineage = new ArrayList<>();
        /** Variation (DUK's unarmed key, e.g. light, fwd_light, light>power) to its strike list. */
        public Map<String, List<String>> combos = new LinkedHashMap<>();
    }

    /** 4.8.11 (Addendum 5): one link in a style's lineage. */
    public static final class LineageStep {
        public String style = "";
        /** The dojo's name for a dojo style, the mentor's name for a mentor style. */
        public String place = "";
        public String teacher = "";
        /** "dojo" or "mentor". */
        public String kind = "dojo";
    }

    /** 4.8.11 (Addendum 5): one player's progress on one dojo style. */
    public static final class StyleProgress {
        /** Tier groups passed, 0 to 4, in order (a group with no strings counts once a later one is learned). */
        public int learned;
        /** Groups already written into the player's DUK loadout (behind {@link #learned} only when slotting failed). */
        public int slotted;
        /** The UTC day {@link #today} counts. */
        public long day;
        public int today;
        public long lastLearnAt;
    }

    /** 4.8.4: one earned trophy: which ({@link DojoTrophies.Trophy} id), when, and the dojo that earned it. */
    public static final class Trophy {
        public String id = "";
        public long at;
        public String dojo = "";
        public String dojoName = "";
    }

    /** One player's dojo-side record. */
    public static final class PlayerRecord {
        public String name = "";
        /** Friendly (unranked) board spars that counted; ranked unlocks at {@link DojoCatalog#RANKED_GATE}. */
        public int unrankedSpars;
        public int rankedSpars;
        public int rankedWins;
        public boolean firstWarFightPaid;
        public boolean firstRankedWinPaid;
        /** 4.7.84: this player's first founding paid {@link DojoCatalog#FOUNDING_GRANT}; later foundings pay nothing. */
        public boolean foundingGrantPaid;
        /** 4.8.11 (Addendum 5): dojo style id to this player's progress on it. */
        public Map<String, StyleProgress> dojoStyles = new LinkedHashMap<>();
        /** 4.8.11 (Addendum 5): told once that a learned tier could not be slotted (DUK missing). */
        public boolean styleSlotWarned;
    }

    /** A dojo war: two dojos, a format, the bouts, and how it ended. */
    public static final class WarRecord {
        public String id = "";
        public String fromDojo = "";
        public String fromName = "";
        public String toDojo = "";
        public String toName = "";
        public String format = "BRACKET";
        /** PENDING_SIGNOFF, CHALLENGED, RUNNING, DONE, DECLINED, EXPIRED, CANCELLED. */
        public String status = "CHALLENGED";
        public String declaredBy = "";
        public long createdAt;
        public long expiresAt;
        public long startedAt;
        public long endedAt;
        public String winnerDojo = "";
        public String winnerName = "";
        public int fromScore;
        public int toScore;
        public String champion = "";
        public List<WarFight> fights = new ArrayList<>();
    }

    public static final class WarFight {
        public int round;
        public String a = "";
        public String aName = "";
        public String aDojo = "";
        public String b = "";
        public String bName = "";
        public String bDojo = "";
        public String winner = "";
        public String winnerName = "";
        /** KO, RING_OUT, TIMEOUT, FORFEIT, BYE. */
        public String how = "";
        public long durationMs;
    }

    /** Stakes held while a wagered board spar runs. */
    public static final class Escrow {
        public String boutId = "";
        /** COINS (copper value) or POINTS. */
        public String kind = "";
        public long amount;
        public String a = "";
        public String aDojo = "";
        public String b = "";
        public String bDojo = "";
        public long at;
    }

    /** Where a player stood before a visit, a fight or a war, to put them back exactly there. */
    public static final class ReturnSpot {
        public String dimension = "minecraft:overworld";
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public String why = "";
    }

    private static final class Persist {
        Map<String, Dojo> dojos;
        Map<String, PlayerRecord> players;
        List<WarRecord> wars;
        Map<String, Escrow> escrow;
        Map<String, ReturnSpot> returns;
        int nextPlot;
        int nextRing;
    }

    /**
     * 4.8.15: parse first, swap in only on success. An unreadable file is moved aside with a timestamp (never
     * overwritten), the dojo data in memory is kept, and staff reload reports the failure. Returns whether the
     * file was read (a missing file counts as read: a new server has no dojos yet).
     */
    public synchronized boolean load() {
        Path file = path();
        if (!Files.isRegularFile(file)) {
            clearAll();
            guard.loaded();
            dirty.set(false);
            return true;
        }
        Persist p;
        try (Reader reader = Files.newBufferedReader(file)) {
            p = StoreFiles.requireParsed(GSON.fromJson(reader, Persist.class), file);
            if (p.dojos != null) {
                for (Dojo d : p.dojos.values()) {
                    if (d == null) {
                        throw new java.io.IOException("a dojo entry is empty");
                    }
                    normalize(d);
                }
            }
        } catch (Throwable e) {
            if (guard.failed(file, e)) {
                dirty.set(true); // the good data still in memory is written back to the (now free) path
            } else {
                dirty.set(false);
            }
            return false;
        }
        clearAll();
        if (p.dojos != null) {
            dojos.putAll(p.dojos);
        }
        if (p.players != null) {
            players.putAll(p.players);
        }
        if (p.wars != null) {
            wars.addAll(p.wars);
        }
        if (p.escrow != null) {
            escrow.putAll(p.escrow);
        }
        if (p.returns != null) {
            returns.putAll(p.returns);
        }
        nextPlot = p.nextPlot;
        nextRing = p.nextRing;
        guard.loaded();
        dirty.set(false);
        return true;
    }

    private void clearAll() {
        dojos.clear();
        players.clear();
        wars.clear();
        escrow.clear();
        returns.clear();
        nextPlot = 0;
        nextRing = 0;
    }

    /** 4.8.15: the last load could not read dojos.json (see {@link #loadProblem()}). */
    public boolean lastLoadFailed() {
        return guard.lastLoadFailed();
    }

    /** Why the last load failed, or "" after a good load. */
    public String loadProblem() {
        return guard.problem();
    }

    /** Where the unreadable dojos.json was moved, or null. */
    public Path quarantinedFile() {
        return guard.quarantined();
    }

    static void normalize(Dojo d) {
        if (d.upgrades == null) {
            d.upgrades = new LinkedHashMap<>();
        }
        if (d.elites == null) {
            d.elites = new ArrayList<>();
        }
        if (d.warRights == null) {
            d.warRights = new ArrayList<>();
        }
        if (d.joinedAt == null) {
            d.joinedAt = new LinkedHashMap<>();
        }
        if (d.cloutHistory == null) {
            d.cloutHistory = new LinkedHashMap<>();
        }
        if (d.daily == null) {
            d.daily = new LinkedHashMap<>();
        }
        if (d.style == null) {
            d.style = "";
        }
        if (d.bonus == null) {
            d.bonus = "";
        }
        if (d.trophies == null) {
            d.trophies = new ArrayList<>();
        }
        if (d.taughtStyles == null) {
            d.taughtStyles = new ArrayList<>();
        }
        d.taughtStyles.removeIf(java.util.Objects::isNull);
        for (TaughtStyle s : d.taughtStyles) {
            if (s.lineage == null) {
                s.lineage = new ArrayList<>();
            }
            if (s.combos == null) {
                s.combos = new LinkedHashMap<>();
            }
        }
        d.upgrades.putIfAbsent(DojoCatalog.ARENA, 1);
        if (d.upgrades.get(DojoCatalog.ARENA) < 1) {
            d.upgrades.put(DojoCatalog.ARENA, 1);
        }
    }

    public synchronized void save() {
        Path file = path();
        if (!guard.maySave(dirty.get())) {
            return;
        }
        try {
            Persist p = new Persist();
            p.dojos = new LinkedHashMap<>(dojos);
            p.players = new LinkedHashMap<>(players);
            p.wars = new ArrayList<>(wars);
            p.escrow = new LinkedHashMap<>(escrow);
            p.returns = new LinkedHashMap<>(returns);
            p.nextPlot = nextPlot;
            p.nextRing = nextRing;
            StoreFiles.writeAtomic(file, w -> GSON.toJson(p, w));
            dirty.set(false);
            guard.saved();
        } catch (Exception e) {
            AdaptiveDifficultyMod.LOGGER.error("[{}] dojos.json could not be saved: {}", AdaptiveDifficultyMod.MOD_ID,
                    e.toString());
        }
    }

    /**
     * 4.8.15: write dojos.json now, synchronously (wager escrow, settle, owed payouts and stale refunds call this so
     * the file never lags the coins by the 60 s save pulse). True when the state reached disk.
     */
    public boolean saveNow() {
        markDirty();
        save();
        return !dirty.get();
    }

    /** 4.8.15: unsaved changes are waiting. */
    public boolean isDirtyNow() {
        return dirty.get();
    }

    public void saveIfNeeded() {
        if (dirty.get()) {
            save();
        }
    }

    public PlayerRecord player(String uuid, String name) {
        PlayerRecord r = players.computeIfAbsent(uuid, k -> new PlayerRecord());
        if (r.dojoStyles == null) {
            r.dojoStyles = new LinkedHashMap<>();             // 4.8.11: older dojos.json
        }
        if (name != null && !name.isBlank()) {
            r.name = name;
        }
        return r;
    }
}
