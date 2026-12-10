package com.dbzlegacy.adaptivedifficulty.quest;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.progression.ProgressionData;
import com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigePointsSystem;
import com.dbzlegacy.adaptivedifficulty.telemetry.SystemTelemetry;
import com.dragonminez.common.quest.PlayerQuestData;
import com.dragonminez.common.quest.Quest;
import com.dragonminez.common.quest.QuestRegistry;
import com.dragonminez.common.quest.QuestService;
import com.dragonminez.common.quest.Saga;
import com.dragonminez.common.stats.StatsData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/**
 * 4.8.12: buy a saga's completion with favor (Prestige Shop > Sagas). Any saga priced in {@code saga-reset.json}
 * {@code skipCosts} is for sale; no code per saga.
 *
 * <p>The purchase is a {@code pp_saga_<sagaId>} flag in the character's {@code lm_progression} shop bag (per Ultra
 * character, untouched by every DMZ reset). A purchased saga stays completed for good:
 * <ul>
 *   <li>LM's own resets refuse it ({@link SagaResetService#reset}, {@link SagaResetService#adminReset}), and the reset
 *   menu leaves it out;</li>
 *   <li>DMZ wipes ({@code StatsData.resetPlayerProgress}: prestige, {@code /dmzstats reset}, Dende, race change, melee
 *   self-reset) are undone right after by {@link #reapply} from {@code StatsDataGuardsMixin}, and again at login.</li>
 * </ul>
 *
 * <p>Completion is DMZ's {@code completeQuest} per quest (the melee fix's RETURN hook marks each one personally
 * earned) followed by {@code claimAllRewardSlots}, so the skipped quests' rewards are never claimable: the purchase
 * buys the completion, not the rewards, and a re-apply after a wipe pays nothing either.
 */
public final class SagaSkipService {
    public static final String FLAG_PREFIX = "pp_saga_";

    public static final String PURCHASED_NO_RESET =
            "You bought this saga's completion, so it stays completed for good and can't be reset.";
    public static final String PURCHASED_NO_RESET_STAFF =
            "They bought this saga's completion, so it stays completed and can't be reset."
                    + " Take the purchase first with /lm admin prestige saga, then reset.";

    private SagaSkipService() {}

    /** One saga for sale. {@code completed} means every quest is done in DMZ (bought or played). */
    public record Offer(String id, String name, int cost, boolean owned, boolean completed, boolean party) {
        /** Why it can't be bought now (null when it can), in the order the buy checks them. */
        public String block(int favor, boolean onSale) {
            if (owned) {
                return "You already bought " + name + ". It stays completed for good.";
            }
            if (completed) {
                return "You already finished " + name + " - nothing to buy.";
            }
            if (!onSale || cost <= 0) {
                return name + " is not for sale right now.";
            }
            if (party) {
                return "Leave your quest party first, so the completion stays yours alone.";
            }
            if (favor < cost) {
                return PrestigePointsSystem.notEnoughFavor(cost, favor);
            }
            return null;
        }
    }

    public static String flagKey(String sagaId) {
        return FLAG_PREFIX + (sagaId == null ? "" : sagaId.trim().toLowerCase(Locale.ROOT));
    }

    /** True when this character bought the saga's completion. */
    public static boolean isPurchased(ServerPlayer player, String sagaId) {
        if (player == null || sagaId == null || sagaId.isBlank()) {
            return false;
        }
        return ProgressionData.storedGetBool(player, flagKey(sagaId));
    }

    public static boolean shopOpen() {
        return SagaResetConfig.get().skipEnabled;
    }

    /**
     * The shop rows: every loaded saga with a price, plus any saga this character already bought (shown as owned even
     * if its price was later removed). A to Z.
     */
    public static List<Offer> offers(ServerPlayer player) {
        List<Offer> out = new ArrayList<>();
        PlayerQuestData data = questData(player);
        for (Saga saga : loadedSagas()) {
            String id = saga.getId();
            int cost = SagaResetConfig.get().skipCostFor(id);
            boolean owned = isPurchased(player, id);
            if (cost <= 0 && !owned) {
                continue;
            }
            out.add(new Offer(id, title(saga), cost, owned, isCompleted(data, saga), data != null && data.isInParty()));
        }
        return out;
    }

    public static Offer offer(ServerPlayer player, String sagaId) {
        for (Offer o : offers(player)) {
            if (o.id().equalsIgnoreCase(sagaId == null ? "" : sagaId.trim())) {
                return o;
            }
        }
        return null;
    }

    /**
     * Buy a saga's completion. Gate order (nothing is charged on a refusal): already bought, already completed in DMZ,
     * not for sale (shop off, unpriced or not loaded), in a quest party, not enough favor.
     */
    public static String buy(ServerPlayer player, String sagaId) {
        if (player == null) {
            return UltraStyle.dangerLine("Players only.");
        }
        Saga saga = find(sagaId);
        if (saga == null) {
            return UltraStyle.dangerLine("That saga is not loaded. Ask staff to load it, then open the shop again.");
        }
        PlayerQuestData data = questData(player);
        if (data == null) {
            return UltraStyle.dangerLine("Your quest data is not loaded yet. Try again in a moment.");
        }
        String id = saga.getId();
        int cost = SagaResetConfig.get().skipCostFor(id);
        int favor = PrestigePointsSystem.getPoints(player);
        Offer offer = new Offer(id, title(saga), cost, isPurchased(player, id), isCompleted(data, saga),
                data.isInParty());
        String block = offer.block(favor, shopOpen());
        if (block != null) {
            return offer.owned() || offer.completed() ? UltraStyle.noticeLine(block) : UltraStyle.dangerLine(block);
        }
        if (!PrestigePointsSystem.trySpend(player, cost, "saga_skip:" + id)) {
            return UltraStyle.dangerLine(PrestigePointsSystem.notEnoughFavor(cost, PrestigePointsSystem.getPoints(player)));
        }
        ProgressionData.storedPutBool(player, flagKey(id), true);
        int done = complete(player, data, saga);
        SystemTelemetry.log("prestige_points", "buy_saga_skip", player, null, Map.of(
                "saga", id,
                "cost", cost,
                "quests", done,
                "points", PrestigePointsSystem.getPoints(player)));
        return UltraStyle.color("a", "Completed " + offer.name() + " (-" + cost + " favor)")
                + "\n" + UltraStyle.dim("Favor left: " + PrestigePointsSystem.getPoints(player));
    }

