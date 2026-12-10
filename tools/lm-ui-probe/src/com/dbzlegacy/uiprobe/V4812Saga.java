package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.calc.DmzProgression;
import com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigePointsSystem;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetConfig;
import com.dbzlegacy.adaptivedifficulty.quest.SagaResetService;
import com.dbzlegacy.adaptivedifficulty.quest.SagaSkipService;
import com.dragonminez.common.quest.PlayerQuestData;
import com.dragonminez.common.quest.Quest;
import com.dragonminez.common.quest.QuestRegistry;
import com.dragonminez.common.quest.Saga;
import com.dragonminez.common.stats.StatsData;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.12 Part C probe (test only): buying a saga's completion with favor, its protection from every reset, the
 * saga reset menu (completed sagas only, prices on the rows, the can't-afford notice) and the coin text.
 *
 * <p>Uses {@code classic_saga} when the rig has it loaded, else the first loaded saga with quests (priced at 2 favor for
 * the run). {@code wipe} runs a real {@code StatsData.resetPlayerProgress} on the probe player (the path prestige,
 * {@code /dmzstats reset}, Dende and race change share); the full run passes false so later suites keep the player.
 *
 * <p>Lines: {@code V4812 SAGA <AREA> <what>: PASS|FAIL | detail}. Favor, prices and the purchase flag are put back.
 */
public final class V4812Saga {
    private V4812Saga() {}

    public static void run(ServerPlayer player, Consumer<String> note, boolean wipe) {
        SagaResetConfig cfg = SagaResetConfig.get();
        int favorBefore = PrestigePointsSystem.getPoints(player);
        boolean skipWas = cfg.skipEnabled;
        boolean resetWas = cfg.enabled;
        Map<String, Long> skipCostsWas = new java.util.LinkedHashMap<>(cfg.skipCosts);
        Map<String, Long> baseWas = new java.util.LinkedHashMap<>(cfg.baseCosts);
        // A staff probe player pays nothing while staffFreeAncientCoinCosts is on; the coin checks need a real price.
        var dcfg = com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig.get();
        boolean staffFreeWas = dcfg.staffFreeAncientCoinCosts;
        Saga saga = pick();
        String id = saga == null ? "" : saga.getId();
        boolean ownedBefore = saga != null && SagaSkipService.isPurchased(player, id);
        try {
            if (saga == null) {
                line(note, "SETUP", "a loaded saga with quests", false, "QuestRegistry has none");
                return;
            }
            cfg.skipEnabled = true;
            cfg.enabled = true;
            dcfg.staffFreeAncientCoinCosts = false;
            if (cfg.skipCostFor(id) <= 0) {
                cfg.skipCosts.put(id, 2L);
            }
            int cost = cfg.skipCostFor(id);
            line(note, "SETUP", "saga for sale", true, id + " (" + saga.getQuests().size() + " quests) at " + cost
                    + " favor; classic_saga default " + skipCostsWas.getOrDefault("classic_saga", -1L));
            PlayerQuestData data = data(player);
            if (ownedBefore) {
                SagaSkipService.adminTake(player, saga);
            }
            data.resetSaga(id);

            // ---- G: gates, refused before any charge
            PrestigePointsSystem.setPoints(player, cost - 1);
            String r = SagaSkipService.buy(player, id);
            line(note, "GATE", "not enough favor: refused, nothing charged, not bought",
                    r.contains("Not enough favor") && PrestigePointsSystem.getPoints(player) == cost - 1
                            && !SagaSkipService.isPurchased(player, id), strip(r));
            PrestigePointsSystem.setPoints(player, cost + 3);
            cfg.skipEnabled = false;
            r = SagaSkipService.buy(player, id);
            line(note, "GATE", "off sale (skipEnabled false): refused, nothing charged",
                    r.contains("not for sale") && PrestigePointsSystem.getPoints(player) == cost + 3
                            && !SagaSkipService.isPurchased(player, id), strip(r));
            cfg.skipEnabled = true;

            // ---- B: the buy
            List<GuiOpenPacket> shop = open(player, "prestige", "sagas");
            GuiOpenPacket sp = last(shop);
            line(note, "BUY", "Shop > Sagas offers it with its price, to its confirm page",
                    has(sp, "page:ask:saga_skip:" + id) && has(sp, cost + " favor"), buttons(sp));
            GuiOpenPacket ask = last(open(player, "prestige", "ask:saga_skip:" + id));
            line(note, "BUY", "the confirm page: You get, Cost, Favor before -> after, no rewards, Buy for N favor",
                    has(ask, "You get") && has(ask, cost + " favor") && has(ask, (cost + 3) + " -> 3")
                            && has(ask, "rewards") && has(ask, "do:saga_skip:" + id), text(ask));
            // C-4a: one quest played by hand first (completed, reward unclaimed), the rest skipped by the purchase.
            String playedKey = null;
            String skippedKey = null;
            for (Quest q : saga.getQuests()) {
                if (q != null && q.getRewards() != null && !q.getRewards().isEmpty()) {
                    String k = PlayerQuestData.sagaQuestKey(id, q.getId());
                    if (playedKey == null) {
                        playedKey = k;
                    } else {
                        skippedKey = k;
                        break;
                    }
                }
            }
            if (playedKey != null) {
                data(player).completeQuest(playedKey);
            }
            click(player, "do:saga_skip:" + id);
            data = data(player);
            boolean completed = SagaSkipService.isCompleted(data, saga);
            line(note, "BUY", "bought: flag set, saga completed in DMZ, favor charged once",
                    SagaSkipService.isPurchased(player, id) && completed
                            && PrestigePointsSystem.getPoints(player) == 3,
                    "flag=" + SagaSkipService.isPurchased(player, id) + " completed=" + completed + " favor="
                            + PrestigePointsSystem.getPoints(player));
            line(note, "BUY", "the skipped quests' rewards are already claimed (nothing to collect)",
                    skippedKey != null && data.isRewardClaimed(skippedKey, 0),
                    skippedKey == null ? "fewer than two quests with rewards"
                            : skippedKey + " claimed=" + data.isRewardClaimed(skippedKey, 0));
            line(note, "BUY", "a quest finished by hand before the purchase keeps its unclaimed reward claimable (C-4a)",
                    playedKey != null && data.isQuestCompleted(playedKey) && !data.isRewardClaimed(playedKey, 0),
                    playedKey == null ? "no quest with rewards"
                            : playedKey + " completed=" + data.isQuestCompleted(playedKey) + " claimed="
                                    + data.isRewardClaimed(playedKey, 0));
            r = SagaSkipService.buy(player, id);
            line(note, "GATE", "already bought: refused, nothing charged",
                    r.contains("already bought") && PrestigePointsSystem.getPoints(player) == 3, strip(r));

            // ---- P: protection
            long coins = AncientCoinEconomy.balance(player);
            String mr = SagaResetService.reset(player, id);
            line(note, "PROTECT", "the menu reset refuses a bought saga before any charge",
                    SagaSkipService.PURCHASED_NO_RESET.equals(mr) && SagaSkipService.isCompleted(data(player), saga)
                            && AncientCoinEconomy.balance(player) == coins, mr);
            SagaResetService.AdminResult ar = SagaResetService.adminReset(player, saga);
            line(note, "PROTECT", "staff /lm admin saga reset refuses it too",
                    !ar.ok() && SagaSkipService.PURCHASED_NO_RESET_STAFF.equals(ar.line())
                            && SagaSkipService.isCompleted(data(player), saga), ar.line());
            GuiOpenPacket conf = last(open(player, "character", "saga_confirm:" + id));
            line(note, "PROTECT", "its reset confirm page says why and has no Confirm",
                    has(conf, "You bought this saga") && !has(conf, "do:saga_reset:"), text(conf));
            data(player).resetAll();
            SagaSkipService.reapply(player);
            line(note, "PROTECT", "a wipe outside LM (PlayerQuestData.resetAll) is undone by the re-apply (login path)",
                    SagaSkipService.isCompleted(data(player), saga), "completed=" + SagaSkipService.isCompleted(data(player), saga));
            if (wipe) {
                StatsData stats = DmzProgression.stats(player);
                stats.resetPlayerProgress(player, 0, false, false);
                line(note, "PROTECT", "a real DMZ wipe (resetPlayerProgress: prestige, /dmzstats reset, Dende, race change)"
                                + " keeps it completed, the flag kept",
                        SagaSkipService.isCompleted(data(player), saga) && SagaSkipService.isPurchased(player, id),
                        "completed=" + SagaSkipService.isCompleted(data(player), saga) + " flag="
                                + SagaSkipService.isPurchased(player, id));
            } else {
                line(note, "PROTECT", "real DMZ wipe", true, "skipped in the full run (set v4812 runs it)");
            }

            // ---- M: the reset menu lists only completed, unbought sagas
            boolean listedWhileBought = SagaResetService.offers(player).stream().anyMatch(o -> o.id().equals(id));
            boolean onlyDone = SagaResetService.offers(player).stream()
                    .allMatch(o -> o.status() == SagaResetService.Status.COMPLETED);
            GuiOpenPacket list = last(open(player, "character", "reset:0"));
            line(note, "MENU", "a bought saga is not on the reset menu; the menu lists only completed sagas",
                    !listedWhileBought && onlyDone && has(list, "Sagas you bought"), buttons(list));
            String take = SagaSkipService.adminTake(player, saga);
            SagaResetService.Offer o = SagaResetService.offers(player).stream().filter(x -> x.id().equals(id))
                    .findFirst().orElse(null);
            list = last(open(player, "character", "reset:0"));
            line(note, "MENU", "after staff take it is a completed saga again: listed with its price on the row",
                    o != null && o.resettable() && has(list, "page:saga_confirm:" + id) && has(list, o.rowDetail()),
                    take + " | " + buttons(list));
            r = SagaSkipService.buy(player, id);
            line(note, "GATE", "already completed by play (no purchase): nothing to buy, nothing charged",
                    r.contains("already finished") && !SagaSkipService.isPurchased(player, id), strip(r));

            // ---- C: coins
            cfg.baseCosts.put(id.toLowerCase(java.util.Locale.ROOT), 50_000_000L);
            long charge = cfg.chargeFor(player, id);
            GuiOpenPacket poor = last(open(player, "character", "saga_confirm:" + id));
            line(note, "COINS", "can't afford: cost, shortfall and the earn link, and no Confirm",
                    charge == AncientCoinEconomy.normalizeCost(cfg.costFor(player, id))
                            && has(poor, "you need") && !has(poor, "do:saga_reset:"),
                    "charge=" + charge + " | " + text(poor) + " | " + buttons(poor));
            line(note, "COINS", "costText is the friendly form; display and charge agree",
                    "16× Netherite Ancient".equals(SagaResetService.costText(1_500_500L))
                            && SagaResetService.costText(charge).equals(AncientCoinEconomy.formatExactCost(charge)),
                    SagaResetService.costText(1_500_500L));
            String f1 = AncientCoinEconomy.format(1_500_500L);
            String f2 = AncientCoinEconomy.format(850L);
            String f3 = AncientCoinEconomy.format(123_457L);
            line(note, "COINS", "format() never prints the whole amount as raw copper (exact breakdown instead)",
                    "15× Netherite, 5× Gold".equals(f1) && "85× Iron".equals(f2)
                            && "1× Netherite, 2× Diamond, 3× Emerald, 4× Gold, 5× Iron, 7× Copper".equals(f3),
                    f1 + " | " + f2 + " | " + f3);
        } catch (Throwable t) {
            line(note, "RUN", "probe ran to the end", false, t.toString());
        } finally {
            cfg.skipEnabled = skipWas;
            cfg.enabled = resetWas;
            dcfg.staffFreeAncientCoinCosts = staffFreeWas;
            cfg.skipCosts.clear();
            cfg.skipCosts.putAll(skipCostsWas);
            cfg.baseCosts.clear();
            cfg.baseCosts.putAll(baseWas);
            PrestigePointsSystem.setPoints(player, favorBefore);
            if (saga != null) {
                if (ownedBefore && !SagaSkipService.isPurchased(player, id)) {
                    SagaSkipService.adminGive(player, saga);
                } else if (!ownedBefore && SagaSkipService.isPurchased(player, id)) {
                    SagaSkipService.adminTake(player, saga);
                }
            }
        }
    }

    private static Saga pick() {
        Map<String, Saga> all = QuestRegistry.getAllSagas();
        if (all == null) {
            return null;
        }
        Saga classic = all.get("classic_saga");
        if (classic != null && classic.getQuests() != null && !classic.getQuests().isEmpty()) {
            return classic;
        }
        for (Saga s : all.values()) {
            if (s != null && s.getId() != null && s.getQuests() != null && !s.getQuests().isEmpty()) {
                return s;
            }
        }
        return null;
    }

    private static PlayerQuestData data(ServerPlayer player) {
        return DmzProgression.stats(player).getPlayerQuestData();
    }

    private static List<GuiOpenPacket> open(ServerPlayer player, String screen, String page) {
        return UltraScreenSpec.captureSends(() -> UltraGui.open(player, screen, page));
    }

    private static List<GuiOpenPacket> click(ServerPlayer player, String action) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", "prestige");
        return UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(player, "prestige", action, args.toString()));
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> got) {
        return got == null || got.isEmpty() ? null : got.get(got.size() - 1);
    }

    private static String text(GuiOpenPacket p) {
        if (p == null) {
            return "";
        }
        StringBuilder lines = new StringBuilder();
        try {
            for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
                lines.append(' ').append(el.isJsonPrimitive() ? el.getAsString() : "");
            }
        } catch (RuntimeException e) {
            lines.append(p.linesJson());
        }
        return (lines + " " + p.layoutJson()).replaceAll("§.", "").replace("\\u0027", "'").replaceAll("\\s+", " ").trim();
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return p != null && (text(p).contains(t) || p.buttonsJson().replaceAll("§.", "").contains(t));
    }

    private static String buttons(GuiOpenPacket p) {
        if (p == null) {
            return "(no page)";
        }
        StringBuilder sb = new StringBuilder(p.pageId()).append(": ");
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            sb.append('[').append(b.has("id") ? b.get("id").getAsString() : "").append('=')
                    .append(b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "").append(']');
        }
        return sb.toString();
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "").replace('\n', ' ');
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4812 SAGA " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
