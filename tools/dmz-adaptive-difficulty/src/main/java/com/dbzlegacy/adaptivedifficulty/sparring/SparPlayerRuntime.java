package com.dbzlegacy.adaptivedifficulty.sparring;

import java.util.UUID;

/** Per-player in-memory sparring session runtime. */
public final class SparPlayerRuntime {
    public UUID partner;
    public boolean active;
    public long startAt;
    public long graceUntil;
    public String graceReason = "";
    public boolean graceWarned;
    public long restartCooldownUntil;

    public String lastOutPartner = "";
    public long lastOutAt;
    public String lastOutKind = "melee";
    /**
     * Real damage exchanges only (not ki-charge / clash holds). Used to gate drip TP
     * so idle fighters stop earning while the session is still held open.
     */
    public String lastCombatOutPartner = "";
    public long lastCombatOutAt;
    public String lastCombatOutKind = "melee";
    public String lastInPartner = "";
    public long lastInAt;
    public long lastKiOutAt;
    public long lastLaserOutAt;
    public long clashUntil;
    /** Activity hold while charging / clash (does not fake combat for drip TP). */
    public long holdUntil;
    /** Extra linger after ki charge ends so the shot can fire before AFK ends the spar. */
    public long chargingUntil;

    public float pendingSampleHp;
    public UUID pendingAttacker;
    public boolean pendingKi;
    public String pendingKiKind = "";
    public long pendingUntil;

    public double moveX;
    public double moveY;
    public double moveZ;
    public long moveValidUntil;
    /** When {@link #moveValidUntil} was last refreshed. */
    public long moveStampAt;
    public long heavyMotionUntil;

    public int combo;
    public long comboUntil;
    public long comboStampAt;
    public int momentumTier;
    public long momentumUntil;
    public long momentumStampAt;

    /**
     * 4.7.17 stun / clash pause. {@code pairFrozenAt}: when either fighter became stunned or clashing
     * (hit, movement and grace windows stop). {@code hitPauseMs}: paused time credited to the hit
     * stamped at {@code hitPauseAnchor} (a new hit drops it). {@code selfFrozenAt}: when this fighter
     * became stunned or clashing (own combo and momentum stop).
     */
    public long pairFrozenAt;
    public long hitPauseMs;
    public long hitPauseAnchor;
    public long selfFrozenAt;
    /** Any clash seen last pulse (post-clash hold on the edge). */
    public boolean wasClashing;
    /** Both fighters were in a strike clash last pulse. */
    public boolean inStrikeClash;
    /** After a strike clash ends: watch for the loser's stun until this time. */
    public long strikeResultUntil;
    public int clashWins;
    public int clashLosses;
    public int clashTies;

    public double sessionTp;
    public double sessionMelee;
    public double sessionKi;
    public double sessionDmg;
    public double sessionTaken;
    public int sessionBlocks;
    public long sessionClashMs;
    public int sessionKb;
    public int sessionMaxCombo;
    public int sessionMaxMom;
    public boolean sessionPerfect;
    /** 4.7.75 HUD: last moment the pair was in Perfect Training, and the last combo break (shown for a moment). */
    public long perfectSeenAt;
    public long comboBrokenAt;
    public String comboBrokenReason = "";

    public double styleMelee;
    public double styleKi;
    public double styleBeam;
    public double styleBlock;
    public double styleMove;

    public double tpPending;
    public double tpPendingMelee;
    public double tpPendingKi;
    public double tpPendingClash;
    public long tpMsgNext;
    public long clashNext;
    public long releaseCtrlNext;
    public long messageNext;

    /** 4.7.68 board bout: its id, ranked or friendly, and whether this fight earned ranked credit. */
    public String boardBout = "";
    public boolean boardRanked;
    public boolean boardCredit;
    /** 4.7.68: this fighter opted into Potential Unlock training for this (friendly) spar. */
    public boolean boardPotential;
    /**
     * 4.8.15: mentor shares this fighter's ranked hits earned this bout, by mentor UUID. Like {@link #sessionTp} they are
     * held until the bout settles and paid only when it counts ({@code BoardSpar.settle}).
     */
    public final java.util.Map<java.util.UUID, java.util.List<Integer>> pendingMentorShare =
            new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * 4.8.15: each ranked hit's award, in order. Settle deposits them one by one: DragonMineZ rounds every TP grant
     * on its own (and TP gain bonuses round per grant), so one summed deposit would not equal the per-hit payments.
     */
    public final java.util.List<Integer> pendingAwards = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    /** 4.8.15: what the settle actually added to this fighter's TP (the result screen's "TP earned"). */
    public double paidTp;
    /** 4.8.5 (E6): the mentor-bond line the spar chip keeps for the whole session; empty when not a mentor spar. */
    public String bondLine = "";
    /** 4.8.5 (E3): counted friendly spars still needed for ranked, at bout start; 0 when ranked or not gated. */
    public int rankedGateLeft;

    public void resetSession() {
        pendingMentorShare.clear();
        pendingAwards.clear();
        paidTp = 0;
        bondLine = "";
        rankedGateLeft = 0;
        boardBout = "";
        boardRanked = false;
        boardCredit = false;
        boardPotential = false;
        partner = null;
        active = false;
        startAt = 0L;
        graceUntil = 0L;
        graceReason = "";
        graceWarned = false;
        combo = 0;
        comboUntil = 0L;
        momentumTier = 0;
        momentumUntil = 0L;
        comboStampAt = 0L;
        momentumStampAt = 0L;
        pairFrozenAt = 0L;
        hitPauseMs = 0L;
        hitPauseAnchor = 0L;
        selfFrozenAt = 0L;
        wasClashing = false;
        inStrikeClash = false;
        strikeResultUntil = 0L;
        clashWins = 0;
        clashLosses = 0;
        clashTies = 0;
        sessionTp = 0;
        sessionMelee = 0;
        sessionKi = 0;
        sessionDmg = 0;
        sessionTaken = 0;
        sessionBlocks = 0;
        sessionClashMs = 0;
        sessionKb = 0;
        sessionMaxCombo = 0;
        sessionMaxMom = 0;
        sessionPerfect = false;
        styleMelee = 0;
        styleKi = 0;
        styleBeam = 0;
        styleBlock = 0;
        styleMove = 0;
        moveX = 0;
        moveY = 0;
        moveZ = 0;
        moveValidUntil = 0L;
        moveStampAt = 0L;
        heavyMotionUntil = 0L;
        tpPending = 0;
        tpPendingMelee = 0;
        tpPendingKi = 0;
        tpPendingClash = 0;
        clashUntil = 0L;
        holdUntil = 0L;
        chargingUntil = 0L;
        lastCombatOutAt = 0L;
        lastCombatOutPartner = "";
        lastCombatOutKind = "melee";
        pendingUntil = 0L;
        pendingAttacker = null;
    }
}
