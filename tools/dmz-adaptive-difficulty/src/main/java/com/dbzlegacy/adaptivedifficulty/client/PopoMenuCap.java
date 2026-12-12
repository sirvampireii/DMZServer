package com.dbzlegacy.adaptivedifficulty.client;

import com.dbzlegacy.adaptivedifficulty.progression.ChamberWaveCap;

/**
 * What Mr. Popo's wave menu may offer (4.8.13). Ultra's menu builds its choices on the client, so the server cannot
 * leave any out; it says how many power steps are allowed by sending that many "TP per foe" entries
 * ({@link ChamberWaveCap#popoPreview}), and the menu's picks are kept inside these limits. Plain math, no client classes.
 */
public final class PopoMenuCap {
    /** Ultra's hint under the picks ("... 0 waves means endless.") and LM's version of it without that sentence. */
    public static final String ULTRA_RULES = "gui.dmzultra.god_trial.training_rules";
    public static final String POPO_RULES = "legacymechanics.popo_waves.rules";

    private PopoMenuCap() {}

    /** Waves: 1 to the training cap. 0 is Ultra's "endless", which the server refuses, so it is not offered. */
    public static int waves(int picked) {
        return Math.max(1, Math.min(ChamberWaveCap.MAX_WAVES, picked));
    }

    public static int perWave(int picked) {
        return Math.max(1, Math.min(ChamberWaveCap.MAX_PER_WAVE, picked));
    }

    /** Power step index, kept inside the steps the server sent. An empty list (never sent by LM) changes nothing. */
    public static int powerIndex(int picked, int stepsSent) {
        return stepsSent <= 0 ? picked : Math.max(0, Math.min(stepsSent - 1, picked));
    }
}