    /**
     * Re-apply every purchased saga after a DMZ wipe (and at login): completes any of its quests that are no longer
     * completed, clears its lock flag and syncs the client. Pays no rewards. Safe to call any time; does nothing for a
     * player with no purchases.
     */
    public static int reapply(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        PlayerQuestData data = questData(player);
        if (data == null) {
            return 0;
        }
        int restored = 0;
        for (Saga saga : loadedSagas()) {
            if (isPurchased(player, saga.getId()) && !isCompleted(data, saga)) {
                restored += complete(player, data, saga);
            }
        }
        return restored;
    }

    /** Staff grant: the flag and the completion, no favor charged. */
    public static String adminGive(ServerPlayer player, Saga saga) {
        PlayerQuestData data = questData(player);
        if (data == null) {
            return "Their quest data is not loaded yet. Try again in a moment.";
        }
        String title = title(saga);
        if (isPurchased(player, saga.getId())) {
            return "They already own " + title + ". Nothing changed.";
        }
        ProgressionData.storedPutBool(player, flagKey(saga.getId()), true);
        complete(player, data, saga);
        return "Gave " + title + ": it is completed and can't be reset. No favor was charged.";
    }

    /** Staff take: removes the purchase only; the saga's progress stays as it is (reset it separately if wanted). */
    public static String adminTake(ServerPlayer player, Saga saga) {
        String title = title(saga);
        if (!isPurchased(player, saga.getId())) {
            return "They don't own " + title + ". Nothing changed.";
        }
        ProgressionData.storedRemove(player, flagKey(saga.getId()));
        return "Took " + title + ". Its progress stays; it can be reset again. No favor was refunded.";
    }

    /** Every quest in the saga, completed through DMZ with its reward slots claimed; the lock cleared; synced. */
    private static int complete(ServerPlayer player, PlayerQuestData data, Saga saga) {
        String id = saga.getId();
        int done = 0;
        List<Quest> quests = saga.getQuests();
        if (quests != null) {
            for (Quest quest : quests) {
                if (quest == null) {
                    continue;
                }
                String key = PlayerQuestData.sagaQuestKey(id, quest.getId());
                try {
                    if (!data.isQuestCompleted(key)) {
                        data.completeQuest(key);
                        done++;
                        // Only quests this purchase completes lose their rewards (4.8.12 audit C-4a): a quest the
                        // player already finished by hand keeps its unclaimed rewards claimable.
                        int slots = quest.getRewards() == null ? 0 : quest.getRewards().size();
                        if (slots > 0) {
                            data.claimAllRewardSlots(key, slots);
                        }
                    }
                } catch (Throwable t) {
                    AdaptiveDifficultyMod.LOGGER.warn("[{}] saga skip: quest {} not completed: {}",
                            AdaptiveDifficultyMod.MOD_ID, key, t.toString());
                }
            }
        }
        try {
            data.setSagaUnlocked(id, false);
        } catch (Throwable ignored) {
        }
        String tracked = data.getTrackedQuestId();
        if (tracked != null && (tracked.equalsIgnoreCase(id) || tracked.startsWith(id + ":"))) {
            data.setTrackedQuestId(null);
        }
        try {
            QuestService.syncQuestState(player);
        } catch (Throwable ignored) {
        }
        return done;
    }

    /** The same predicate as the reset menu's COMPLETED: every quest of the saga is in the completed set. */
    public static boolean isCompleted(PlayerQuestData data, Saga saga) {
        if (data == null || saga == null || saga.getQuests() == null || saga.getQuests().isEmpty()) {
            return false;
        }
        for (Quest quest : saga.getQuests()) {
            if (quest != null && !data.isQuestCompleted(PlayerQuestData.sagaQuestKey(saga.getId(), quest.getId()))) {
                return false;
            }
        }
        return true;
    }

    private static PlayerQuestData questData(ServerPlayer player) {
        StatsData stats = player == null ? null : DmzProgression.stats(player);
        return stats == null ? null : stats.getPlayerQuestData();
    }

    private static String title(Saga saga) {
        String name = SagaResetService.displayName(saga);
        return name.toLowerCase(Locale.ROOT).endsWith("saga") ? name : name + " Saga";
    }

    private static List<Saga> loadedSagas() {
        List<Saga> sagas = new ArrayList<>();
        try {
            Map<String, Saga> all = QuestRegistry.getAllSagas();
            if (all != null) {
                sagas.addAll(all.values());
            }
        } catch (Throwable ignored) {
        }
        sagas.removeIf(s -> s == null || s.getId() == null || s.getId().isBlank());
        sagas.sort(Comparator.comparing(SagaResetService::displayName, String.CASE_INSENSITIVE_ORDER));
        return sagas;
    }

    public static Saga find(String sagaId) {
        if (sagaId == null || sagaId.isBlank()) {
            return null;
        }
        for (Saga saga : loadedSagas()) {
            if (saga.getId().equalsIgnoreCase(sagaId.trim())) {
                return saga;
            }
        }
        return null;
    }
}
