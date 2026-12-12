package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigePointsSystem;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetConfig;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetService;
import com.dbzlegacy.adaptivedifficulty.quest.SagaSkipService;
import com.dragonminez.common.quest.PlayerQuestData;
import com.dragonminez.common.quest.Quest;
import com.dragonminez.common.quest.QuestRegistry;
import com.dragonminez.common.quest.Saga;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.13 probe (test only): a bought saga survives DMZ's own {@code PlayerQuestData.resetSaga} (the path
 * {@code /dmzquest resetSaga} takes), in the same tick, with its personal earn marks kept; an unbought saga still goes
 * to 0; the LM menu reset still refuses a bought saga. Needs the melee fix on the server (its earn-clear hook is the
 * ordering under test) as a rig-only copy without its Mohist-only {@code ServerPlayerChangeDimensionMixin}, passed as
 * {@code EXTRA_SONLY} (docs/LM_4813_BUILD_NOTES.md).
 *
 * <p>Lines: {@code V4813 RESETSAGA <AREA> <what>: PASS|FAIL | detail}. Favor and purchases are put back.
 */
public final class V4813ResetSaga {
    private V4813ResetSaga() {}

    public static void run(ServerPlayer player, Consumer<String> note) {
        SagaResetConfig cfg = SagaResetConfig.get();
        int favorBefore = PrestigePointsSystem.getPoints(player);
        boolean skipWas = cfg.skipEnabled;
        Map<String, Long> skipCostsWas = new java.util.LinkedHashMap<>(cfg.skipCosts);
        List<Saga> sagas = pick();
        Saga bought = sagas.isEmpty() ? null : sagas.get(0);
        Saga other = sagas.size() < 2 ? null : sagas.get(1);
        boolean boughtOwned = bought != null && SagaSkipService.isPurchased(player, bought.getId());
        boolean otherOwned = other != null && SagaSkipService.isPurchased(player, other.getId());
        try {
            Method hasEarned = earnCheck();
            line(note, "SETUP", "two loaded sagas and the melee fix's earn marks",
                    bought != null && other != null && hasEarned != null,
                    (bought == null ? "-" : bought.getId()) + ", " + (other == null ? "-" : other.getId())
                            + ", PersonalSagaGuard " + (hasEarned == null ? "missing" : "loaded"));
            if (bought == null || other == null || hasEarned == null) {
                return;
            }
            String id = bought.getId();
            String otherId = other.getId();
            if (otherOwned) {
                SagaSkipService.adminTake(player, other);
            }
            if (boughtOwned) {
                SagaSkipService.adminTake(player, bought);
            }
            data(player).resetSaga(id);
            data(player).resetSaga(otherId);
            cfg.skipEnabled = true;
            if (cfg.skipCostFor(id) <= 0) {
                cfg.skipCosts.put(id, 2L);
            }
            int cost = cfg.skipCostFor(id);
            PrestigePointsSystem.setPoints(player, cost);
            String r = SagaSkipService.buy(player, id);
            line(note, "SETUP", "bought with favor", SagaSkipService.isPurchased(player, id)
                    && SagaSkipService.isCompleted(data(player), bought), strip(r));

            // The melee fix refills an EMPTY earn set from live completions on the next read (repairEmptyEarnFromCompletions),
            // which would hide a wrong order. One mark from another saga keeps the set non-empty through the reset.
            String anchorKey = keys(other).get(0);
            data(player).completeQuest(anchorKey);
            line(note, "SETUP", "an earn mark outside the saga under test (so the melee fix's empty-set repair can't mask the order)",
                    earned(hasEarned, player, anchorKey), anchorKey);

            // ---- R: DMZ's resetSaga on a bought saga (no LM refuse on this path)
            data(player).resetSaga(id);
            PlayerQuestData data = data(player);
            boolean completed = SagaSkipService.isCompleted(data, bought);
            line(note, "RESET", "resetSaga on a bought saga: still completed in the same tick, flag kept, no relog",
                    completed && SagaSkipService.isPurchased(player, id),
                    "completed=" + completed + " flag=" + SagaSkipService.isPurchased(player, id));
            List<String> missing = new ArrayList<>();
            for (String key : keys(bought)) {
                if (!earned(hasEarned, player, key)) {
                    missing.add(key);
                }
            }
            line(note, "ORDER", "its personal earn marks are present (the re-apply ran after the melee fix's earn clear)",
                    missing.isEmpty() && earned(hasEarned, player, anchorKey),
                    missing.isEmpty() ? keys(bought).size() + " marks, anchor kept" : "missing " + missing.size() + " of "
                            + keys(bought).size() + ", first " + missing.get(0));

            // ---- U: an unbought saga still resets to 0, and the earn clear did run
            for (String key : keys(other)) {
                data(player).completeQuest(key);
            }
            boolean otherDone = SagaSkipService.isCompleted(data(player), other);
            data(player).resetSaga(otherId);
            data = data(player);
            boolean anyDone = false;
            boolean anyMarked = false;
            for (String key : keys(other)) {
                anyDone |= data.isQuestCompleted(key);
                anyMarked |= earned(hasEarned, player, key);
            }
            line(note, "UNBOUGHT", "resetSaga on a saga not bought: back to 0, its earn marks cleared",
                    otherDone && !anyDone && !anyMarked && !SagaSkipService.isPurchased(player, otherId),
                    "completedBefore=" + otherDone + " anyCompleted=" + anyDone + " anyMarked=" + anyMarked);
            line(note, "UNBOUGHT", "the bought saga is untouched by that reset",
                    SagaSkipService.isCompleted(data, bought), "");

            // ---- M: the LM menu still refuses the bought saga
            String mr = SagaResetService.reset(player, id);
            line(note, "MENU", "LM menu reset on the bought saga still refuses",
                    SagaSkipService.PURCHASED_NO_RESET.equals(mr) && SagaSkipService.isCompleted(data(player), bought),
                    strip(mr));
        } catch (Throwable t) {
            line(note, "RUN", "probe ran to the end", false, t.toString());
        } finally {
            cfg.skipEnabled = skipWas;
            cfg.skipCosts.clear();
            cfg.skipCosts.putAll(skipCostsWas);
            PrestigePointsSystem.setPoints(player, favorBefore);
            restore(player, bought, boughtOwned);
            restore(player, other, otherOwned);
        }
    }

    private static void restore(ServerPlayer player, Saga saga, boolean owned) {
        if (saga == null) {
            return;
        }
        if (owned && !SagaSkipService.isPurchased(player, saga.getId())) {
            SagaSkipService.adminGive(player, saga);
        } else if (!owned && SagaSkipService.isPurchased(player, saga.getId())) {
            SagaSkipService.adminTake(player, saga);
        }
    }

    /** classic_saga first when loaded, then any other saga with quests. */
    private static List<Saga> pick() {
        List<Saga> out = new ArrayList<>();
        Map<String, Saga> all = QuestRegistry.getAllSagas();
        if (all == null) {
            return out;
        }
        Saga classic = all.get("classic_saga");
        if (usable(classic)) {
            out.add(classic);
        }
        for (Saga s : all.values()) {
            if (out.size() >= 2) {
                break;
            }
            if (usable(s) && !out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }

    private static boolean usable(Saga s) {
        return s != null && s.getId() != null && s.getQuests() != null && !s.getQuests().isEmpty();
    }

    private static List<String> keys(Saga saga) {
        List<String> out = new ArrayList<>();
        for (Quest q : saga.getQuests()) {
            if (q != null) {
                out.add(PlayerQuestData.sagaQuestKey(saga.getId(), q.getId()));
            }
        }
        return out;
    }

    /** The melee fix is not on the probe's compile classpath; reach PersonalSagaGuard.hasEarned by reflection. */
    private static Method earnCheck() {
        try {
            return Class.forName("com.dbzlegacy.mohistmelee.PersonalSagaGuard")
                    .getMethod("hasEarned", ServerPlayer.class, String.class);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean earned(Method hasEarned, ServerPlayer player, String key) {
        try {
            return Boolean.TRUE.equals(hasEarned.invoke(null, player, key));
        } catch (Throwable t) {
            return false;
        }
    }

    private static PlayerQuestData data(ServerPlayer player) {
        return DmzProgression.stats(player).getPlayerQuestData();
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "").replace('\n', ' ');
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4813 RESETSAGA " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
