package com.dbzlegacy.adaptivedifficulty.gui.ultra;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.editor.ConfigEditor;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmGuiNetwork;
import com.dbzlegacy.adaptivedifficulty.progression.form.FirstSuperformChoice;
import com.dbzlegacy.adaptivedifficulty.progression.shop.KiMasteryTrack;
import com.dbzlegacy.adaptivedifficulty.progression.shop.MasteryWallet;
import com.dbzlegacy.adaptivedifficulty.sparring.DojoRankings;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.util.LmLog;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Startup self-test: every Ultra builder id produces a non-empty {@link GuiOpenPacket}
 * with valid panel bounds. Runs without a live player (structural probe specs + capture).
 */
public final class UltraScreenSelfTest {
    /**
     * Single-screen menus with no tab bar. Empty {@code tabsJson} ({@code []} / blank) is
     * correct for these - do not treat as a structural failure.
     */
    static final Set<String> TABLESS_SCREEN_IDS = Set.of("skillcheck", "skills");

    private UltraScreenSelfTest() {}

    public static void runAtStartup() {
        Map<String, String> failures = new LinkedHashMap<>();
        int ok = 0;
        for (String id : UltraScreenIds.BUILDER_IDS) {
            if (id == null || id.isBlank()) {
                continue;
            }
            try {
                List<GuiOpenPacket> packets = UltraScreenSpec.captureSends(() -> probeBuilder(id));
                if (packets == null || packets.isEmpty()) {
                    failures.put(id, "no GuiOpenPacket produced");
                    continue;
                }
                for (GuiOpenPacket pkt : packets) {
                    String err = validatePacket(pkt, id);
                    if (err != null) {
                        failures.put(id, err);
                    } else {
                        ok++;
                    }
                }
            } catch (Throwable t) {
                failures.put(
                        id,
                        t.getClass().getSimpleName()
                                + ": "
                                + (t.getMessage() == null ? "" : t.getMessage()));
            }
        }
        if (failures.isEmpty()) {
            AdaptiveDifficultyMod.LOGGER.info(
                    "[{}] Ultra screen builder self-test OK ({} packets)",
                    AdaptiveDifficultyMod.MOD_ID,
                    ok);
        } else {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] Ultra screen builder self-test FAILED ({} ok): {}",
                    AdaptiveDifficultyMod.MOD_ID,
                    ok,
                    failures);
            throw new IllegalStateException(
                    "LegacyMechanics Ultra screen builder self-test failed ("
                            + failures.size()
                            + " error(s)): "
                            + failures);
        }
    }

    /** Used by {@link LmGuiNetwork#runPacketRoundTripSelfTest()}. */
    public static void probeBuilderForRoundTrip(String id) {
        probeBuilder(id);
    }

    /**
     * Representative main-page spec mirroring each {@code Ultra*Screens} builder shape.
     * Does not require a {@link net.minecraft.server.level.ServerPlayer}.
     * Unknown ids in {@link UltraScreenIds#BUILDER_IDS} get a generic zero-config probe.
     */
    private static void probeBuilder(String id) {
        UltraScreenSpec spec =
                switch (id) {
                    case "hub" -> UltraScreenSpec.of("hub")
                            .fitMenu()
                            .title("Legacy Mechanics")
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home")
                            .line("self-test")
                            .buttonLeft("open:difficulty", "Difficulty", "normal")
                            .buttonRight("open:rival", "Rival", "normal")
                            .rowGap()
                            .buttonLeft("open:spar", "Sparring", "normal")
                            .buttonRight("open:prestige", "Prestige", "normal")
                            .rowGap()
                            .buttonLeft("open:skillcheck", "Skill Check", "confirm")
                            .buttonRight("open:character", "Character", "confirm");
                    case "admin" -> UltraScreenSpec.of("admin")
                            .fitMenu()
                            .title("Staff Admin")
                            .page("admin")
                            .activeTab("home")
                            .tabs("home|Home")
                            .line("self-test")
                            .button("do:reload", "Reload", "confirm")
                            .buttonLeft("open:progression", "Progression", "normal")
                            .buttonRight("open:config", "Config", "normal")
                            .back();
                    case "difficulty" -> UltraScreenSpec.of("difficulty")
                            .fitMenu()
                            .title("Difficulty")
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home", "tiers|Tiers", "summons|Summons", "stats|CR|staff")
                            .line("self-test")
                            .buttonLeft("tab:tiers", "Tiers", "normal")
                            .back();
                    case "rival" -> UltraScreenSpec.of("rival")
                            .fitMenu()
                            .title("Rival")
                            .page("home")
                            .activeTab("home")
                            .tabs("home|Home", "actions|My rivals", "challenge|Challenge")
                            .line("self-test")
                            .back();
                    case "spar" -> UltraScreenSpec.of("spar")
                            .fitMenu()
                            .title("Sparring")
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home", "leaderboard|Leaderboard", "sparboard|Spar Board")
                            .line("self-test")
                            .back();
                    // 4.7.78: Dojo is its own system.
                    case "dojo" -> UltraScreenSpec.of("dojo")
                            .fitMenu()
                            .title("Dojo")
                            .page("home")
                            .activeTab("home")
                            .tabs("home|Home", "dojo_upgrades|Upgrades", "dojo_wars|Wars")
                            .line("self-test")
                            .back();
                    case "prestige" -> UltraScreenSpec.of("prestige")
                            .fitMenu()
                            .title("Prestige")
                            .page("shop")
                            .activeTab("shop")
                            .tabs("home|Home", "shop|Shop", "exchange|Trade")
                            .button("page:skills", "Skill shop", "confirm")
                            .button("page:tiers", "Own tiers for good", "confirm")
                            .button("page:effects", "Effects", "confirm")
                            .line("self-test")
                            .back();
                    case "character" -> UltraScreenSpec.of("character")
                            .fitMenu()
                            .title("Character Services")
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home", "looks|Looks", "story|Story")
                            .line("self-test")
                            .playerModel(248, 60, 86, 120, 0.9f, true)
                            .back();
                    case "skillcheck" -> UltraScreenSpec.of("skillcheck")
                            .fitMenu()
                            .title("Skill Check")
                            .page("main")
                            .activeTab("home")
                            .line("self-test")
                            .back();
                    case "skills" -> UltraScreenSpec.of("skills")
                            .fitMenu()
                            .title("Skills")
                            .page("main")
                            .activeTab("home")
                            .line("self-test")
                            .back();
                    case "progression" -> UltraScreenSpec.of("progression")
                            .fitMenu()
                            .title("Progression")
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home", "boosts|Boosts", "coins|Coins")
                            .line("self-test")
                            .back();
                    case "config" -> UltraScreenSpec.of("config")
                            .title("Config Editor")
                            .page("list")
                            .activeTab("home")
                            .tabs("home|Home")
                            .line("self-test")
                            .back();
                    default -> UltraScreenSpec.of(id)
                            .title(id)
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home")
                            .line("self-test")
                            .button("nav:home", "Home", "dim");
                };
        spec.send(null); // probe mode captures without a player
    }

    /** @return error message or null when valid */
    static String validatePacket(GuiOpenPacket pkt, String expectedId) {
        if (pkt == null) {
            return "null packet";
        }
        if (pkt.screenId() == null || pkt.screenId().isBlank()) {
            return "empty screenId";
        }
        if (expectedId != null
                && !expectedId.isBlank()
                && !expectedId.equalsIgnoreCase(pkt.screenId())) {
            return "screenId=" + pkt.screenId() + " (expected " + expectedId + ")";
        }
        if (pkt.title() == null || pkt.title().isBlank()) {
            return "empty title";
        }
        // Tabs render as hub-style buttons under the title line; tabsJson stays empty for all
        // screens. 4.8.2: pinned to the native panel (NativeMenuScreen draws tabs from the buttons and
        // has no title-chrome tab strip); before that it kept stock KaiPath from drawing a second strip.
        String tabsErr = requireJsonArray("tabsJson", pkt.tabsJson(), true);
        if (tabsErr != null) {
            return tabsErr;
        }
        if (hasTabBarEntries(pkt.tabsJson())) {
            return "tabsJson must be empty (tabs are buttons under the title line)";
        }
        String linesErr = requireJsonArray("linesJson", pkt.linesJson(), true);
        if (linesErr != null) {
            return linesErr;
        }
        String buttonsErr = requireJsonArray("buttonsJson", pkt.buttonsJson(), false);
        if (buttonsErr != null) {
            return buttonsErr;
        }
        if (pkt.buttonsJson() == null || "[]".equals(pkt.buttonsJson().trim())) {
            return "empty buttonsJson";
        }
        if (pkt.panelWidth() <= 0) {
            return "panelWidth=" + pkt.panelWidth();
        }
        if (pkt.panelHeight() <= 0) {
            return "panelHeight=" + pkt.panelHeight();
        }
        if (pkt.panelWidth() > 2000 || pkt.panelHeight() > 2000) {
            return "panel dimensions out of range " + pkt.panelWidth() + "x" + pkt.panelHeight();
        }
        if (pkt.layoutJson() == null || pkt.layoutJson().isBlank()) {
            return "empty layoutJson";
        }
        try {
            com.google.gson.JsonElement el =
                    com.google.gson.JsonParser.parseString(pkt.layoutJson());
            if (!el.isJsonObject()) {
                return "layoutJson not a JSON object";
            }
        } catch (Throwable t) {
            return "layoutJson invalid JSON: " + t.getMessage();
        }
        return null;
    }

    static boolean isTablessScreen(String screenId) {
        return screenId != null
                && !screenId.isBlank()
                && TABLESS_SCREEN_IDS.contains(screenId.trim().toLowerCase(Locale.ROOT));
    }

    /** True when tabsJson declares at least one tab entry (id / tab: action). */
    private static boolean hasTabBarEntries(String tabsJson) {
        if (tabsJson == null || tabsJson.isBlank()) {
            return false;
        }
        String trimmed = tabsJson.trim();
        if ("[]".equals(trimmed)) {
            return false;
        }
        try {
            com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(trimmed);
            return el.isJsonArray() && el.getAsJsonArray().size() > 0;
        } catch (Throwable t) {
            // Invalid JSON is already reported by requireJsonArray.
            return trimmed.contains("\"id\"") || trimmed.contains("tab:");
        }
    }

    private static String requireJsonArray(String field, String json, boolean allowEmpty) {
        if (json == null || json.isBlank()) {
            return allowEmpty ? null : "empty " + field;
        }
        try {
            com.google.gson.JsonElement el = com.google.gson.JsonParser.parseString(json);
            if (!el.isJsonArray()) {
                return field + " not a JSON array";
            }
            if (!allowEmpty && el.getAsJsonArray().size() == 0) {
                return "empty " + field;
            }
            return null;
        } catch (Throwable t) {
            return field + " invalid JSON: " + t.getMessage();
        }
    }

    /**
     * Tab navigation: builders keep the logical screenId; after hub shim the wire id is hub
     * while tab buttons / button args still name the logical system. Never CNPC.
     */
    public static void verifyTabStaysOnScreen() {
        List<String> issues = new ArrayList<>();
        String[] screens = {"difficulty", "character", "rival", "spar", "prestige", "progression"};
        for (String screen : screens) {
            List<GuiOpenPacket> packets =
                    UltraScreenSpec.captureSends(
                            () -> {
                                UltraScreenSpec.of(screen)
                                        .title(screen)
                                        .page("main")
                                        .activeTab("home")
                                        .tabs("home|Home", "other|Other")
                                        .line("tab-probe")
                                        .button("do:probe", "Probe", "normal")
                                        .send(null);
                            });
            if (packets.isEmpty()) {
                issues.add(screen + ": no packet");
                continue;
            }
            GuiOpenPacket logical = packets.get(0);
            if (!screen.equalsIgnoreCase(logical.screenId())) {
                issues.add(screen + ": logical screenId=" + logical.screenId());
            }
            if (hasTabBarEntries(logical.tabsJson())) {
                issues.add(screen + ": tabsJson must stay empty (tabs are buttons)");
            }
            if (logical.buttonsJson() == null || !logical.buttonsJson().contains("tab:")) {
                issues.add(screen + ": buttonsJson missing tab: actions under title");
            }
            if (logical.layoutJson() == null || !logical.layoutJson().contains("tabsUnderTitle")) {
                issues.add(screen + ": layoutJson missing tabsUnderTitle");
            }
            if (logical.layoutJson() == null || !logical.layoutJson().contains("\"titleAlign\":\"center\"")) {
                issues.add(screen + ": layoutJson titleAlign must be center");
            }
            if (logical.buttonsJson() == null || !logical.buttonsJson().contains("\"screen\":\"" + screen + "\"")) {
                issues.add(screen + ": buttonsJson missing args.screen metadata");
            }
            GuiOpenPacket wire = LmGuiNetwork.applyHubShim(logical);
            if (wire == null) {
                issues.add(screen + ": shim returned null");
                continue;
            }
            if (UltraScreenIds.needsHubShim(screen) && !"hub".equalsIgnoreCase(wire.screenId())) {
                issues.add(screen + ": wire screenId=" + wire.screenId() + " (expected hub)");
            }
            if (wire.layoutJson() == null || !wire.layoutJson().contains("\"titleAlign\":\"center\"")) {
                issues.add(screen + ": wire layoutJson titleAlign must stay center after hub shim");
            }
            if (wire.title() == null || !wire.title().equals(logical.title())) {
                issues.add(screen + ": shim altered title");
            }
            if (wire.panelWidth() <= 0 || wire.panelHeight() <= 0) {
                issues.add(screen + ": shim lost panel bounds");
            }
        }
        if (issues.isEmpty()) {
            LmLog.event(
                    "[{}] Ultra tab: self-check OK (logical screen + hub wire shim, no CNPC)",
                    AdaptiveDifficultyMod.MOD_ID);
        } else {
            AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] Ultra tab: self-check issues: {}", AdaptiveDifficultyMod.MOD_ID, issues);
        }
    }

    /**
     * Staff trust boundary: forged GuiActionPackets for admin/config/progression/skills /
     * {@code do:admin:*} / reload must require staff. Player systems must not.
     */
    public static void verifyStaffGate() {
        List<String> broken = new ArrayList<>();
        for (String system : List.of("admin", "config", "progression", "skills")) {
            if (!UltraGuiActions.isStaffOnlySystem(system)) {
                broken.add("isStaffOnlySystem missing " + system);
            }
            if (!UltraGuiActions.requiresStaff(system, "nav:home")) {
                broken.add("staff screen " + system + " must require staff");
            }
            if (!UltraGuiActions.requiresStaff("hub", "open:" + system)) {
                broken.add("open:" + system + " must require staff");
            }
        }
        for (String act :
                List.of(
                        "do:admin:status",
                        "do:reload",
                        "do:syslog:status",
                        "do:guitest_ack",
                        "admin",
                        "config",
                        "progression",
                        "skills")) {
            if (!UltraGuiActions.requiresStaff("hub", act)) {
                broken.add(act + " must require staff on hub");
            }
        }
        if (!UltraGuiActions.requiresStaff("rival", "do:admin:status")) {
            broken.add("rival do:admin:status must require staff");
        }
        if (!UltraGuiActions.requiresStaff("spar", "do:admin:status")) {
            broken.add("spar do:admin:status must require staff");
        }
        for (String act :
                List.of(
                        "open:difficulty",
                        "open:rival",
                        "open:spar",
                        "open:prestige",
                        "open:character",
                        "open:skillcheck",
                        "do:activate:1",
                        "tab:tiers",
                        "nav:hub")) {
            if (UltraGuiActions.requiresStaff("hub", act)) {
                broken.add("player action wrongly staff-gated: " + act);
            }
        }
        if (UltraGuiActions.requiresStaff("rival", "do:challenge:accept")) {
            broken.add("rival challenge must stay player-facing");
        }
        if (UltraGuiActions.requiresStaff("difficulty", "do:activate:1")) {
            broken.add("difficulty activate must stay player-facing");
        }
        if (!UltraGuiActions.requiresStaff(
                "character", "do:android_staff:convert:uuid:00000000-0000-0000-0000-000000000001")) {
            broken.add("android staff convert must require staff");
        }
        if (!UltraGuiActions.requiresStaff(
                "character", "do:android_staff:remove:uuid:00000000-0000-0000-0000-000000000001")) {
            broken.add("android staff remove must require staff");
        }
        if (UltraGuiActions.requiresStaff("character", "do:android_remove")) {
            broken.add("android_remove must stay player-facing");
        }
        if (!UltraGuiActions.requiresStaff("character", "do:android")) {
            broken.add("self android convert must stay staff-only");
        }
        if (!UltraCharacterScreens.isStaffAndroidPage("android_staff")
                || !UltraCharacterScreens.isStaffAndroidPage("android_staff:1")
                || !UltraCharacterScreens.isStaffAndroidPage(
                        "android_target:uuid:00000000-0000-0000-0000-000000000001")
                || !UltraCharacterScreens.isStaffAndroidPage(
                        "android_confirm:remove:uuid:00000000-0000-0000-0000-000000000001")) {
            broken.add("staff android pages must be recognized for the opener gate");
        }
        if (UltraCharacterScreens.isStaffAndroidPage("android_remove")
                || UltraCharacterScreens.isStaffAndroidPage("android")) {
            broken.add("player android tab must not be treated as the staff picker");
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Ultra staff gate self-check OK", AdaptiveDifficultyMod.MOD_ID);
        } else {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] Ultra staff gate self-check FAILED: {}",
                    AdaptiveDifficultyMod.MOD_ID,
                    broken);
            throw new IllegalStateException(
                    "LegacyMechanics Ultra staff gate self-check failed: " + broken);
        }
    }

    /**
     * Audit hub + Home-tab {@code open:} targets: each must normalize to a registered builder
     * and not collapse to hub unless the target truly is hub.
     */
    public static void verifyMenuLinks() {
        List<String> broken = new ArrayList<>();
        List<String[]> expected =
                List.of(
                        new String[] {"hub", "open:difficulty", "difficulty"},
                        new String[] {"hub", "open:rival", "rival"},
                        new String[] {"hub", "open:spar", "spar"},
                        new String[] {"hub", "open:prestige", "prestige"},
                        new String[] {"hub", "open:skillcheck", "skillcheck"},
                        new String[] {"hub", "open:skills", "skills"},
                        new String[] {"hub", "open:character", "character"},
                        new String[] {"hub", "open:admin", "admin"},
                        new String[] {"admin", "open:progression", "progression"},
                        new String[] {"admin", "open:config", "config"},
                        new String[] {"difficulty", "open:admin", "admin"},
                        new String[] {"prestige", "open:prestige", "prestige"});
        for (String[] row : expected) {
            String from = row[0];
            String action = row[1];
            String want = row[2];
            String target = action.startsWith("open:") ? action.substring(5) : action;
            String logical = UltraScreenIds.normalizeLogical(target);
            if (!want.equals(logical)) {
                broken.add(from + " " + action + " -> normalize=" + logical + " (want " + want + ")");
                continue;
            }
            if (!UltraScreenIds.BUILDER_IDS.contains(logical)
                    && !UltraScreenIds.PROTOCOL_IDS.contains(logical)) {
                broken.add(from + " " + action + " -> " + logical + " not in BUILDER/PROTOCOL ids");
            }
        }
        // Structural: hub probe must emit skillcheck + character opens, not nav:hub back.
        List<GuiOpenPacket> hubPkts =
                UltraScreenSpec.captureSends(() -> probeBuilder("hub"));
        if (hubPkts.isEmpty()) {
            broken.add("hub: no packet for link audit");
        } else {
            String buttons = hubPkts.get(0).buttonsJson() == null ? "" : hubPkts.get(0).buttonsJson();
            if (!buttons.contains("open:skillcheck") && !buttons.contains("open:skills")) {
                broken.add("hub: missing open:skillcheck / open:skills button");
            }
            if (!buttons.contains("open:character")) {
                broken.add("hub: missing open:character button");
            }
            if (buttons.contains("nav:hub")) {
                broken.add("hub: still has nav:hub (Back to main menu) - remove footerBackToMain");
            }
            if (buttons.contains("nav:refresh") || buttons.contains("Refresh")) {
                broken.add("hub: must not show Refresh");
            }
            if (buttons.contains("\"icon\":\"minecraft:")) {
                broken.add("hub: system tiles must not emit vanilla item icons");
            }
            if (buttons.contains("\"icon\":\"\"") || buttons.contains("not-an-rl")) {
                broken.add("hub: blank or invalid icon ids must be omitted");
            }
            if (hubPkts.get(0).layoutJson() == null
                    || !hubPkts.get(0).layoutJson().contains("scrollBody")) {
                broken.add("hub: layoutJson missing scrollBody / shared body metrics");
            }
            if (hubPkts.get(0).layoutJson() == null
                    || !hubPkts.get(0).layoutJson().contains("\"buttonPad\":")) {
                broken.add("hub: layoutJson missing buttonPad");
            }
            if (hubPkts.get(0).layoutJson() == null
                    || !hubPkts.get(0).layoutJson().contains("\"titleAlign\":\"center\"")) {
                broken.add("hub: layoutJson missing titleAlign=center");
            }
        }
        // layoutJson must stay valid + title-centered even when callers omit titleAlign or oversize.
        String forced =
                GuiOpenPacket.sanitizeLayoutJson(
                        "{\"center\":true,\"margin\":10,\"panelWidth\":320,\"panelHeight\":200}",
                        320,
                        200);
        if (forced == null || !forced.contains("\"titleAlign\":\"center\"")) {
            broken.add("sanitizeLayoutJson must force titleAlign=center");
        }
        String recovered = GuiOpenPacket.sanitizeLayoutJson("{not-json", 320, 200);
        if (recovered == null || !recovered.contains("\"titleAlign\":\"center\"")) {
            broken.add("sanitizeLayoutJson invalid JSON must fall back with titleAlign=center");
        }
        if (!"8".equals(UltraStyle.readableButtonInk("normal", "5"))
                || !"8".equals(UltraStyle.readableButtonInk("confirm", "d"))
                || !"8".equals(UltraStyle.readableButtonInk("normal", "6"))
                || !"8".equals(UltraStyle.readableButtonInk("confirm", "e"))) {
            broken.add("purple/gold/yellow button ink must become dark gray on light buttons");
        }
        if (!"5".equals(UltraStyle.readableButtonInk("danger", "5"))
                || !"c".equals(UltraStyle.readableButtonInk("normal", "c"))
                || !"8".equals(UltraStyle.readableButtonInk("dim", "5"))) {
            broken.add("readable button ink must keep danger purple, normal red, and dim gray");
        }
        String mark = UltraStyle.MARK;
        List<GuiOpenPacket> rivalInk =
                UltraScreenSpec.captureSends(() -> UltraScreenSpec.of("rival")
                        .title("Rival")
                        .page("home")
                        .button("do:declare", "Declare", "confirm")
                        .button("do:spectate", "Spectate", "normal")
                        .send(null));
        if (rivalInk.isEmpty()) {
            broken.add("rival ink probe produced no packet");
        } else {
            String buttons = rivalInk.get(0).buttonsJson() == null ? "" : rivalInk.get(0).buttonsJson();
            String layout = rivalInk.get(0).layoutJson() == null ? "" : rivalInk.get(0).layoutJson();
            if (buttons.contains(mark + "5")
                    || buttons.contains(mark + "d")
                    || layout.contains("\"accent\":\"5\"")) {
                broken.add("rival chrome must not use dark purple on the gold header or light buttons");
            }
            if (!buttons.contains(mark + "fDeclare") && !buttons.contains(mark + "8Declare")) {
                broken.add("rival light buttons must use white or dark gray label ink");
            }
        }
        List<GuiOpenPacket> sparInk =
                UltraScreenSpec.captureSends(() -> UltraScreenSpec.of("spar")
                        .title("Sparring")
                        .page("main")
                        .button("do:ping", "Spar", "confirm")
                        .send(null));
        if (sparInk.isEmpty()) {
            broken.add("spar ink probe produced no packet");
        } else {
            String buttons = sparInk.get(0).buttonsJson() == null ? "" : sparInk.get(0).buttonsJson();
            if (buttons.contains(mark + "6Spar")
                    || buttons.contains(mark + "eSpar")
                    || buttons.contains(mark + "4Spar")) {
                broken.add("spar confirm label must not use gold, yellow, or staff dark red");
            }
            if (!buttons.contains(mark + "3Spar")) {
                broken.add("spar confirm label must use dark aqua ink");
            }
            String sparLayout = sparInk.get(0).layoutJson() == null ? "" : sparInk.get(0).layoutJson();
            if (!sparLayout.contains("\"accent\":\"3\"") || sparLayout.contains("\"accent\":\"4\"")) {
                broken.add("spar title accent must be dark aqua, not staff dark red");
            }
        }
        if (!"3".equals(UltraStyle.systemAccentCode("spar"))
                || !"4".equals(UltraStyle.systemAccentCode("admin"))) {
            broken.add("spar accent must stay dark aqua and admin accent dark red");
        }
        String[] systems = {"character", "difficulty", "progression", "prestige", "spar", "rival", "hub"};
        for (String system : systems) {
            if (!UltraStyle.systemIcon(system).isBlank()) {
                broken.add("system icons must stay blank (no vanilla item marks): " + system);
            }
        }
        if (!"minecraft:textures/item/iron_sword.png"
                .equals(UltraStyle.normalizeIcon("Minecraft:textures/item/iron_sword.png"))) {
            broken.add("normalizeIcon must accept a texture path");
        }
        if (!"".equals(UltraStyle.normalizeIcon("not-an-rl"))
                || !"".equals(UltraStyle.normalizeIcon(""))
                || !"".equals(UltraStyle.normalizeIcon("mine/craft:iron_sword"))) {
            broken.add("normalizeIcon must drop ids that are not namespace:path");
        }
        // 4.8.2: banner icons keep their layers in order; a malformed one is dropped.
        if (!"lmbanner:red/sc:0,bo:15".equals(UltraStyle.normalizeIcon("lmbanner:Red/sc:0,bo:black"))
                || !"".equals(UltraStyle.normalizeIcon("lmbanner:nocolour/sc:0"))
                || !"".equals(UltraStyle.normalizeIcon("lmbanner:red/sc:99"))) {
            broken.add("normalizeIcon must keep a valid banner icon and drop a malformed one");
        }
        String tabJson = UltraScreenSpec.tabEntryJson("home", "Home", "minecraft:emerald");
        if (tabJson == null
                || !tabJson.contains("\"icon\":\"minecraft:emerald\"")
                || !tabJson.contains("\"id\":\"home\"")) {
            broken.add("tabEntryJson must include id and an explicit icon");
        }
        if (UltraScreenSpec.tabEntryJson("home", "Home", UltraStyle.systemIcon("difficulty")).contains("\"icon\"")
                || UltraScreenSpec.tabEntryJson("home", "Home", "not-an-rl").contains("\"icon\"")) {
            broken.add("tabEntryJson must omit a blank or invalid icon");
        }
        List<GuiOpenPacket> progInk =
                UltraScreenSpec.captureSends(() -> probeBuilder("progression"));
        if (progInk.isEmpty()
                || progInk.get(0).buttonsJson() == null
                || progInk.get(0).buttonsJson().contains("\"icon\":\"minecraft:")) {
            broken.add("progression: tab buttons must not carry a vanilla item icon");
        }
        String[] footerScreens = {
            "hub", "difficulty", "rival", "spar", "prestige", "character",
            "skillcheck", "skills", "admin", "config", "progression"
        };
        // 4.7.71: the one back() footer, on a page one level under the system's Home (from the page registry):
        // Back on the left, Main menu on the right, both style normal; with no such page, a lone Back to main menu.
        for (String id : footerScreens) {
            String sub = null;
            for (PageRegistry.Page pg : PageRegistry.all()) {
                if (pg.screen().equals(id) && !pg.pattern().contains("*") && !PageRegistry.systemHome(id, pg.pattern())) {
                    String[] up = PageRegistry.parent(id, pg.pattern());
                    if (up != null && up[0].equals(id) && PageRegistry.systemHome(id, up[1])) {
                        sub = pg.pattern();
                        break;
                    }
                }
            }
            String probePage = sub == null ? "footer_probe" : sub;
            List<GuiOpenPacket> footerInk =
                    UltraScreenSpec.captureSends(() -> UltraScreenSpec.of(id)
                            .title("Footer")
                            .page(probePage)
                            .back()
                            .send(null));
            if (footerInk.isEmpty() || footerInk.get(0).buttonsJson() == null) {
                broken.add(id + " footer probe produced no packet");
                continue;
            }
            String footerButtons = footerInk.get(0).buttonsJson();
            if (!"normal".equals(footerButtonStyle(footerButtons, "Main menu"))
                    || (sub != null && !"normal".equals(footerButtonStyle(footerButtons, "Back to ")))) {
                broken.add(id + " footer buttons must use style normal (" + probePage + ")");
            }
            if (sub != null && footerButtonX(footerButtons, "Back to ") != UltraStyle.COL_L) {
                broken.add(id + " footer Back must sit in the left column (" + probePage + ")");
            }
            // The main menu exit is the button whose (qualified) action ends in nav:hub.
            int mainX = -1;
            for (JsonElement el : JsonParser.parseString(footerButtons).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                String bid = o.has("id") ? o.get("id").getAsString() : "";
                if (bid.endsWith("nav:hub") && o.has("x")) {
                    mainX = Math.max(mainX, o.get("x").getAsInt());
                }
            }
            if (mainX != UltraStyle.COL_R) {
                broken.add(id + " footer must keep Main menu in the standard right column, x=" + mainX + " (" + probePage + ")");
            }
            // Dark gray is the disabled look; footers use the same ink as the system's body buttons.
            String bodyInk = UltraStyle.readableButtonInk(
                    UltraStyle.STYLE_NORMAL, UltraStyle.systemAccentCode(id));
            if (!"8".equals(bodyInk) && footerButtons.contains(UltraStyle.MARK + "8Main menu")) {
                broken.add(id + " footer must not use the dark-gray disabled ink");
            }
        }
        if (!"End Dimension Strength".equals(ConfigEditor.staffLabel("enableEndDimensionStrength"))) {
            broken.add("config label must read End Dimension Strength, not the raw field id");
        }
        String endDesc = ConfigEditor.friendlyDescription(
                "difficulty", "enableEndDimensionStrength", "true");
        if (endDesc == null
                || endDesc.isBlank()
                || endDesc.contains("enableEndDimensionStrength")
                || endDesc.startsWith("Turns ")) {
            broken.add("config description must say what End Dimension Strength does");
        }
        if (!"The End".equals(ConfigEditor.sectionTitle("difficulty", "enableEndDimensionStrength"))) {
            broken.add("enableEndDimensionStrength must be grouped under The End");
        }
        boolean sawBoss = false;
        boolean sawScale = false;
        boolean sawSpawn = false;
        for (ConfigEditor.SectionLink link : ConfigEditor.sections("difficulty")) {
            if (link == null || link.title() == null) {
                continue;
            }
            if ("Boss Behavior".equals(link.title())) {
                sawBoss = true;
            }
            if ("Player Scaling".equals(link.title())) {
                sawScale = true;
            }
            if ("Mob Spawning".equals(link.title())) {
                sawSpawn = true;
            }
        }
        if (!sawBoss || !sawScale || !sawSpawn) {
            broken.add("difficulty config must group Boss Behavior, Player Scaling, and Mob Spawning");
        }
        if (!"ON".equals(ConfigEditor.defaultShown("difficulty", "enableEndDimensionStrength"))) {
            broken.add("End Dimension Strength must show its default as ON");
        }
        List<GuiOpenPacket> charPkts =
                UltraScreenSpec.captureSends(() -> probeBuilder("character"));
        if (!charPkts.isEmpty()) {
            GuiOpenPacket charPkt = charPkts.get(0);
            String layout = charPkt.layoutJson() == null ? "" : charPkt.layoutJson();
            if (!layout.contains("playerModel")) {
                broken.add("character: layoutJson missing playerModel");
            }
            // Character home keeps its model for every player (4.7.55: only Preview forms is staff-only);
            // the standard model is drawn at its menu box, the right edge of a 426-wide menu.
            JsonObject pm = JsonParser.parseString(layout).getAsJsonObject().has("playerModel")
                    ? JsonParser.parseString(layout).getAsJsonObject().getAsJsonObject("playerModel")
                    : new JsonObject();
            ModelPreview.Box want = ModelPreview.MENU_STANDARD;
            if (!pm.has("y") || pm.get("x").getAsInt() != want.x() || pm.get("y").getAsInt() != want.y()
                    || pm.get("width").getAsInt() != want.w() || pm.get("height").getAsInt() != want.h()) {
                broken.add("character: playerModel must be drawn at ModelPreview.MENU_STANDARD " + want + ", got " + pm);
            }
            if (layout.contains("\"scale\":1.5") || layout.contains("\"scale\": 1.5")) {
                broken.add("character: playerModel scale 1.5 overshoots panel - use 0.9");
            } else if (!(layout.contains("\"scale\":0.9") || layout.contains("\"scale\": 0.9"))) {
                broken.add("character: playerModel scale must be 0.9 (1.0 still clipped the head)");
            }
            String buttons = charPkt.buttonsJson() == null ? "" : charPkt.buttonsJson();
            // 4.7.84 (C-2): Home / Looks / Story.
            if (!buttons.contains("\"label\":\"Looks\"")
                    || !buttons.contains("\"label\":\"Story\"")
                    || !buttons.contains("\"label\":\"Home\"")) {
                broken.add("character: tab buttons must be Home/Looks/Story (short labels)");
            }
            if (buttons.contains("Android Removal") || buttons.contains("Saga Reset")) {
                broken.add("character: long tab labels overflow the native tab buttons");
            }
            // No section-sign / mojibake leftovers in any button label.
            if (buttons.indexOf('\u00A7') >= 0 || buttons.indexOf('\u00C2') >= 0) {
                broken.add("character: buttonsJson still has section-sign or C2 mojibake bytes");
            }
            if (buttons.contains("\"icon\":\"minecraft:")) {
                broken.add("character: tab buttons must not carry a vanilla item icon");
            }
            // 4.7.83: labels are measured by real glyph widths since 4.7.81; "Android Removal" (81px) fits a 102px
            // tab now, so the sample is one that truly overflows.
            String wide = "Android Removal Service";
            String fit = UltraStyle.fitAsciiLabel(wide, UltraStyle.labelMaxWidth(102));
            if (!UltraStyle.fitAsciiLabel("Android Removal", UltraStyle.labelMaxWidth(102)).equals("Android Removal")) {
                broken.add("fitAsciiLabel must keep a label that fits by real width");
            }
            if (fit.indexOf('\u00E2') >= 0 || fit.indexOf('\u2026') >= 0) {
                broken.add("fitAsciiLabel must use ASCII ellipsis only");
            }
            if (!fit.endsWith("...") || fit.length() >= wide.length()
                    || UltraStyle.textWidthPx(fit) > UltraStyle.labelMaxWidth(102)) {
                broken.add("fitAsciiLabel must clip labels that exceed tab text budget");
            }
        }
        for (String tablessId : TABLESS_SCREEN_IDS) {
            List<GuiOpenPacket> skillPkts =
                    UltraScreenSpec.captureSends(() -> probeBuilder(tablessId));
            if (skillPkts.isEmpty()) {
                broken.add(tablessId + ": no GuiOpenPacket for tab-less probe");
                continue;
            }
            if (hasTabBarEntries(skillPkts.get(0).tabsJson())) {
                broken.add(tablessId + ": must have no tab bar (empty tabsJson)");
            }
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Ultra menu link audit OK ({} open: targets + hub/character layout checks)",
                    AdaptiveDifficultyMod.MOD_ID,
                    expected.size());
        } else {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] Ultra menu link audit FAILED: {}", AdaptiveDifficultyMod.MOD_ID, broken);
            throw new IllegalStateException(
                    "LegacyMechanics Ultra menu link audit failed: " + broken);
        }
    }

    /**
     * Hub shim: when {@link UltraScreenIds#KAIPATH_DYNAMIC_ANY_SCREEN_ID} is false, non-registered
     * logical ids rewrite wire screenId to hub. When dynamic-any is on (KaiPath 1.3.1+), expect
     * an empty tunnel set and identity wire ids.
     */
    public static void verifyHubShim() {
        List<String> issues = new ArrayList<>();
        Set<String> tunneled = UltraScreenIds.hubShimTunnelIds();
        if (UltraScreenIds.KAIPATH_DYNAMIC_ANY_SCREEN_ID) {
            if (!tunneled.isEmpty()) {
                issues.add("dynamic-any on but tunnel set non-empty: " + tunneled);
            }
            for (String logical : UltraScreenIds.BUILDER_IDS) {
                GuiOpenPacket built =
                        UltraScreenSpec.of(logical)
                                .title(logical)
                                .page("main")
                                .activeTab("home")
                                .tabs("home|Home")
                                .line("shim-probe")
                                .buttonLeft("nav:home", "Home", "dim")
                                .toPacket();
                GuiOpenPacket wire = LmGuiNetwork.applyHubShim(built);
                if (wire == null || !logical.equalsIgnoreCase(wire.screenId())) {
                    issues.add(
                            logical
                                    + ": expected identity wire id, got "
                                    + (wire == null ? "null" : wire.screenId()));
                }
            }
            if (issues.isEmpty()) {
                LmLog.event(
                        "[{}] Ultra hub shim self-check OK (dynamic screen ids - no tunneling)",
                        AdaptiveDifficultyMod.MOD_ID);
            } else {
                AdaptiveDifficultyMod.LOGGER.warn(
                        "[{}] Ultra hub shim self-check issues: {}", AdaptiveDifficultyMod.MOD_ID, issues);
            }
            return;
        }
        for (String logical : tunneled) {
            GuiOpenPacket built =
                    UltraScreenSpec.of(logical)
                            .title(logical)
                            .page("main")
                            .activeTab("home")
                            .tabs("home|Home")
                            .line("shim-probe")
                            .buttonLeft("nav:home", "Home", "dim")
                            .toPacket();
            GuiOpenPacket wire = LmGuiNetwork.applyHubShim(built);
            if (wire == null || !"hub".equalsIgnoreCase(wire.screenId())) {
                issues.add(logical + ": wire screenId=" + (wire == null ? "null" : wire.screenId()));
                continue;
            }
            if (wire.layoutJson() == null || !wire.layoutJson().contains(logical)) {
                issues.add(logical + ": layoutJson missing system metadata");
            }
            if (wire.layoutJson() == null || !wire.layoutJson().contains("\"titleAlign\":\"center\"")) {
                issues.add(logical + ": layoutJson titleAlign must be center after hub shim");
            }
            if (wire.buttonsJson() == null || !wire.buttonsJson().contains("\"screen\":\"" + logical + "\"")) {
                issues.add(logical + ": buttons lost args.screen");
            }
            if (wire.panelWidth() != built.panelWidth() || wire.panelHeight() != built.panelHeight()) {
                issues.add(logical + ": panel size changed by shim");
            }
        }
        // Registered ids must not be rewritten.
        GuiOpenPacket hub = UltraScreenSpec.of("hub").title("Hub").page("main").button("nav:home", "Home", "dim").toPacket();
        GuiOpenPacket hubWire = LmGuiNetwork.applyHubShim(hub);
        if (hubWire == null || !"hub".equalsIgnoreCase(hubWire.screenId())) {
            issues.add("hub: unexpected wire id");
        }
        if (issues.isEmpty()) {
            LmLog.event(
                    "[{}] Ultra hub shim self-check OK (tunneling {})",
                    AdaptiveDifficultyMod.MOD_ID,
                    tunneled);
        } else {
            AdaptiveDifficultyMod.LOGGER.warn(
                    "[{}] Ultra hub shim self-check issues: {}", AdaptiveDifficultyMod.MOD_ID, issues);
        }
    }

    /**
     * Body copy must end at or above the first content button. A minimum body height that
     * ignores that boundary paints text through the buttons; leftover lines scroll.
     */
    /**
     * Every menu layout self-test, in boot order. Throws {@link IllegalStateException} on the
     * first failing group. Boot catches it and logs (LmGuiNetwork) unless strict.
     */
    public static void runAll() {
        runAtStartup();
        verifyTabStaysOnScreen();
        verifyHubShim();
        verifyMenuLinks();
        verifyStaffGate();
        verifyBodyCap();
        verifyConfigActionRow();
        verifyConfigFieldHints();
        verifyConfigNumberRanges();
        verifyConfigFieldBudget();
        verifyDojoWarExpiry();
        verifyDojoPlacement();
        verifyFirstSuperformChoice();
        verifyPickerPaging();
        verifyTitlesSurvivePrestige();
        verifyMenuFit();
        verifyHeightBudget();
    }

    // ------------------------------------------------------------------ 4.7.84 (X5) height budget

    /**
     * Tallest native panel (GUI px) a player page may ask for: at that height the menu stays at 0.75x or more on an
     * 854x480 window at GUI 2 and on 1366x768 at GUI 3, so no button drops under 12 px.
     */
    public static final int HEIGHT_BUDGET_PX = 300;

    /**
     * WARN only for now (4.7.84): over-budget pages are logged, never fail the boot. Flip to true once every system's
     * pages are within budget; {@link #verifyHeightBudget} then throws like the other menu checks.
     */
    public static final boolean HEIGHT_BUDGET_STRICT = true;   // 4.7.86: an over-budget page fails the boot self-test

    /**
     * Pages allowed over the budget: staff and config pages (staff use large windows and these pages are tools,
     * not play). Matched against the page's registry entry ({@code screen|pattern}), or the screen alone.
     */
    public static final Set<String> HEIGHT_BUDGET_ALLOW = Set.of("admin", "config", "skills", "progression",
            "difficulty|admin", "difficulty|eventlog", "difficulty|stats", "rival|admin", "spar|admin",
            "character|form_preview:0", "character|form_preview:*", "character|android_staff",
            "character|android_staff:*", "character|android_target:**");

    /** Tallest height seen per page ({@code screen|pattern}) since boot, with the concrete page id that had it. */
    private static final Map<String, int[]> SEEN_HEIGHT = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, String> SEEN_PAGE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The native panel height a menu packet asks for ({@code layoutJson.panelHeight}, the same number the LM client
     * scales to the window), or -1 for a packet that is not a centered menu (the config editor's full screen).
     */
    public static int nativePanelHeight(GuiOpenPacket pkt) {
        if (pkt == null) {
            return -1;
        }
        try {
            JsonObject lay = JsonParser.parseString(pkt.layoutJson()).getAsJsonObject();
            if (lay.has("fillScreen") || !lay.has("center") || !lay.get("center").getAsBoolean()) {
                return -1;
            }
            return lay.has("panelHeight") ? lay.get("panelHeight").getAsInt() : pkt.panelHeight();
        } catch (RuntimeException e) {
            return pkt.panelHeight();
        }
    }

    /** The registry key of a page ({@code screen|pattern}), or {@code screen|page} when it has no entry. */
    static String budgetKey(String screen, String page) {
        PageRegistry.Page e = PageRegistry.find(screen, page);
        return e == null ? screen + "|" + page : e.screen() + "|" + e.pattern();
    }

    /** True for a staff or config page, which may be taller than {@link #HEIGHT_BUDGET_PX}. */
    public static boolean heightBudgetAllowed(String screen, String page) {
        String key = budgetKey(screen, page);
        PageRegistry.Page e = PageRegistry.find(screen, page);
        return HEIGHT_BUDGET_ALLOW.contains(screen) || HEIGHT_BUDGET_ALLOW.contains(key)
                || (e != null && e.staff()) || UltraGuiActions.isStaffOnlySystem(screen);
    }

    /** "screen|page 342px (budget 300)" for every packet over budget and not allowed; empty when all fit. */
    public static List<String> overBudgetPages(java.util.Collection<GuiOpenPacket> packets) {
        List<String> out = new ArrayList<>();
        if (packets == null) {
            return out;
        }
        for (GuiOpenPacket pkt : packets) {
            int h = nativePanelHeight(pkt);
            if (h > HEIGHT_BUDGET_PX && !heightBudgetAllowed(pkt.screenId(), pkt.pageId())) {
                out.add(pkt.screenId() + "|" + pkt.pageId() + " " + h + "px (budget " + HEIGHT_BUDGET_PX + ")");
            }
        }
        return out;
    }

    /**
     * Every page sent (or captured by the UI probe) since boot that was over budget, tallest first:
     * "registry key 342px (budget 300), e.g. screen|page". The probe calls this after its crawl.
     */
    public static List<String> overBudgetPages() {
        List<Map.Entry<String, int[]>> rows = new ArrayList<>(SEEN_HEIGHT.entrySet());
        rows.sort((a, b) -> Integer.compare(b.getValue()[0], a.getValue()[0]));
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, int[]> r : rows) {
            if (r.getValue()[0] > HEIGHT_BUDGET_PX) {
                out.add(r.getKey() + " " + r.getValue()[0] + "px (budget " + HEIGHT_BUDGET_PX + "), e.g. "
                        + SEEN_PAGE.getOrDefault(r.getKey(), r.getKey()));
            }
        }
        return out;
    }

    /** Forget what {@link #overBudgetPages()} has seen (the probe, before a crawl). */
    public static void resetHeightBudget() {
        SEEN_HEIGHT.clear();
        SEEN_PAGE.clear();
    }

    /**
     * {@link UltraScreenSpec#send} reports each menu page here. A player page over budget is remembered for
     * {@link #overBudgetPages()} and logged once per page as a WARN.
     */
    static void observeHeight(GuiOpenPacket pkt) {
        int h = nativePanelHeight(pkt);
        if (h <= 0 || pkt.screenId() == null || heightBudgetAllowed(pkt.screenId(), pkt.pageId())) {
            return;
        }
        String key = budgetKey(pkt.screenId(), pkt.pageId());
        int[] prev = SEEN_HEIGHT.computeIfAbsent(key, k -> new int[] {0});
        synchronized (prev) {
            if (h > prev[0]) {
                prev[0] = h;
                SEEN_PAGE.put(key, pkt.screenId() + "|" + pkt.pageId());
            }
        }
        if (h > HEIGHT_BUDGET_PX && WARNED.add(key)) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] height budget: {} is {}px tall (budget {}px); it shrinks below"
                    + " 0.75x on small windows", AdaptiveDifficultyMod.MOD_ID, pkt.screenId() + "|" + pkt.pageId(), h,
                    HEIGHT_BUDGET_PX);
        }
    }

    /**
     * X5 at boot: every builder's probe page is measured against {@link #HEIGHT_BUDGET_PX} (staff and config pages
     * allowed). A WARN list for now ({@link #HEIGHT_BUDGET_STRICT} false); real pages are measured as they are sent
     * ({@link #overBudgetPages()}).
     */
    public static void verifyHeightBudget() {
        List<GuiOpenPacket> all = new ArrayList<>();
        for (String id : UltraScreenIds.BUILDER_IDS) {
            if (id == null || id.isBlank()) {
                continue;
            }
            try {
                all.addAll(UltraScreenSpec.captureSends(() -> probeBuilder(id)));
            } catch (Throwable t) {
                // runAtStartup reports builder failures; the budget only measures what was built.
            }
        }
        List<String> over = overBudgetPages(all);
        if (over.isEmpty()) {
            LmLog.event("[{}] Ultra height budget self-check OK ({} pages, budget {}px)", AdaptiveDifficultyMod.MOD_ID,
                    all.size(), HEIGHT_BUDGET_PX);
            return;
        }
        if (HEIGHT_BUDGET_STRICT) {
            AdaptiveDifficultyMod.LOGGER.error("[{}] Ultra height budget self-check FAILED: {}",
                    AdaptiveDifficultyMod.MOD_ID, over);
            throw new IllegalStateException("LegacyMechanics Ultra height budget self-check failed: " + over);
        }
        AdaptiveDifficultyMod.LOGGER.warn("[{}] Ultra height budget WARN ({} over {}px): {}",
                AdaptiveDifficultyMod.MOD_ID, over.size(), HEIGHT_BUDGET_PX, over);
    }

    /**
     * Every player menu is a centered panel sized to its page (4.7.55): no fillScreen and no design
     * box, centered with the standard margin, as wide as the menu needs (never over
     * {@link UltraStyle#MENU_MAX_W}) and exactly as tall as its content plus the Close band.
     * Nothing is pinned with {@code footer:true}: when the panel is taller than the window, the LM
     * client scales it to fit and past the 0.5x floor the whole page scrolls (body, rows and footer
     * together; {@code NativeMenuFit}), so the footer is always reachable at GUI scale 3 and 4.
     * 4.8.2: pinned to the native panel (these were KaiPath's panel rules before the bridge went).
     * The numbers come from {@link UltraStyle}, not from this test.
     */
    public static void verifyMenuFit() {
        List<String> broken = new ArrayList<>();
        if (UltraStyle.MENU_MAX_W > 480 - 2 * UltraStyle.PANEL_MARGIN) {
            broken.add("MENU_MAX_W " + UltraStyle.MENU_MAX_W + " is wider than 1080p at GUI scale 4 allows");
        }
        if (UltraStyle.MENU_MODEL_BOTTOM > UltraStyle.MENU_SMALL_H - UltraStyle.MENU_CLOSE_BAND) {
            broken.add("model column ends at " + UltraStyle.MENU_MODEL_BOTTOM + ", below the scroll area of the"
                    + " smallest panel (" + (UltraStyle.MENU_SMALL_H - UltraStyle.MENU_CLOSE_BAND) + ")");
        }
        if (UltraStyle.MENU_W < UltraStyle.PANEL_MIN_W || UltraStyle.MENU_MODEL_W > UltraStyle.MENU_MAX_W) {
            broken.add("menu widths " + UltraStyle.MENU_W + "/" + UltraStyle.MENU_MODEL_W + " are outside "
                    + UltraStyle.PANEL_MIN_W + ".." + UltraStyle.MENU_MAX_W);
        }
        for (String id : UltraScreenIds.BUILDER_IDS) {
            if (id == null || id.isBlank() || "config".equals(id)) {
                continue;
            }
            for (GuiOpenPacket pkt : UltraScreenSpec.captureSends(() -> probeBuilder(id))) {
                checkMenuPacket(broken, id, pkt, true);
            }
        }
        // The densest real page shape: tabs, a model with its spin toggle, body text, a search
        // field with its button, and 19 controls (the Body Parts shop).
        UltraScreenSpec dense = UltraScreenSpec.of("character")
                .fitMenu()
                .title("Character Services")
                .page("bodyparts:0")
                .playerModel(ModelPreview.STANDARD.x(), ModelPreview.STANDARD.y(), ModelPreview.STANDARD.w(),
                        ModelPreview.STANDARD.h(), 0.9f, true)
                .line("Body parts 1/14 On: none")
                .line("Extra pieces for your model. A locked piece charges Ancient Coins when you turn it on.")
                .line("Shown on model previews; unlocked pieces stay in your list.")
                .buttonsAfterLines();
        dense.fixedButton("do:model_rotate:bodyparts:0", "Stop spin", "normal",
                ModelPreview.STANDARD.x(), ModelPreview.STANDARD.y() + ModelPreview.STANDARD.h() + 4, 86);
        for (int i = 0; i < 18; i++) {
            if (i % 2 == 0) {
                dense.buttonLeft("page:bodyparts:" + i, "Part " + i, "normal");
            } else {
                dense.buttonRight("page:bodyparts:" + i, "Part " + i, "normal").rowGap();
            }
        }
        dense.textField("input:bodypart_query", "", "e.g. horns", UltraStyle.COL_L, dense.row(), 200,
                UltraStyle.BTN_H, 32);
        dense.buttonBound("page:bodyparts_find", "Find", "normal", 222, dense.row(), 90, "input:bodypart_query");
        dense.back();
        GuiOpenPacket densePkt = dense.toPacket();
        checkMenuPacket(broken, "dense", densePkt, true);
        // Content-sized: a short page gets a small panel, the long one a tall panel (taller than
        // 1080p at GUI scale 4, so there the whole page scrolls).
        List<GuiOpenPacket> shortPkts = UltraScreenSpec.captureSends(() -> probeBuilder("skillcheck"));
        if (shortPkts.isEmpty()) {
            broken.add("skillcheck probe sent nothing");
        } else if (shortPkts.get(0).panelHeight() >= densePkt.panelHeight()
                || densePkt.panelHeight() <= UltraStyle.MENU_SMALL_H) {
            broken.add("menus must be sized to their content: short page " + shortPkts.get(0).panelHeight()
                    + " tall, dense page " + densePkt.panelHeight() + " (want short < dense, dense > "
                    + UltraStyle.MENU_SMALL_H + ")");
        }
        // Preview forms is staff-only (4.7.55): with no staff viewer the gate refuses.
        if (UltraCharacterScreens.staffMayPreviewForms(null)) {
            broken.add("Preview forms must be staff-only: the gate let a non-staff viewer in");
        }

        if (broken.isEmpty()) {
            LmLog.event("[{}] Ultra menu fit self-check OK", AdaptiveDifficultyMod.MOD_ID);
        } else {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] Ultra menu fit self-check FAILED: {}", AdaptiveDifficultyMod.MOD_ID, broken);
            throw new IllegalStateException("LegacyMechanics Ultra menu fit self-check failed: " + broken);
        }
    }

    /**
     * The centered-menu template on one packet: no fillScreen, centered with the standard margin,
     * width inside {@link UltraStyle#MENU_W}..{@link UltraStyle#MENU_MAX_W}, height equal to the
     * content plus the Close band, every control inside the panel above that band, nothing pinned,
     * the footer row last, and the model column whole on the smallest panel.
     */
    private static void checkMenuPacket(List<String> broken, String tag, GuiOpenPacket pkt, boolean footer) {
        JsonObject lay = JsonParser.parseString(pkt.layoutJson()).getAsJsonObject();
        for (String old : new String[] {"fillScreen", "designWidth", "designHeight"}) {
            if (lay.has(old)) {
                broken.add(tag + ": menu must not send " + old + " (menus are centered panels since 4.7.55)");
            }
        }
        if (!lay.has("center") || !lay.get("center").getAsBoolean()) {
            broken.add(tag + ": menu must set center true");
        }
        if (!lay.has("margin") || lay.get("margin").getAsInt() != UltraStyle.PANEL_MARGIN) {
            broken.add(tag + ": menu margin must be " + UltraStyle.PANEL_MARGIN);
        }
        int panelW = pkt.panelWidth();
        int panelH = pkt.panelHeight();
        if (!lay.has("panelWidth") || lay.get("panelWidth").getAsInt() != panelW
                || !lay.has("panelHeight") || lay.get("panelHeight").getAsInt() != panelH
                || !lay.has("width") || lay.get("width").getAsInt() != panelW
                || !lay.has("height") || lay.get("height").getAsInt() != panelH) {
            broken.add(tag + ": layoutJson panel size must match the packet " + panelW + "x" + panelH);
        }
        if (panelW < UltraStyle.MENU_W || panelW > UltraStyle.MENU_MAX_W) {
            broken.add(tag + ": menu width " + panelW + " is outside " + UltraStyle.MENU_W + ".." + UltraStyle.MENU_MAX_W);
        }
        if (!lay.has("scrollBody") || lay.get("scrollBody").getAsBoolean()) {
            broken.add(tag + ": scrollBody must be false (the whole page scrolls, not the body)");
        }
        if (pkt.layoutJson().length() > GuiOpenPacket.LAYOUT_JSON_MAX) {
            broken.add(tag + ": layoutJson " + pkt.layoutJson().length() + " chars is over the "
                    + GuiOpenPacket.LAYOUT_JSON_MAX + " cap; the layout would be dropped");
        }
        int scrollEnd = panelH - UltraStyle.MENU_CLOSE_BAND;
        int lowest = lay.has("bodyTop") && lay.has("bodyMaxHeight")
                ? lay.get("bodyTop").getAsInt() + lay.get("bodyMaxHeight").getAsInt()
                : 0;
        List<int[]> rects = new ArrayList<>();
        List<String> names = new ArrayList<>();
        int mainX = -1;
        int mainW = UltraStyle.BTN_W;
        int footerBottom = -1;
        for (String json : new String[] {pkt.buttonsJson(), pkt.inputsJson()}) {
            if (json == null || json.isBlank()) {
                continue;
            }
            for (JsonElement el : JsonParser.parseString(json).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                int x = o.get("x").getAsInt();
                int y = o.get("y").getAsInt();
                int w = o.get("w").getAsInt();
                int h = o.get("h").getAsInt();
                String name = o.has("label") ? UltraStyle.plain(o.get("label").getAsString()) : o.get("id").getAsString();
                if (o.has("footer") && o.get("footer").getAsBoolean()) {
                    broken.add(tag + ": '" + name + "' is pinned with footer:true; menus scroll as one page");
                }
                if (x < 0 || y < 0 || x + w > panelW || y + h > scrollEnd) {
                    broken.add(tag + ": '" + name + "' at " + x + "," + y + " " + w + "x" + h + " is outside the "
                            + panelW + "x" + scrollEnd + " page (panel less the Close band)");
                }
                if ("Main menu".equals(name)) {
                    mainX = x;
                    mainW = w;   // 4.7.81: the footer is as wide as the widened columns
                }
                if ("Main menu".equals(name) || name.startsWith("Back to")) {
                    footerBottom = Math.max(footerBottom, y + h);
                }
                if (o.has("label") && w < UltraStyle.BTN_MIN_W) {
                    broken.add(tag + ": '" + name + "' is " + w + "px wide, under the " + UltraStyle.BTN_MIN_W + "px minimum");
                }
                lowest = Math.max(lowest, y + h);
                rects.add(new int[] {x, y, w, h});
                names.add(name);
            }
        }
        if (lay.has("playerModel")) {
            JsonObject pm = lay.getAsJsonObject("playerModel");
            int x = pm.get("x").getAsInt();
            int y = pm.get("y").getAsInt();
            int w = pm.get("width").getAsInt();
            int h = pm.get("height").getAsInt();
            if (x < 0 || y < 0 || x + w > panelW - UltraStyle.MENU_EDGE || y + h > UltraStyle.MENU_MODEL_BOTTOM) {
                broken.add(tag + ": model preview " + x + "," + y + " " + w + "x" + h + " must sit inside the panel and end by "
                        + UltraStyle.MENU_MODEL_BOTTOM + " (the model stays put while the page scrolls)");
            }
            lowest = Math.max(lowest, y + h);
            rects.add(new int[] {x, y, w, h});
            names.add("model preview");
        }
        if (lay.has("playerModel") && panelH > UltraStyle.MENU_SMALL_H) {
            // The page may scroll at GUI scale 4 while the model stays put: only the footer row
            // (below the model column at any scroll) may sit in the model's columns.
            int modelX = lay.getAsJsonObject("playerModel").get("x").getAsInt();
            for (int k = 0; k < rects.size(); k++) {
                int[] r = rects.get(k);
                String n = names.get(k);
                boolean footerRow = "Main menu".equals(n) || n.startsWith("Back to");
                if (!"model preview".equals(n) && !footerRow && r[1] >= UltraStyle.MENU_TAB_Y + UltraStyle.MENU_BTN_H
                        && r[0] + r[2] > modelX) {
                    broken.add(tag + ": '" + n + "' is in the model column of a page that scrolls; it would pass behind the model");
                }
            }
        }
        int want = Math.min(UltraScreenSpec.MENU_MAX_REQUEST_H,
                lowest + UltraStyle.MENU_END_PAD + UltraStyle.MENU_CLOSE_BAND);
        if (panelH != want) {
            broken.add(tag + ": panel height " + panelH + " is not sized to its content (want " + want + ")");
        }
        for (int a = 0; a < rects.size(); a++) {
            for (int b = a + 1; b < rects.size(); b++) {
                int[] p = rects.get(a);
                int[] q = rects.get(b);
                if (p[0] < q[0] + q[2] && q[0] < p[0] + p[2] && p[1] < q[1] + q[3] && q[1] < p[1] + p[3]) {
                    broken.add(tag + ": '" + names.get(a) + "' overlaps '" + names.get(b) + "'");
                }
            }
        }
        if (footer && footerBottom >= 0 && footerBottom != lowest) {
            broken.add(tag + ": the footer row must follow the content (ends at " + footerBottom + ", content at " + lowest + ")");
        }
        if (footer && mainX >= 0 && mainX + mainW != panelW - UltraStyle.MENU_EDGE) {
            broken.add(tag + ": Main menu must sit on the right content edge, x=" + mainX);
        }
    }

    /**
     * The scrolling body ({@code bodyTop} + {@code bodyMaxHeight}) ends above the first body button. 4.8.2: pinned to
     * the native panel, which reads the same layout keys ({@code NativeMenuScreen}: bodyTop, bodyMaxHeight,
     * scrollBody); this was a KaiPath body-box rule before the bridge went.
     */
    public static void verifyBodyCap() {
        List<String> broken = new ArrayList<>();
        checkBodyCap(
                broken,
                "rival-high-buttons",
                UltraScreenSpec.of("rival")
                        .title("Rivals")
                        .page("actions")
                        .activeTab("actions")
                        .tabs("home|Home", "actions|My rivals", "challenge|Challenge")
                        .line("Your rivals.")
                        .line("Pending invites: 1")
                        .setRow(UltraStyle.CONTENT_ROW_TABS + 70)
                        .button("page:pick_rival", "Pick player", "normal")
                        .toPacket(),
                false);
        checkBodyCap(
                broken,
                "progression-absolute-row",
                UltraScreenSpec.of("progression")
                        .title("Progression")
                        .page("boosts")
                        .activeTab("boosts")
                        .tabs("home|Home", "boosts|Boosts", "coins|Coins")
                        .line("Global TP boost: OFF")
                        .line("Presets start a boost")
                        .setRow(100)
                        .button("do:boost:end", "End this boost", "danger")
                        .toPacket(),
                false);
        UltraScreenSpec counted =
                UltraScreenSpec.of("spar")
                        .title("Spar")
                        .page("main")
                        .activeTab("home")
                        .tabs("home|Home", "dojo|Dojo")
                        .line("Hall of Infamy, your stats, and weights.");
        int before = counted.row();
        counted.buttonsAfterLines();
        if (counted.row() < before + 80) {
            broken.add(
                    "buttonsAfterLines row="
                            + counted.row()
                            + " expected at least "
                            + (before + 80));
        }
        checkBodyCap(
                broken,
                "buttons-after-lines",
                counted.button("page:stats", "Your stats", "normal").toPacket(),
                false);

        UltraScreenSpec packed =
                UltraScreenSpec.of("difficulty")
                        .title("Difficulty")
                        .page("main")
                        .activeTab("home")
                        .tabs("home|Home", "tiers|Tiers");
        for (int i = 0; i < 20; i++) {
            packed.line("Body line " + i + " stays in the scroll region.");
        }
        packed.setRow(UltraStyle.CONTENT_ROW_TABS + 70);
        for (int i = 0; i < 10; i++) {
            packed.button("page:pack" + i, "Row " + i, "normal").rowGap();
        }
        GuiOpenPacket packedPacket = packed.toPacket();
        checkBodyCap(broken, "packed-buttons-scroll", packedPacket, true);
        JsonObject packedLayout =
                JsonParser.parseString(packedPacket.layoutJson()).getAsJsonObject();
        int packedBody = packedLayout.get("bodyMaxHeight").getAsInt();
        if (packedBody >= UltraStyle.BODY_MIN_H) {
            broken.add(
                    "packed-buttons-scroll: bodyMaxHeight="
                            + packedBody
                            + " still floored at the minimum body height");
        }
        checkBodyWrap(broken);
        checkConfigFullscreen(broken);
        checkBoostsScreens(broken);
        checkMasteryWallet(broken);
        checkBoostStartReplies(broken);
        checkPrestigeFollowsOverhaul(broken);
        com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeCharacter.selfTest(broken);
        // 4.8.2: UltraClientFeatures (KaiPath feature advertisement) is gone; LmNativeSelfTest pins the native hello.
        com.dbzlegacy.adaptivedifficulty.character.SaiyanTailWipeHelper.selfTest(broken);
        UltraCharacterScreens.selfTest(broken);
        UltraDifficultyScreens.selfTest(broken);
        UltraPrestigeScreens.exchangeSelfTest(broken);
        // 4.7.71: the page registry (titles, parents, chains to the main menu, search) and the page history.
        for (String problem : PageRegistry.problems()) {
            broken.add("page-registry: " + problem);
        }
        String nav = NavHistory.selfTest();
        if (!"OK".equals(nav)) {
            broken.add("nav-history: " + nav);
        }
        // 4.8.6 (Part F): a board refresh draws only over the same page.
        for (String problem : BoardRefresh.selfTest()) {
            broken.add("board-refresh: " + problem);
        }
        // 4.7.72: the native HUD wire and the bar/HUD text rule.
        for (String problem : LmHud.selfTest()) {
            broken.add("native-hud: " + problem);
        }
        // 4.8.9 (C): the starter kit fires once per account across character slots.
        for (String problem : com.dbzlegacy.adaptivedifficulty.progression.shop.StarterKitSlots.selfTest()) {
            broken.add("starter-kit-slots: " + problem);
        }

        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Ultra body cap self-check OK", AdaptiveDifficultyMod.MOD_ID);
        } else {
            AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] Ultra body cap self-check FAILED: {}", AdaptiveDifficultyMod.MOD_ID, broken);
            throw new IllegalStateException(
                    "LegacyMechanics Ultra body cap self-check failed: " + broken);
        }
    }

    /**
     * Config editor requests a panel larger than the GUI (so the client clamps the chrome to the
     * window) and lays controls out in its design box (426x240 today, read from
     * {@code UltraConfigScreens}) — the grid the widget coordinates use. The LM client's
     * {@code fillScreen} box ({@code NativeMenuFit}, 4.8.2: the only renderer) scales
     * {@code window / design}, as KaiPath 1.3.31 scaled {@code panel / design}, so a design box
     * equal to the panel request would render the 426-grid widgets tiny in the top-left. A stack
     * of rows must not grow the request toward the compact menu cap.
     */
    /**
     * Boosts tab: the selector shows both status lines and opens each control view; each view
     * has its own status line, the five presets, End, and a way back to the selector. The TP
     * view drives do:boost, the mastery view do:masteryboost, never the other one.
     */
    private static void checkBoostsScreens(List<String> broken) {
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("boost", "Global TP boost: probe-tp");
        ph.put("mastery_boost", "Global mastery boost: probe-mastery");
        GuiOpenPacket sel = UltraProgressionScreens.boostsSelectorSpec(ph).toPacket();
        String selErr = validatePacket(sel, "progression");
        if (selErr != null) {
            broken.add("boosts selector: " + selErr);
        } else {
            if (!sel.linesJson().contains("probe-tp") || !sel.linesJson().contains("probe-mastery")) {
                broken.add("boosts selector: both status lines expected");
            }
            Map<String, String> ids = buttonIds(sel);
            for (String want : List.of("page:" + UltraProgressionScreens.PAGE_TP_BOOST,
                    "page:" + UltraProgressionScreens.PAGE_MASTERY_BOOST, "nav:hub")) {
                if (!ids.containsKey(want)) {
                    broken.add("boosts selector: missing button " + want);
                }
            }
            // 4.7.71: Boosts is a tab, so Back goes to the Progression Home with Main menu beside it.
            if (!"Main menu".equals(ids.get("nav:hub")) || !"Back to Progression".equals(ids.get("nav:home"))) {
                broken.add("boosts selector: footer should read Back to Progression + Main menu, got " + ids);
            }
        }
        for (boolean mastery : new boolean[] {false, true}) {
            String tag = mastery ? "mastery boost view" : "TP boost view";
            String own = mastery ? "do:masteryboost:" : "do:boost:";
            String other = mastery ? "do:boost:" : "do:masteryboost:";
            GuiOpenPacket view = UltraProgressionScreens.boostControlSpec(ph, mastery).toPacket();
            String err = validatePacket(view, "progression");
            if (err != null) {
                broken.add(tag + ": " + err);
                continue;
            }
            String lines = view.linesJson();
            if (!lines.contains(mastery ? "probe-mastery" : "probe-tp")
                    || lines.contains(mastery ? "probe-tp" : "probe-mastery")) {
                broken.add(tag + ": expected only its own status line");
            }
            Map<String, String> ids = buttonIds(view);
            for (String arg : List.of("1.25:30", "1.5:30", "2:30", "2:60", "3:30", "end")) {
                if (!ids.containsKey(own + arg)) {
                    broken.add(tag + ": missing button " + own + arg);
                }
            }
            for (String id : ids.keySet()) {
                if (id.startsWith(other)) {
                    broken.add(tag + ": drives the other boost via " + id);
                }
            }
            if (!"Back to Boosts".equals(ids.get("page:boosts"))) {
                broken.add(tag + ": expected a Back to Boosts button, got " + ids.get("page:boosts"));
            }
        }
    }

    /**
     * Mastery wallet: balance display, the buy confirm page (the pack button only opens it), cap
     * math and the whole-point limit, and the picker for a known unlock state (a line with nothing
     * unlocked is hidden; lines follow the radial order; an empty state points at the next step).
     */
    private static void checkMasteryWallet(List<String> broken) {
        GuiOpenPacket wallet = UltraPrestigeScreens.walletSpec(37, 4, true).toPacket();
        String err = validatePacket(wallet, "prestige");
        if (err != null) {
            broken.add("mastery wallet: " + err);
        } else {
            if (!wallet.linesJson().contains("37")) {
                broken.add("mastery wallet: balance 37 not shown");
            }
            Map<String, String> ids = buttonIds(wallet);
            for (int favor : MasteryWallet.FAVOR_PACKS) {
                String label = ids.get("page:ask:mastery_buy:" + favor);
                String want = (favor * 10) + " points - " + favor + " favor";
                if (!want.equals(label)) {
                    broken.add("mastery wallet: pack " + favor + " reads '" + label + "', want '" + want + "'");
                }
            }
            if (!ids.containsKey("page:mastery_lines") || !"Back to Shop".equals(ids.get("page:shop"))) {
                broken.add("mastery wallet: expected Apply points and Back to Shop");
            }
        }
        String prompt = MasteryWallet.buyPrompt(2);
        if (!prompt.contains("20 mastery points") || !prompt.contains("2 favor") || !prompt.contains("not refunded")) {
            broken.add("mastery wallet: buy prompt missing cost, points, or no-refund: " + prompt);
        }
        for (String id : buttonIds(wallet).keySet()) {
            if (id.startsWith("do:")) {
                broken.add("mastery wallet: " + id + " spends on the first tap; it must open a confirm page");
            }
        }
        GuiOpenPacket buyAsk = UltraPrestigeScreens.masteryBuyAskSpec(2, 37, 4, true, true).toPacket();
        String buyErr = validatePacket(buyAsk, "prestige");
        Map<String, String> buyIds = buttonIds(buyAsk);
        if (buyErr != null || !buyIds.containsKey("do:mastery_buy:2")
                || !"Back to Mastery wallet".equals(buyIds.get("page:mastery_wallet"))
                || !shownLines(buyAsk).contains("20 mastery points") || !shownLines(buyAsk).contains("37 -> 57")) {
            broken.add("mastery wallet: buy confirm page should show cost, points, balances, Confirm and Back"
                    + (buyErr == null ? "" : " (" + buyErr + ")") + ", got " + buyIds);
        }
        if (buttonIds(UltraPrestigeScreens.masteryBuyAskSpec(5, 37, 4, true, true).toPacket()).containsKey("do:mastery_buy:5")) {
            broken.add("mastery wallet: buy confirm offers Confirm without enough favor");
        }
        int[][] cap = {{0, 500, 10}, {450, 500, 1}, {451, 500, 0}, {480, 500, 0}, {500, 500, 0},
                {520, 500, 0}, {101, 500, 7}, {0, 100, 2}};
        for (int[] c : cap) {
            int got = MasteryWallet.maxPointsFor(c[0], c[1]);
            if (got != c[2]) {
                broken.add("mastery wallet: maxPointsFor(" + c[0] + ", " + c[1] + ") = " + got + ", want " + c[2]);
            }
        }
        if (MasteryWallet.applicable(0, 500, 3) != 3 || MasteryWallet.applicable(450, 500, 9) != 1
                || MasteryWallet.applicable(0, 500, 0) != 0 || MasteryWallet.resulting(450, 1, 500) != 500.0
                || MasteryWallet.resulting(120, 3, 500) != 270.0) {
            broken.add("mastery wallet: applicable / resulting math is off");
        }

        // Known unlock state: SSJ and SSJ 2 unlocked, Mutant line has nothing, Oozaru and Kaioken x2 unlocked.
        List<MasteryWallet.Line> raw = List.of(
                new MasteryWallet.Line("kaioken", "Kaioken", true, "",
                        List.of(new MasteryWallet.Form("x2", "x2", 0, 100))),
                new MasteryWallet.Line("legendaryforms", "Mutant", false, "legendaryforms", List.of()),
                new MasteryWallet.Line("supersaiyan", "Super Saiyan", false, "superforms",
                        List.of(new MasteryWallet.Form("supersaiyan2", "SSJ 2", 500, 500))),
                new MasteryWallet.Line("oozaru", "Oozaru", false, "oozaru",
                        List.of(new MasteryWallet.Form("oozaru", "Oozaru", 10, 100))),
                new MasteryWallet.Line("ssgrades", "SS Grades", false, "superforms",
                        List.of(new MasteryWallet.Form("supersaiyan", "SSJ", 420, 500))));
        List<MasteryWallet.Line> lines = MasteryWallet.ordered(raw);
        List<String> order = new ArrayList<>();
        for (MasteryWallet.Line l : lines) {
            order.add(l.token());
        }
        if (!order.equals(List.of("n:ssgrades", "n:supersaiyan", "n:oozaru", "s:kaioken"))) {
            broken.add("mastery wallet: picker lines " + order + ", want superforms, more forms, then stacks; Mutant hidden");
        }
        GuiOpenPacket picker = UltraPrestigeScreens.linesSpec(lines, 5, 0).toPacket();
        Map<String, String> pickIds = buttonIds(picker);
        for (String t : order) {
            if (!pickIds.containsKey("page:mw_line:" + t)) {
                broken.add("mastery wallet: picker missing line " + t);
            }
        }
        if (pickIds.containsKey("page:mw_line:n:legendaryforms")) {
            broken.add("mastery wallet: picker shows a line with nothing unlocked");
        }
        GuiOpenPacket empty = UltraPrestigeScreens.linesSpec(List.of(), 5, 0).toPacket();
        // Body lines wrap, so match phrases short enough to stay on one line.
        if (!empty.linesJson().contains("no unlocked forms") || !empty.linesJson().contains("Unlock your first form")) {
            broken.add("mastery wallet: empty picker should say there are no unlocked forms and what to do");
        }
        MasteryWallet.Line ss = lines.get(0);
        GuiOpenPacket formPkt = UltraPrestigeScreens.formSpec(ss, ss.forms.get(0), 5, 0).toPacket();
        Map<String, String> formIds = buttonIds(formPkt);
        if (!formIds.containsKey("page:ask:mastery_apply:n:ssgrades:supersaiyan:1")
                || formIds.containsKey("page:ask:mastery_apply:n:ssgrades:supersaiyan:5")) {
            broken.add("mastery wallet: 420/500 should offer exactly 1 point, got " + formIds.keySet());
        }
        if (!formPkt.linesJson().contains("420 / 500") || !formPkt.linesJson().contains("80")) {
            broken.add("mastery wallet: form page should show current mastery and room to cap");
        }
        MasteryWallet.Line capped = lines.get(1);
        for (String id : buttonIds(UltraPrestigeScreens.formSpec(capped, capped.forms.get(0), 5, 0).toPacket()).keySet()) {
            if (id.startsWith("page:ask:mastery_apply:") || id.startsWith("do:")) {
                broken.add("mastery wallet: a capped form offers " + id);
            }
        }
        if (pickIds.containsKey("page:mastery_lines:1") || picker.linesJson().contains("Page ")) {
            broken.add("mastery wallet: a one-page line list should have no Prev / Next and no page label");
        }
        checkMasteryWalletPaging(broken);
        String applyAsk = MasteryWallet.applyPrompt(1, ss.label, ss.forms.get(0));
        if (!applyAsk.contains("SSJ (SS Grades)") || !applyAsk.contains("420 to 470")
                || !applyAsk.contains("not refunded")) {
            broken.add("mastery wallet: apply prompt missing form, result, or no-refund: " + applyAsk);
        }
        Map<String, String> applyIds = buttonIds(UltraPrestigeScreens.masteryApplyAskSpec(ss, ss.forms.get(0), 1, 5, true).toPacket());
        if (!applyIds.containsKey("do:mastery_apply:n:ssgrades:supersaiyan:1")
                || !"Back to Form mastery".equals(applyIds.get("page:mw_form:n:ssgrades:supersaiyan"))) {
            broken.add("mastery wallet: apply confirm page should Confirm and go Back to the form, got " + applyIds);
        }
        checkGodKiWallet(broken, lines);
        checkPrestigeExchangeAsk(broken);
    }

    /**
     * God Ki Mastery (4.7.21): always the first wallet line, 100 mastery per point, one level = 10
     * points = 1,000 mastery, 10 levels (4.7.34; 5 before), and its Level up runs through a confirm page. Since 4.7.29 it
     * feeds the godki stack form (token k:godki), Divine Ki Mastery (k:divineki) follows it when open,
     * and real godkienhancement / godki lines are dropped.
     */
    private static void checkGodKiWallet(List<String> broken, List<MasteryWallet.Line> lines) {
        MasteryWallet.Line gk = MasteryWallet.godKiLine(0, 10, 1000);
        MasteryWallet.Form form = gk.forms.get(0);
        if (!gk.godKi || form.rate != 100 || form.cap != 10000.0 || form.maxPoints() != 100
                || MasteryWallet.godKiMaxLevel(form) != 10 || MasteryWallet.godKiLevel(form) != 0
                || MasteryWallet.godKiLevel(MasteryWallet.godKiLine(3, 10, 1000).forms.get(0)) != 3) {
            broken.add("god ki wallet: want 100 mastery a point, 10 levels of 1,000; got rate " + form.rate
                    + ", cap " + form.cap);
        }
        List<MasteryWallet.Line> withReal = new ArrayList<>(lines);
        withReal.add(new MasteryWallet.Line("godkienhancement", "God Ki", true, "",
                List.of(new MasteryWallet.Form("enhancewithgodki", "God Ki", 0, 100))));
        withReal.add(new MasteryWallet.Line("godki", "Godki", true, "",
                List.of(new MasteryWallet.Form("godki", "Godki", 0, 5000))));
        MasteryWallet.Line dk = MasteryWallet.kiLine(KiMasteryTrack.DIVINE_KI, 0, 10, 1000);
        List<MasteryWallet.Line> all = MasteryWallet.withGodKi(withReal, List.of(gk, dk));
        long realLines = all.stream().filter(l -> !l.godKi
                && ("godkienhancement".equals(l.group) || "godki".equals(l.group))).count();
        if (!all.get(0).godKi || all.get(0).track != KiMasteryTrack.GOD_KI || all.get(1).track != KiMasteryTrack.DIVINE_KI
                || realLines != 0 || all.size() != lines.size() + 2
                || !"k:godki".equals(gk.token()) || !"k:divineki".equals(dk.token())
                || !"godki".equals(gk.group) || !"godki".equals(form.name) || !"divineki".equals(dk.forms.get(0).name)) {
            broken.add("god ki wallet: God Ki then Divine Ki Mastery should lead, feed godki:godki / godki:divineki,"
                    + " and real godkienhancement / godki lines should be dropped");
        }
        Map<String, String> pick = buttonIds(UltraPrestigeScreens.linesSpec(all, 0, 0).toPacket());
        if (!"God Ki Level 0/10".equals(pick.get("page:mw_form:k:godki:godki"))
                || !"Divine Ki Level 0/10".equals(pick.get("page:mw_form:k:divineki:divineki"))) {
            broken.add("god ki wallet: line list should open God Ki / Divine Ki Level 0/10 directly, got " + pick);
        }
        GuiOpenPacket dpage = UltraPrestigeScreens.formSpec(dk, dk.forms.get(0), 37, 0).toPacket();
        if (validatePacket(dpage, "prestige") != null
                || !buttonIds(dpage).containsKey("page:ask:mastery_apply:k:divineki:divineki:10")
                || !shownLines(dpage).contains("Divine Ki Mastery") || shownLines(dpage).contains("God forms")) {
            broken.add("god ki wallet: Divine Ki page should show its own level and a 10-point Level up, got "
                    + buttonIds(dpage));
        }
        GuiOpenPacket page = UltraPrestigeScreens.formSpec(gk, form, 37, 0).toPacket();
        String err = validatePacket(page, "prestige");
        Map<String, String> ids = buttonIds(page);
        if (err != null || !ids.containsKey("page:ask:mastery_apply:k:godki:godki:10")
                || !shownLines(page).contains("Level 0/10")) {
            broken.add("god ki wallet: form page should show Level 0/10 and a 10-point Level up"
                    + (err == null ? "" : " (" + err + ")") + ", got " + ids);
        }
        GuiOpenPacket ask = UltraPrestigeScreens.masteryApplyAskSpec(gk, form, 10, 37, true).toPacket();
        Map<String, String> askIds = buttonIds(ask);
        if (validatePacket(ask, "prestige") != null
                || !askIds.containsKey("do:mastery_apply:k:godki:godki:10")
                || !shownLines(ask).contains("Level 0 -> 1 of 10") || !shownLines(ask).contains("0 -> 1,000")
                || !shownLines(ask).contains("37 -> 27")) {
            broken.add("god ki wallet: level confirm should show the level, mastery, points and Confirm, got " + askIds);
        }
        MasteryWallet.Line top = MasteryWallet.godKiLine(10, 10, 1000);
        for (Object[] c : new Object[][] {{gk, 5, 37}, {gk, 10, 9}, {top, 10, 37}}) {
            MasteryWallet.Line l = (MasteryWallet.Line) c[0];
            if (buttonIds(UltraPrestigeScreens.masteryApplyAskSpec(l, l.forms.get(0), (int) c[1], (int) c[2], true)
                    .toPacket()).keySet().stream().anyMatch(id -> id.startsWith("do:"))) {
                broken.add("god ki wallet: confirm should not offer Confirm for " + c[1] + " points with " + c[2]
                        + " held at level " + MasteryWallet.godKiLevel(l.forms.get(0)));
            }
        }
    }

    /** Exchange confirm: prestiges in, favor out, Confirm only when enough are held. */
    private static void checkPrestigeExchangeAsk(List<String> broken) {
        GuiOpenPacket ask = UltraPrestigeScreens.turnInAskSpec(3, 5, 10, 4, true).toPacket();
        String err = validatePacket(ask, "prestige");
        Map<String, String> ids = buttonIds(ask);
        if (err != null || !"Trade 3 for 4 favor".equals(ids.get("do:turnin:3"))
                || !"Back to Trade".equals(ids.get("page:exchange"))
                || !shownLines(ask).contains("3 prestiges") || !shownLines(ask).contains("10 -> 14")) {
            broken.add("prestige exchange: confirm page should show prestiges in, favor out, Confirm and Back"
                    + (err == null ? "" : " (" + err + ")") + ", got " + ids);
        }
        if (buttonIds(UltraPrestigeScreens.turnInAskSpec(3, 1, 10, 4, true).toPacket()).containsKey("do:turnin:3")) {
            broken.add("prestige exchange: confirm offers Confirm while holding fewer prestiges than the pack");
        }
        if (!"exchange".equals(UltraPrestigeScreens.askReturn("ask:turnin:3"))
                || !"mw_form:s:godkienhancement:enhancewithgodki".equals(
                        UltraPrestigeScreens.askReturn("ask:mastery_apply:s:godkienhancement:enhancewithgodki:10"))
                || !"perk:aura".equals(UltraPrestigeScreens.askReturn("ask:custom_buy:aura"))
                || UltraPrestigeScreens.askReturn("exchange") != null) {
            broken.add("prestige confirm pages: Confirm should land back on the page the spend button sat on");
        }
    }

    /** Body text as shown: the packet JSON escapes the greater-than sign as a unicode escape. */
    private static String shownLines(GuiOpenPacket pkt) {
        return pkt.linesJson().replace("\\" + "u003e", ">");
    }

    /**
     * Wallet pickers page at 8: 11 lines and an 11-form line split 8 + 3 with nothing repeated or
     * dropped, Prev / Next only past one page, a page past the end clamps to the last page, and
     * the form view's Back returns to the line page it was opened from.
     */
    private static void checkMasteryWalletPaging(List<String> broken) {
        int per = UltraPrestigeScreens.MASTERY_PICKS_PER_PAGE;
        if (per != 8) {
            broken.add("mastery wallet paging: page size " + per + ", want 8");
        }
        List<MasteryWallet.Line> many = new ArrayList<>();
        List<MasteryWallet.Form> bigForms = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            String id = String.format(Locale.ROOT, "g%02d", i);
            many.add(new MasteryWallet.Line(id, "Line " + id, false, "superforms",
                    List.of(new MasteryWallet.Form("f", "Form", 0, 500))));
            bigForms.add(new MasteryWallet.Form(String.format(Locale.ROOT, "f%02d", i), "Form " + i, 0, 500));
        }
        MasteryWallet.Line big = new MasteryWallet.Line("big", "Big", false, "superforms", bigForms);
        List<String> wantLines = new ArrayList<>();
        for (MasteryWallet.Line l : MasteryWallet.ordered(many)) {
            wantLines.add("page:mw_line:" + l.token());
        }
        List<String> wantForms = new ArrayList<>();
        for (MasteryWallet.Form f : bigForms) {
            wantForms.add("n:big:" + f.name);
        }
        List<String> seenLines = new ArrayList<>();
        List<String> seenForms = new ArrayList<>();
        for (int pg = 0; pg < 2; pg++) {
            Map<String, String> li = buttonIds(UltraPrestigeScreens.linesSpec(MasteryWallet.ordered(many), 5, pg).toPacket());
            Map<String, String> fi = buttonIds(UltraPrestigeScreens.lineSpec(big, 5, pg).toPacket());
            List<String> lp = new ArrayList<>();
            for (String id : li.keySet()) {
                if (id.startsWith("page:mw_line:")) {
                    lp.add(id);
                }
            }
            List<String> fp = new ArrayList<>();
            for (String id : fi.keySet()) {
                if (id.startsWith("page:mw_form:")) {
                    String rest = id.substring("page:mw_form:".length());
                    fp.add(UltraPickHelper.pageBase(rest));
                    if (UltraPickHelper.pageIndex(rest) != pg) {
                        broken.add("mastery wallet paging: form button " + id + " should carry line page " + pg);
                    }
                }
            }
            int want = pg == 0 ? 8 : 3;
            if (lp.size() != want || fp.size() != want) {
                broken.add("mastery wallet paging: page " + pg + " shows " + lp.size() + " lines / " + fp.size()
                        + " forms, want " + want);
            }
            seenLines.addAll(lp);
            seenForms.addAll(fp);
            boolean prev = li.containsKey("page:mastery_lines") && "Prev".equals(li.get("page:mastery_lines"));
            boolean next = li.containsKey("page:mastery_lines:1");
            boolean fPrev = "Prev".equals(fi.get("page:mw_line:n:big"));
            boolean fNext = fi.containsKey("page:mw_line:n:big:1");
            if (prev != (pg == 1) || next != (pg == 0) || fPrev != (pg == 1) || fNext != (pg == 0)) {
                broken.add("mastery wallet paging: page " + pg + " Prev/Next wrong (lines " + prev + "/" + next
                        + ", forms " + fPrev + "/" + fNext + ")");
            }
        }
        if (!seenLines.equals(wantLines) || !seenForms.equals(wantForms)) {
            broken.add("mastery wallet paging: pages repeat or drop items: lines " + seenLines + ", forms " + seenForms);
        }
        GuiOpenPacket past = UltraPrestigeScreens.linesSpec(MasteryWallet.ordered(many), 5, 99).toPacket();
        GuiOpenPacket last = UltraPrestigeScreens.linesSpec(MasteryWallet.ordered(many), 5, 1).toPacket();
        if (!buttonIds(past).equals(buttonIds(last)) || !past.linesJson().contains("Page 2 of 2")) {
            broken.add("mastery wallet paging: page 99 should clamp to the last page (Page 2 of 2)");
        }
        GuiOpenPacket formPastEnd = UltraPrestigeScreens.lineSpec(big, 5, 99).toPacket();
        if (!buttonIds(formPastEnd).equals(buttonIds(UltraPrestigeScreens.lineSpec(big, 5, 1).toPacket()))) {
            broken.add("mastery wallet paging: a form page past the end should clamp to the last page");
        }
        Map<String, String> fv = buttonIds(UltraPrestigeScreens.formSpec(big, bigForms.get(9), 5, 1).toPacket());
        if (!"Back to Mastery line".equals(fv.get("page:mw_line:n:big:1"))) {
            broken.add("mastery wallet paging: form view Back should return to page:mw_line:n:big:1, got " + fv);
        }
    }

    /**
     * The prestige requirement is Overhaul's level cap, read through the bridge (4.7.2). Since
     * dmzrevamp 2.2.4 (4.7.14) that is one flat cap, {@code PrestigeSystem.configuredLevelMaximum()}
     * (150k as LM pins it); there is no per-prestige ladder. Without dmzrevamp the cap is 100k. The
     * most prestiges held is LM's 20. The dmzrevamp side is checked at server start
     * ({@link #checkOverhaulFlatCapAndCount}), with warnings only.
     */
    private static void checkPrestigeFollowsOverhaul(List<String> broken) {
        boolean revamp = false;
        try {
            revamp = net.minecraftforge.fml.ModList.get().isLoaded("dmzrevamp");
        } catch (Throwable ignored) {
        }
        int noData = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.overhaulLevelCap();
        if (!revamp && noData != com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.OVERHAUL_LEVEL_CAP) {
            broken.add("without dmzrevamp the cap should fall back to 100k, got " + noData);
        }
        // 4.7.15: the requirement follows held prestige (the cap stays flat): 50k at 0 held, +15k per
        // held, 150k from 7 held, never above the cap. LM's menu and Overhaul's button share it.
        int[] ladder = {50_000, 65_000, 80_000, 95_000, 110_000, 125_000, 140_000, 150_000, 150_000, 150_000, 150_000,
                150_000, 150_000, 150_000, 150_000, 150_000, 150_000, 150_000, 150_000, 150_000};
        for (int held = 0; held < ladder.length; held++) {
            int want = Math.min(ladder[held], noData);
            int got = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.prestigeRequirement(held);
            if (got != want) {
                broken.add("prestige need at " + held + " held should be " + want + ", got " + got);
            }
            boolean below = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.blocksOverhaulPrestige(held, want - 1);
            boolean at = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.blocksOverhaulPrestige(held, want);
            if (!below || at) {
                broken.add("Overhaul's prestige at " + held + " held should need level " + want
                        + " (below blocked: " + below + ", at it blocked: " + at + ")");
            }
        }
        if (!com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.blocksOverhaulPrestige(20, 150_000)) {
            broken.add("Overhaul's prestige should be blocked at 20 held");
        }
        int need = com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.requiredLevel(null);
        if (need != Math.min(50_000, noData)) {
            broken.add("prestige need with nothing held should be 50,000, got " + need);
        }
        if (!com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.meetsRequirement(need, need)
                || com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.meetsRequirement(need - 1, need)) {
            broken.add("prestige gate should be level at or above the need");
        }
        int maxHeld = com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.maxHeld();
        int revampMax = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.configuredMaxPrestigeCount();
        if (maxHeld != revampMax) {
            broken.add("most prestiges held should be LM's cap " + revampMax + ", got " + maxHeld);
        }
        if (maxHeld != com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulPrestigeIntegration.OVERHAUL_MAX_PRESTIGE) {
            broken.add("the most prestiges held should be "
                    + com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulPrestigeIntegration.OVERHAUL_MAX_PRESTIGE
                    + ", got " + maxHeld);
        }
        if (com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.clampHeld(15, 10) != 10
                || com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.clampHeld(15, 20) != 15
                || com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.clampHeld(-2, 10) != 0) {
            broken.add("held clamp should follow the given maximum (15 held: 10 under max 10, 15 under max 20)");
        }
        for (String gone : new String[] {"followingRequirement", "requiredLevelForHeld", "earlyCompletedNeed",
                "reconcileNeedFloor"}) {
            for (java.lang.reflect.Method m
                    : com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeSystem.class.getDeclaredMethods()) {
                if (m.getName().equals(gone)) {
                    broken.add("PrestigeSystem." + gone + " should be gone (the need is the Overhaul cap)");
                }
            }
        }
        for (java.lang.reflect.Method m
                : com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigePointsSystem.class.getDeclaredMethods()) {
            if (m.getName().toLowerCase(Locale.ROOT).contains("breakthrough") || m.getName().equals("effectiveMaxLevel")) {
                broken.add("PrestigePointsSystem." + m.getName() + " should be gone (no breakthroughs)");
            }
        }
    }

    /**
     * dmzrevamp present: Overhaul's flat cap matches LM's, LM's hooks hold Overhaul's prestige count
     * at 20 (setCount clamp, canPrestigeAuthoritative says no at 20), and the level cap follows held
     * prestige (4.7.16: 50k at 0 held, 65k at 1, also in Overhaul's {@code maxAssignableTotal}). Run at server start, once
     * dmzrevamp's config is loaded ({@code DmzRevampConfigBridge}). Warnings only, never a failed boot.
     */
    public static void checkOverhaulFlatCapAndCount() {
        int lmCap = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.overhaulLevelCap();
        int max = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulPrestigeIntegration.OVERHAUL_MAX_PRESTIGE;
        try {
            Class<?> ps = Class.forName("com.dmzrevamp.revamp.prestige.PrestigeSystem");
            int overhaulCap = ((Number) ps.getMethod("configuredLevelMaximum").invoke(null)).intValue();
            if (overhaulCap != lmCap) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] level cap: LM reads {}, Overhaul's configuredLevelMaximum is {}",
                        AdaptiveDifficultyMod.MOD_ID, lmCap, overhaulCap);
            }
            com.dragonminez.common.stats.StatsData sd = new com.dragonminez.common.stats.StatsData(null);
            ps.getMethod("setCount", com.dragonminez.common.stats.StatsData.class, int.class).invoke(null, sd, max + 5);
            int count = ((Number) ps.getMethod("count", com.dragonminez.common.stats.StatsData.class).invoke(null, sd)).intValue();
            boolean allowed = (Boolean) ps.getMethod("canPrestigeAuthoritative", com.dragonminez.common.stats.StatsData.class)
                    .invoke(null, sd);
            if (count != max || allowed) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] prestige cap {} not enforced on Overhaul: setCount({}) gave {}, "
                                + "canPrestigeAuthoritative at the cap gave {} (DmzRevampPrestigeCapMixin did not apply?)",
                        AdaptiveDifficultyMod.MOD_ID, max, max + 5, count, allowed);
                return;
            }
            // Overhaul's button with its own quest done but below the need for 0 held: LM must say no.
            com.dragonminez.common.stats.StatsData low = new com.dragonminez.common.stats.StatsData(null);
            ps.getMethod("setCount", com.dragonminez.common.stats.StatsData.class, int.class).invoke(null, low, 0);
            low.getPlayerQuestData().completeQuest("prestige_saga:3");
            int level = low.getLevel();
            boolean lowAllowed = (Boolean) ps.getMethod("canPrestigeAuthoritative", com.dragonminez.common.stats.StatsData.class)
                    .invoke(null, low);
            int needAt0 = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.prestigeRequirement(0);
            if (level < needAt0 && lowAllowed) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] Overhaul's prestige button ignores LM's need: level {} below {} "
                                + "was allowed (DmzRevampPrestigeCapMixin did not apply?)",
                        AdaptiveDifficultyMod.MOD_ID, level, needAt0);
                return;
            }
            // 4.7.16: the level cap follows the count (the need), on LM's side and in Overhaul's stat total.
            int capAt0 = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.levelCap(low);
            int totalAt0 = ((Number) ps.getMethod("maxAssignableTotal", com.dragonminez.common.stats.StatsData.class)
                    .invoke(null, low)).intValue();
            int wantTotal = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.maxAssignableTotal(low, needAt0);
            ps.getMethod("setCount", com.dragonminez.common.stats.StatsData.class, int.class).invoke(null, low, 1);
            int capAt1 = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.levelCap(low);
            int needAt1 = com.dbzlegacy.adaptivedifficulty.progression.LmOverhaulCapMath.prestigeRequirement(1);
            if (capAt0 != needAt0 || capAt1 != needAt1 || totalAt0 != wantTotal) {
                AdaptiveDifficultyMod.LOGGER.warn("[{}] level cap does not follow held prestige: {} at 0 held (want {}), "
                                + "{} at 1 held (want {}), Overhaul stat total at 0 held {} (want {})",
                        AdaptiveDifficultyMod.MOD_ID, capAt0, needAt0, capAt1, needAt1, totalAt0, wantTotal);
                return;
            }
            AdaptiveDifficultyMod.LOGGER.info("[{}] Overhaul prestige: level cap {} at 0 held, {} at 1 held (max {}), "
                            + "prestige cap {} enforced, menu needs {} at 0 held; Overhaul's prestige button "
                            + "(level {} with its quest done: allowed={}, quest done={})",
                    AdaptiveDifficultyMod.MOD_ID, capAt0, capAt1, overhaulCap, max, needAt0, level, lowAllowed,
                    low.getPlayerQuestData().isQuestCompleted("prestige_saga:3"));
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] Overhaul prestige check skipped: {}", AdaptiveDifficultyMod.MOD_ID, t.toString());
        }
    }

    /**
     * Boost start replies: an encoded value that does not decode (2) gets a reply naming the value
     * and both valid start forms for its own command; valid encoded and multiplier / minutes starts
     * still pass. Checked without starting a boost (this runs on every boot).
     */
    private static void checkBoostStartReplies(List<String> broken) {
        String[][] cases = {
                {"boost", UltraStyle.plain(com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalTpBoost.undecodedReply(2))},
                {"masteryboost", UltraStyle.plain(com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalMasteryBoost.undecodedReply(2))}};
        for (String[] c : cases) {
            String cmd = c[0];
            String reply = c[1];
            if (!reply.contains("Boost value 2 was not understood")
                    || !reply.contains("progression " + cmd + " start <encoded>")
                    || !reply.contains("2000030")
                    || !reply.contains("progression " + cmd + " start <multiplier> <minutes>")
                    || !reply.contains("progression " + cmd + " start 2 30")) {
                broken.add("boost start reply (" + cmd + ") missing the value or a valid form: " + reply);
            }
        }
        if (com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalTpBoost.encodedWouldStart(2)
                || com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalMasteryBoost.encodedWouldStart(2)) {
            broken.add("boost start: encoded 2 must not decode");
        }
        if (!com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalTpBoost.encodedWouldStart(2000030)
                || !com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalMasteryBoost.encodedWouldStart(2000030)
                || !com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalTpBoost.minutesWouldStart(2.0, 30)
                || !com.dbzlegacy.adaptivedifficulty.progression.tp.GlobalMasteryBoost.minutesWouldStart(2.0, 30)) {
            broken.add("boost start: 2000030 and 2 x 30 minutes must still start both boosts");
        }
        // Dispatch order through the real /lm progression tree (a decode test cannot catch it).
        for (String miss : com.dbzlegacy.adaptivedifficulty.command.ProgressionCommands.selfTestBoostDispatch()) {
            broken.add("boost start dispatch: " + miss);
        }
    }

    /** Button action id (screen qualifier {@code @screen:} dropped) -> plain label. */
    private static Map<String, String> buttonIds(GuiOpenPacket pkt) {
        Map<String, String> out = new LinkedHashMap<>();
        for (JsonElement el : JsonParser.parseString(pkt.buttonsJson()).getAsJsonArray()) {
            if (el != null && el.isJsonObject() && el.getAsJsonObject().has("id")) {
                JsonObject o = el.getAsJsonObject();
                String id = o.get("id").getAsString();
                if (id.startsWith("@") && id.indexOf(':') > 0) {
                    id = id.substring(id.indexOf(':') + 1);
                }
                out.put(id,
                        UltraStyle.plain(o.has("label") ? o.get("label").getAsString() : ""));
            }
        }
        return out;
    }

    private static void checkConfigFullscreen(List<String> broken) {
        // The design box comes from the screen definition (4.7.46): a hardcoded 426x240 here made
        // every design-box change a guaranteed startup crash.
        int wantW = UltraConfigScreens.CONFIG_DESIGN_W;
        int wantH = UltraConfigScreens.CONFIG_DESIGN_H;
        UltraScreenSpec grown =
                UltraScreenSpec.of("config").panel(1920, 1080).lockPanel().fillScreen(wantW, wantH).setRow(50);
        for (int i = 0; i < 30; i++) {
            grown.button("do:refresh", "Row " + i, "dim").rowGap();
        }
        GuiOpenPacket grownPkt = grown.toPacket();
        if (grownPkt.panelWidth() != 1920 || grownPkt.panelHeight() != 1080) {
            broken.add(
                    "lockPanel grew the config panel request to "
                            + grownPkt.panelWidth()
                            + "x"
                            + grownPkt.panelHeight());
        }
        JsonObject grownLay = JsonParser.parseString(grownPkt.layoutJson()).getAsJsonObject();
        if (!grownLay.has("designWidth")
                || grownLay.get("designWidth").getAsInt() != wantW
                || grownLay.get("designHeight").getAsInt() != wantH) {
            broken.add("lockPanel changed the fillScreen design box");
        }
        GuiOpenPacket cfg = UltraConfigScreens.layoutProbe();
        if (cfg.panelWidth() != 1920 || cfg.panelHeight() != 1080) {
            broken.add(
                    "config editor must request 1920x1080 so the client clamps to the window, got "
                            + cfg.panelWidth()
                            + "x"
                            + cfg.panelHeight());
        }
        JsonObject lay = JsonParser.parseString(cfg.layoutJson()).getAsJsonObject();
        if (!lay.has("fillScreen") || !lay.get("fillScreen").getAsBoolean()) {
            broken.add("config editor must set layoutJson.fillScreen");
        }
        if (!lay.has("designWidth")
                || !lay.has("designHeight")
                || lay.get("designWidth").getAsInt() != wantW
                || lay.get("designHeight").getAsInt() != wantH) {
            broken.add(
                    "config fillScreen design size must be " + wantW + "x" + wantH + " (the widget grid;"
                            + " scale = window / design in the LM client's fillScreen box), got "
                            + lay.get("designWidth")
                            + "x"
                            + lay.get("designHeight"));
        }
        if (!lay.has("margin") || lay.get("margin").getAsInt() != 0) {
            broken.add("config editor must set margin 0 so the clamp fills the GUI");
        }
        if (!lay.has("center") || lay.get("center").getAsBoolean()) {
            broken.add("config editor must set center false");
        }
        int boxW = lay.get("designWidth").getAsInt();
        int boxH = lay.get("designHeight").getAsInt();
        String buttons = cfg.buttonsJson() == null ? "" : cfg.buttonsJson();
        String inputs = cfg.inputsJson() == null ? "" : cfg.inputsJson();
        if (!buttons.contains("Difficulty") || !inputs.contains("input:search")) {
            broken.add("config probe missing the category rail or search field");
        }
        if (!buttons.contains("Mob Spawning") || !buttons.contains("Review")) {
            broken.add("config probe missing the breadcrumb or review button");
        }
        if (!"normal".equals(footerButtonStyle(buttons, "Main menu"))) {
            broken.add("config Main menu footer must use style normal");
        }
        int mainX = footerButtonX(buttons, "Main menu");
        if (mainX + UltraStyle.BTN_W != boxW) {
            broken.add("config Main menu must sit on the design-box right edge, x=" + mainX);
        }
        boolean rail = false;
        JsonArray widgets = JsonParser.parseString(buttons).getAsJsonArray();
        for (JsonElement el : widgets) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject b = el.getAsJsonObject();
            int x = b.get("x").getAsInt();
            int y = b.get("y").getAsInt();
            int w = b.get("w").getAsInt();
            int h = b.get("h").getAsInt();
            if (w == 148) {
                rail = true;
            }
            if (x < 0 || y < 0 || x + w > boxW || y + h > boxH) {
                broken.add("config control outside the design box: " + b.get("label"));
            }
        }
        if (!rail) {
            broken.add("config category rail must be 148px wide");
        }
        JsonArray fields = JsonParser.parseString(inputs).getAsJsonArray();
        for (JsonElement el : fields) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject in = el.getAsJsonObject();
            int x = in.get("x").getAsInt();
            int y = in.get("y").getAsInt();
            int w = in.get("w").getAsInt();
            int h = in.get("h").getAsInt();
            if (x < 0 || y < 0 || x + w > boxW || y + h > boxH) {
                broken.add("config text field outside the design box: " + in.get("id"));
            }
        }
    }

    /**
     * Every editable field must say what it accepts, in plain words, and a rejected entry must read
     * as a friendly sentence - never "Invalid input" or raw parser text. Exercises the numeric,
     * boolean, and text paths against the live difficulty config when it is registered.
     */
    public static void verifyConfigFieldHints() {
        List<String> broken = new ArrayList<>();
        String[][] probes = {
            {"difficulty", "areaDifficultyVariancePercent"},
            {"difficulty", "enabled"},
            {"difficulty", "vanillaDifficulty"},
            {"difficulty", "whitelist"},
        };
        int tested = 0;
        for (String[] probe : probes) {
            String module = probe[0];
            String path = probe[1];
            if (ConfigEditor.tab(module) == null) {
                continue;
            }
            // A section container is not an editable field; this test covers scalar fields.
            if (ConfigEditor.kindOf(module, path) == ConfigEditor.Kind.GROUP) {
                continue;
            }
            tested++;
            String desc = ConfigEditor.friendlyDescription(module, path, "");
            if (desc == null || desc.isBlank()) {
                broken.add(module + "." + path + " has no plain-language description");
            } else {
                String plainDesc = UltraStyle.plain(desc);
                if (plainDesc.endsWith("(") || plainDesc.endsWith("e.g.") || plainDesc.endsWith("i.e.")
                        || plainDesc.endsWith(" -") || plainDesc.endsWith("-")
                        || plainDesc.endsWith("so") || plainDesc.endsWith("the")
                        || plainDesc.endsWith("still") || plainDesc.endsWith("and")) {
                    broken.add(module + "." + path + " description ends mid-sentence: " + plainDesc);
                }
                // No raw ids, no snake_case. Matched as a whole camelCase token so words like
                // "CustomNPCs" or "T5" are not mistaken for a field id.
                if (plainDesc.contains("_")
                        || plainDesc.matches(".*(?<![A-Za-z0-9])[a-z]+(?:[A-Z][a-z]+)+[A-Za-z0-9]*.*")) {
                    broken.add(module + "." + path + " description leaks a raw field id: " + plainDesc);
                }
            }
            String accepts = ConfigEditor.acceptedValues(module, path);
            if (accepts == null || accepts.isBlank()) {
                broken.add(module + "." + path + " states no accepted values");
            } else if (accepts.contains("Invalid") || accepts.contains("Exception")
                    || accepts.contains("java.") || accepts.contains("null")) {
                broken.add(module + "." + path + " accepted-values text is raw: " + accepts);
            }
            String hint = ConfigEditor.invalidHint(module, path, "For input string: \"abc\"");
            if (hint == null || hint.isBlank()) {
                broken.add(module + "." + path + " has no friendly inline message");
            } else if (hint.contains("Invalid input") || hint.contains("Exception")
                    || hint.contains("java.") || hint.contains("For input string")) {
                broken.add(module + "." + path + " inline message leaks raw error text: " + hint);
            }
        }
        if (tested == 0) {
            // Config modules are not registered in this environment; the source-contract audit
            // covers the strings. Do not fail the startup self-test over a missing registry.
            LmLog.event(
                    "[{}] Config field hint self-test skipped (no config modules registered)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Config field hint self-test OK ({} fields)",
                    AdaptiveDifficultyMod.MOD_ID,
                    tested);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Config field hint self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics config field hint self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    /**
     * Numeric ranges must be derived from the field, not guessed from a single keyword. The config
     * mixes percent fields ({@code eliteChancePercent} = 2.25, a 0-100 rate) with true 0-1 chance
     * fractions ({@code ancientCoinDropChance} = 0.05). A chance check that matched every field
     * containing "chance" rejected the percent fields' own defaults as out of range, so a staff
     * member could not re-type what was already there. This pins the split both ways: a percent
     * field states 0-100 and accepts 2.25, a chance field states 0-1 and still rejects 5, and the
     * boolean and text paths keep their plain-word guidance.
     */
    public static void verifyConfigNumberRanges() {
        List<String> broken = new ArrayList<>();
        UUID uuid = UUID.randomUUID();
        int tested = 0;
        try {
            // Percent field: must state 0-100 (not 0-1) and accept its own default, 2.25.
            if (ConfigEditor.tab("difficulty") != null
                    && ConfigEditor.kindOf("difficulty", "eliteChancePercent")
                            == ConfigEditor.Kind.NUMBER) {
                tested++;
                String accepts = ConfigEditor.acceptedValues("difficulty", "eliteChancePercent");
                if (accepts == null || !accepts.contains("0 to 100")) {
                    broken.add("eliteChancePercent should state a 0-100 range, got: " + accepts);
                }
                if (accepts != null && accepts.contains("0 to 1") && !accepts.contains("0 to 100")) {
                    broken.add("eliteChancePercent must not be read as a 0-1 chance: " + accepts);
                }
                // The regression: its own default (2.25) used to be rejected as out of range.
                String error = ConfigEditor.stageSet(
                        uuid, "difficulty", "eliteChancePercent", "2.25");
                if (error != null) {
                    broken.add("eliteChancePercent rejected its own default 2.25: " + error);
                }
                // Still a real range: 150 is over the percent cap and must be caught.
                String over = ConfigEditor.stageSet(
                        uuid, "difficulty", "eliteChancePercent", "150");
                if (over == null || !over.contains("0 to 100")) {
                    broken.add("eliteChancePercent should reject 150 as over 100, got: " + over);
                }
            }
            // True 0-1 chance fraction: must state 0-1 and still reject a value above 1.
            if (ConfigEditor.tab("difficulty") != null
                    && ConfigEditor.kindOf("difficulty", "ancientCoinDropChance")
                            == ConfigEditor.Kind.NUMBER) {
                tested++;
                String accepts = ConfigEditor.acceptedValues("difficulty", "ancientCoinDropChance");
                if (accepts == null || !accepts.contains("0 to 1")) {
                    broken.add("ancientCoinDropChance should state a 0-1 range, got: " + accepts);
                }
                String over = ConfigEditor.stageSet(
                        uuid, "difficulty", "ancientCoinDropChance", "5");
                if (over == null || !over.contains("0 to 1")) {
                    broken.add("ancientCoinDropChance should reject 5 as over 1, got: " + over);
                }
            }
            // A plain number with no derivable range falls back to its type, in plain words.
            if (ConfigEditor.tab("difficulty") != null
                    && ConfigEditor.kindOf("difficulty", "mobScaleRadius")
                            == ConfigEditor.Kind.NUMBER) {
                tested++;
                String accepts = ConfigEditor.acceptedValues("difficulty", "mobScaleRadius");
                if (accepts == null || !accepts.contains("number")) {
                    broken.add("mobScaleRadius should fall back to its type, got: " + accepts);
                }
                if (accepts != null && (accepts.contains("0 to 1") || accepts.contains("0 to 100"))) {
                    broken.add("mobScaleRadius has no derivable range, got: " + accepts);
                }
            }
            // Boolean and text keep their plain-word guidance alongside the numeric paths.
            if (ConfigEditor.tab("difficulty") != null) {
                String bool = ConfigEditor.acceptedValues("difficulty", "enabled");
                if (bool == null || !bool.contains("true") || !bool.contains("false")) {
                    broken.add("boolean field should accept true / false, got: " + bool);
                }
            }
        } finally {
            ConfigEditor.discardAll(uuid);
        }
        if (tested == 0) {
            LmLog.event(
                    "[{}] Config number-range self-test skipped (no config modules registered)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Config number-range self-test OK ({} fields)",
                    AdaptiveDifficultyMod.MOD_ID,
                    tested);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Config number-range self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics config number-range self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    /**
     * No field may be taller than the page budget. A block that outgrows it paints straight
     * through the Prev / Review / Next row, which is what put those buttons on top of a full-width
     * Apply / - / + bar. Measured with the code that paints, for every editable module, and it
     * has to hold both for a valid entry and right after a rejected one - the inline hint row
     * is what pushes a field over if the layout adds a second row for it.
     */
    public static void verifyConfigFieldBudget() {
        List<String> broken = new ArrayList<>();
        int budget = UltraConfigScreens.configFieldBudget();
        int checked = 0;
        for (ConfigEditor.EditorTab tab : ConfigEditor.editorTabs()) {
            if (tab == null || !tab.editable()) {
                continue;
            }
            Map<String, Integer> heights = UltraConfigScreens.innerFieldHeights(tab.id());
            if (heights == null || heights.isEmpty()) {
                continue;
            }
            for (Map.Entry<String, Integer> entry : heights.entrySet()) {
                checked++;
                if (entry.getValue() > budget) {
                    broken.add(
                            tab.id() + " " + entry.getKey() + " is " + entry.getValue()
                                    + "px (budget " + budget + ")");
                }
            }
        }
        if (checked == 0) {
            // No config modules are registered in this environment; do not fail startup over it.
            LmLog.event(
                    "[{}] Config field budget self-test skipped (no config modules registered)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Config field budget self-test OK ({} fields, budget {}px)",
                    AdaptiveDifficultyMod.MOD_ID,
                    checked,
                    budget);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Config field budget self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics config field budget self-test failed (" + broken.size()
                        + " field(s) outgrow the page budget): " + broken);
    }

    /**
     * Deeper config screens put Prev / Review / Next on one row. Three 80px buttons plus 8px gaps
     * are wider than the main column, so the row must shrink its gaps - never its buttons - or the
     * client's min-width clamp stacks them on top of each other and on the pinned footer bar.
     * Probes every paging shape and asserts the three stay side by side inside the column.
     */
    public static void verifyConfigActionRow() {
        List<String> broken = new ArrayList<>();
        record Box(int x, int y, int w, int h, String label) {}
        int colX = UltraConfigScreens.mainColumnX();
        int colW = UltraConfigScreens.mainColumnW();
        int rowY = UltraConfigScreens.reviewRowY();
        int btnH = UltraConfigScreens.configButtonHeight();
        int footerY = UltraConfigScreens.footerRowY();
        // page/pages shapes: single page, first, middle (all three), last.
        int[][] shapes = {{0, 1}, {0, 3}, {1, 3}, {2, 3}};
        for (int[] shape : shapes) {
            int page = shape[0];
            int pages = shape[1];
            String tag = "config action row page=" + page + "/" + pages;
            GuiOpenPacket pkt = UltraConfigScreens.actionRowProbe(page, pages);
            String err = validatePacket(pkt, "config");
            if (err != null) {
                broken.add(tag + ": " + err);
                continue;
            }
            JsonArray arr = JsonParser.parseString(pkt.buttonsJson()).getAsJsonArray();
            List<Box> boxes = new ArrayList<>();
            for (JsonElement el : arr) {
                if (el == null || !el.isJsonObject()) {
                    continue;
                }
                JsonObject b = el.getAsJsonObject();
                // Labels are inked (dim/confirm), so match on the plain text.
                String label = UltraStyle.plain(b.has("label") ? b.get("label").getAsString() : "");
                if (!(label.startsWith("Prev") || label.startsWith("Review") || label.startsWith("Next"))) {
                    continue;
                }
                int x = b.get("x").getAsInt();
                int y = b.get("y").getAsInt();
                int w = b.get("w").getAsInt();
                int h = b.get("h").getAsInt();
                boxes.add(new Box(x, y, w, h, label));
                if (y != rowY) {
                    broken.add(tag + ": '" + label + "' sits at y=" + y + " (expected review row " + rowY + ")");
                }
                if (h != btnH) {
                    broken.add(tag + ": '" + label + "' is " + h + "px tall (expected " + btnH + ")");
                }
                if (x < colX || x + w > colX + colW) {
                    broken.add(
                            tag + ": '" + label + "' leaves the main column x=" + x + " w=" + w
                                    + " (column " + colX + ".." + (colX + colW) + ")");
                }
                // A min-width button still fits one control row; wider means the gap math broke.
                if (w < UltraStyle.BTN_MIN_W) {
                    broken.add(tag + ": '" + label + "' is " + w + "px wide (min " + UltraStyle.BTN_MIN_W + ")");
                }
                if (y + h > footerY) {
                    broken.add(tag + ": '" + label + "' runs into the pinned footer at y=" + footerY);
                }
            }
            int expected = (page > 0 ? 1 : 0) + 1 + (page + 1 < pages ? 1 : 0);
            if (boxes.size() != expected) {
                broken.add(tag + ": expected " + expected + " paging button(s), found " + boxes.size());
            }
            // Pairwise disjoint: no two buttons may share any X.
            for (int i = 0; i < boxes.size(); i++) {
                for (int j = i + 1; j < boxes.size(); j++) {
                    Box a = boxes.get(i);
                    Box b = boxes.get(j);
                    boolean overlap = a.x() < b.x() + b.w() && b.x() < a.x() + a.w();
                    if (overlap) {
                        broken.add(
                                tag + ": '" + a.label() + "' (x=" + a.x() + " w=" + a.w() + ") overlaps '"
                                        + b.label() + "' (x=" + b.x() + " w=" + b.w() + ")");
                    }
                }
            }
            // Row must fit the column exactly enough that nothing is squeezed off the right edge.
            int right = colX;
            for (Box box : boxes) {
                right = Math.max(right, box.x() + box.w());
            }
            if (right > colX + colW) {
                broken.add(tag + ": row overruns the main column by " + (right - colX - colW) + "px");
            }
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Config editor paging row self-test OK (4 shapes, no overlap)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Config editor paging row self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics config editor paging row self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    /** Long body copy wraps on spaces and still scrolls; KaiPath must not ellipsize it. */
    private static void checkBodyWrap(List<String> broken) {
        String sentence = "Purchased looks carry over. Your class stays if the new race has it.";
        int fit = UltraStyle.bodyTextFitPx(UltraStyle.PANEL_W, -1);
        List<String> wrapped = UltraStyle.wrapBody(sentence, fit);
        if (wrapped.size() < 2) {
            broken.add("race confirm copy must wrap instead of one clipped line");
        }
        StringBuilder joined = new StringBuilder();
        int budget = Math.max(8, fit / UltraStyle.BODY_GLYPH_PX);
        for (String line : wrapped) {
            String plain = UltraStyle.plain(line);
            if (plain.length() > budget) {
                broken.add("wrapped body line exceeds the text box: " + plain);
            }
            if (plain.endsWith("...") || plain.contains("...")) {
                broken.add("wrapped body line must not use an ellipsis: " + plain);
            }
            if (joined.length() > 0) {
                joined.append(' ');
            }
            joined.append(plain);
        }
        if (!sentence.equals(joined.toString())) {
            broken.add("wrap dropped words: " + joined);
        }
        int narrow = UltraStyle.bodyTextFitPx(UltraStyle.PANEL_W, 248);
        String monkey = "Not available for Monkey - this race uses a form model.";
        List<String> besideModel = UltraStyle.wrapBody(monkey, narrow);
        int narrowBudget = Math.max(8, narrow / UltraStyle.BODY_GLYPH_PX);
        StringBuilder monkeyJoined = new StringBuilder();
        for (String line : besideModel) {
            String plain = UltraStyle.plain(line);
            if (plain.length() > narrowBudget) {
                broken.add("model-side body line exceeds the text box: " + plain);
            }
            if (monkeyJoined.length() > 0) {
                monkeyJoined.append(' ');
            }
            monkeyJoined.append(plain);
        }
        if (!monkey.equals(monkeyJoined.toString())) {
            broken.add("model-side wrap dropped words: " + monkeyJoined);
        }
        String token = "X".repeat(budget + 12);
        List<String> split = UltraStyle.wrapBody(token, fit);
        StringBuilder tokenJoined = new StringBuilder();
        for (String line : split) {
            String plain = UltraStyle.plain(line);
            if (plain.length() > budget) {
                broken.add("oversized token still exceeds the text box");
            }
            tokenJoined.append(plain);
        }
        if (!token.equals(tokenJoined.toString()) || split.size() < 2) {
            broken.add("a token wider than the box must continue on the next line");
        }
        String mark = UltraStyle.MARK;
        String midWord = "He" + mark + "cllo";
        List<String> midLines = UltraStyle.wrapBody(midWord, fit);
        String midJoined = String.join("", midLines);
        if (!"Hello".equals(UltraStyle.plain(midJoined)) || !midJoined.contains(mark + "c")) {
            broken.add("wrap must keep a color change in the middle of a word: " + midJoined);
        }
        int midAt = midJoined.indexOf(mark + "c");
        if (midAt < 0 || !"He".equals(UltraStyle.plain(midJoined.substring(0, midAt)))) {
            broken.add("mid-word color must stay after the leading glyphs: " + midJoined);
        }
        String wide = "1234" + mark + "c567890";
        List<String> wideLines = UltraStyle.wrapBody(wide, UltraStyle.BODY_GLYPH_PX * 4);
        if (wideLines.size() < 2) {
            broken.add("colored token must wrap when it is wider than the box");
        } else if (!wideLines.get(1).startsWith(mark + "c")) {
            broken.add("wrapped continuation must repeat the active color: " + wideLines);
        }
        String lone = "Ends" + mark;
        List<String> loneLines = UltraStyle.wrapBody(lone, fit);
        String loneJoined = String.join("", loneLines);
        if (!"Ends".equals(loneJoined) || loneJoined.indexOf(mark.charAt(0)) >= 0) {
            broken.add("a trailing section-sign with no format code must be dropped: " + loneJoined);
        }
        GuiOpenPacket packet =
                UltraScreenSpec.of("character")
                        .title("Character Services")
                        .page("race_confirm")
                        .line(UltraStyle.LABEL + sentence)
                        .line(UltraStyle.LABEL + "Staff cannot undo this for you.")
                        .toPacket();
        String linesJson = packet.linesJson() == null ? "" : packet.linesJson();
        if (!linesJson.contains("Purchased looks carry over.")
                || !linesJson.contains("Staff cannot undo this for you.")) {
            broken.add("race confirm packet dropped wrapped body copy");
        }
        if (linesJson.contains("...")) {
            broken.add("race confirm packet still ellipsizes body copy");
        }
    }

    private static String footerButtonStyle(String buttonsJson, String labelContains) {
        JsonObject button = footerButton(buttonsJson, labelContains);
        if (button == null) {
            return "";
        }
        return button.has("style") ? button.get("style").getAsString() : "";
    }

    private static int footerButtonX(String buttonsJson, String labelContains) {
        JsonObject button = footerButton(buttonsJson, labelContains);
        if (button == null || !button.has("x")) {
            return -1;
        }
        return button.get("x").getAsInt();
    }

    private static JsonObject footerButton(String buttonsJson, String labelContains) {
        if (buttonsJson == null || buttonsJson.isBlank() || labelContains == null) {
            return null;
        }
        JsonArray arr = JsonParser.parseString(buttonsJson).getAsJsonArray();
        for (JsonElement el : arr) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            String label = o.has("label") ? o.get("label").getAsString() : "";
            // Case-insensitive: "Main menu" (sub-page pair) and "Back to main menu" (Home tab).
            if (UltraStyle.plain(label).toLowerCase(java.util.Locale.ROOT)
                    .contains(labelContains.toLowerCase(java.util.Locale.ROOT))) {
                return o;
            }
        }
        return null;
    }

    private static void checkBodyCap(
            List<String> broken, String name, GuiOpenPacket packet, boolean expectScroll) {
        if (packet == null || packet.layoutJson() == null || packet.buttonsJson() == null) {
            broken.add(name + ": missing packet");
            return;
        }
        JsonObject layout = JsonParser.parseString(packet.layoutJson()).getAsJsonObject();
        int bodyTop = layout.get("bodyTop").getAsInt();
        int bodyMax = layout.get("bodyMaxHeight").getAsInt();
        boolean scroll = layout.get("scrollBody").getAsBoolean();
        int minButton = Integer.MAX_VALUE;
        JsonArray buttons = JsonParser.parseString(packet.buttonsJson()).getAsJsonArray();
        for (JsonElement el : buttons) {
            if (el == null || !el.isJsonObject()) {
                continue;
            }
            JsonObject button = el.getAsJsonObject();
            if (button.has("footer") && button.get("footer").getAsBoolean()) {
                continue;
            }
            int y = button.get("y").getAsInt();
            if (y < bodyTop) {
                continue;
            }
            minButton = Math.min(minButton, y);
        }
        if (minButton != Integer.MAX_VALUE && bodyTop + bodyMax > minButton) {
            broken.add(
                    name
                            + ": body ends at "
                            + (bodyTop + bodyMax)
                            + " over button y="
                            + minButton);
        }
        if (expectScroll && !scroll) {
            broken.add(name + ": expected scrollBody");
        }
    }

    /**
     * Dojo war challenges are one-shot per pair: a finished war (or a lapsed pending challenge)
     * must stop blocking a fresh challenge the moment it expires, while a still-active war and a
     * live pending challenge must both keep blocking duplicates. Exercises the real lookup over a
     * local map so no live {@link SparStore} state is touched.
     */
    /** 4.7.68: the dojo plot index loads from the jar and the placer plans a whole build and a one-room change. */
    public static void verifyDojoPlacement() {
        String layout = com.dbzlegacy.adaptivedifficulty.dojo.DojoLayout.selfTest();
        String plan = com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer.selfTest();
        String pics = com.dbzlegacy.adaptivedifficulty.dojo.DojoPictures.selfTest();
        if (!pics.startsWith("OK")) {
            plan = plan + "; pictures " + pics;
        }
        // 4.8.4: six trophies, each with its own plinth in the trophy hall, awarded once
        String trophies = com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.selfTest();
        if (!trophies.startsWith("OK")) {
            plan = plan + "; trophies " + trophies;
        }
        // 4.8.11 (addendum 3): +2% TP and mastery a trophy held, +12% at six
        java.util.List<String> bonus = com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus.selfTest();
        if (!bonus.isEmpty()) {
            plan = plan + "; trophy bonus " + bonus;
        }
        // 4.8.11 (Addenda 5 and 6): dojo styles (tiers, caps, lineage), the dojo lookup DUK reads, the DUK reflection pin
        try {
            com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles.selfTest();
            com.dbzlegacy.adaptivedifficulty.api.LmDojoApi.selfTest();
            java.util.List<String> styleUi = UltraDojoStyleScreens.selfTest();
            if (!styleUi.isEmpty()) {
                throw new IllegalStateException("Dojo styles pages " + styleUi);
            }
            LmLog.event("[{}] DUK bridge self-test: {}", AdaptiveDifficultyMod.MOD_ID,
                    com.dbzlegacy.adaptivedifficulty.dojo.DukBridge.selfTest());
        } catch (RuntimeException e) {
            plan = plan + "; dojo styles / DUK bridge " + e.getMessage();
        }
        String shell = com.dbzlegacy.adaptivedifficulty.dojo.DojoShell.selfTest();      // 4.8.4 (D): the barrier shell
        if (!shell.startsWith("OK")) {
            plan = plan + "; shell " + shell;
        }
        String risk = com.dbzlegacy.adaptivedifficulty.dojo.DojoBuildRisk.selfTest();   // 4.8.6 (B): build warning
        if (!risk.startsWith("OK")) {
            plan = plan + "; build risk " + risk;
        }
        if (layout.startsWith("OK") && plan.startsWith("OK") && pics.startsWith("OK") && trophies.startsWith("OK")
                && shell.startsWith("OK") && risk.startsWith("OK")) {
            LmLog.event("[{}] Dojo placement self-test OK (layout {}, plans {})", AdaptiveDifficultyMod.MOD_ID, layout,
                    plan);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error("[{}] Dojo placement self-test FAILED: layout {}, plans {}",
                AdaptiveDifficultyMod.MOD_ID, layout, plan);
        throw new IllegalStateException("LegacyMechanics dojo placement self-test failed: layout " + layout + ", plans "
                + plan);
    }

    public static void verifyDojoWarExpiry() {
        List<String> broken = new ArrayList<>();
        long now = System.currentTimeMillis();
        Map<String, SparStore.DojoChallenge> challenges = new LinkedHashMap<>();
        challenges.put("dojo-b-expired", dojoChallenge("dojo-a", "dojo-b", now - 60_000L, true));
        challenges.put("dojo-d-pending", dojoChallenge("dojo-c", "dojo-d", now + 3_600_000L, false));
        challenges.put("dojo-f-war", dojoChallenge("dojo-e", "dojo-f", now + 3_600_000L, true));

        // Expired war: must NOT block a rematch (either direction).
        if (DojoRankings.findLiveChallengeIn(challenges, "dojo-a", "dojo-b") != null) {
            broken.add("expired war still blocks a rematch");
        }
        if (DojoRankings.findLiveChallengeIn(challenges, "dojo-b", "dojo-a") != null) {
            broken.add("expired war still blocks a rematch in reverse");
        }
        // Live pending challenge: must still block.
        if (DojoRankings.findLiveChallengeIn(challenges, "dojo-c", "dojo-d") == null) {
            broken.add("live pending challenge no longer blocks a duplicate");
        }
        // Active war: must still block.
        if (DojoRankings.findLiveChallengeIn(challenges, "dojo-e", "dojo-f") == null) {
            broken.add("active war no longer blocks a duplicate");
        }
        // Unrelated pair: nothing found.
        if (DojoRankings.findLiveChallengeIn(challenges, "dojo-x", "dojo-y") != null) {
            broken.add("unrelated dojo pair matched a challenge");
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Dojo war challenge expiry self-test OK (3 records)", AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Dojo war challenge expiry self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics dojo war challenge expiry self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    private static SparStore.DojoChallenge dojoChallenge(
            String from, String to, long expiresAt, boolean active) {
        SparStore.DojoChallenge c = new SparStore.DojoChallenge();
        c.fromDojoUuid = from;
        c.fromMentorUuid = from;
        c.toDojoUuid = to;
        c.toDojoName = to;
        c.expiresAt = expiresAt;
        c.active = active;
        return c;
    }

    /**
     * grant-first-superform must land on a real superform: the earliest with unlock level 1 or
     * higher. The level-0 form (Oozaru for Saiyans) is skipped and never granted, with no
     * fallback to it. grant-first-legendary is unchanged — the earliest legendary form, level 0
     * included. Selections use the live DMZ form types ({@code superforms} / {@code legendaryforms}).
     */
    public static void verifyFirstSuperformChoice() {
        List<String> broken = new ArrayList<>();
        // Saiyan superforms from the live config: Oozaru at level 0, Super Saiyan at level 1.
        List<FirstSuperformChoice.Candidate> saiyan = List.of(
                form("oozaru", "oozaru", "superforms", 0),
                form("ssgrades", "supersaiyan", "superforms", 1),
                form("supersaiyan", "supersaiyan2", "superforms", 5));
        FirstSuperformChoice.Candidate chosen =
                FirstSuperformChoice.select(saiyan, FirstSuperformChoice.Kind.SUPER);
        if (chosen == null || !"supersaiyan".equals(chosen.form)) {
            broken.add("Saiyan super grant must skip Oozaru (level 0) and pick Super Saiyan, got "
                    + (chosen == null ? "no form" : chosen.label()));
        }
        // A race with no level-0 superform still picks its earliest superform.
        List<FirstSuperformChoice.Candidate> noLevelZero = List.of(
                form("monkey", "wukongspride", "superforms", 2),
                form("monkey", "wukongsrage", "superforms", 1));
        chosen = FirstSuperformChoice.select(noLevelZero, FirstSuperformChoice.Kind.SUPER);
        if (chosen == null || !"wukongsrage".equals(chosen.form)) {
            broken.add("a race without a level-0 superform must pick its earliest, got "
                    + (chosen == null ? "no form" : chosen.label()));
        }
        // A race whose only superform is level 0 gets no selection — never the level-0 form.
        List<FirstSuperformChoice.Candidate> onlyLevelZero = List.of(
                form("oozaru", "oozaru", "superforms", 0));
        if (FirstSuperformChoice.select(onlyLevelZero, FirstSuperformChoice.Kind.SUPER) != null) {
            broken.add("a race whose only superform is level 0 must get no selection");
        }
        // Legendary is unchanged: earliest legendary form, level 0 still eligible.
        List<FirstSuperformChoice.Candidate> legendary = List.of(
                form("legendaryforms", "ssjfullpower", "legendaryforms", 3),
                form("legendaryforms", "ikari", "legendaryforms", 1),
                form("legendaryforms", "levelzerolegend", "legendaryforms", 0));
        chosen = FirstSuperformChoice.select(legendary, FirstSuperformChoice.Kind.LEGENDARY);
        if (chosen == null || !"levelzerolegend".equals(chosen.form)) {
            broken.add("legendary grant must still pick the earliest legendary form (level 0 "
                    + "included), got " + (chosen == null ? "no form" : chosen.label()));
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] First superform choice self-test OK (level-0 forms skipped)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] First superform choice self-test FAILED: {}",
                AdaptiveDifficultyMod.MOD_ID,
                broken);
        throw new IllegalStateException(
                "LegacyMechanics first superform choice self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    /**
     * Ultra pickers page instead of truncating: at every picker page size (4, 6, 8, 10) and
     * list length 0-30 (124 cases), walking pages 0..pageCount-1 yields every item exactly once, in the
     * original order, and a page past the end is empty. Also round-trips the page arg.
     */
    public static void verifyPickerPaging() {
        List<String> broken = new ArrayList<>();
        int cases = 0;
        for (int perPage : new int[] {4, 6, 8, 10}) {
            for (int total = 0; total <= 30; total++) {
                List<Integer> items = new ArrayList<>();
                for (int i = 0; i < total; i++) {
                    items.add(i);
                }
                int pages = UltraPickHelper.pageCount(total, perPage);
                List<Integer> walked = new ArrayList<>();
                for (int pg = 0; pg < pages; pg++) {
                    List<Integer> slice = UltraPickHelper.pageSlice(items, perPage, pg);
                    if (slice.size() > perPage) {
                        broken.add(total + " items at " + perPage + ": page " + (pg + 1) + " overfull");
                    }
                    walked.addAll(slice);
                }
                cases++;
                if (!walked.equals(items)) {
                    broken.add(total + " items at " + perPage + " per page did not page in order once each");
                }
                if (!UltraPickHelper.pageSlice(items, perPage, pages).isEmpty()) {
                    broken.add(total + " items at " + perPage + ": page past the end repeats items");
                }
            }
        }
        if (cases != 124) {
            broken.add("expected 124 paging cases (4 page sizes x lists 0-30), ran " + cases);
        }
        if (UltraPickHelper.pageIndex(UltraPickHelper.pageArg("pick_release", 2)) != 2
                || !"pick_release".equals(UltraPickHelper.pageBase(UltraPickHelper.pageArg("pick_release", 2)))
                || !"pick_release".equals(UltraPickHelper.pageArg("pick_release", 0))
                || UltraPickHelper.pageIndex("pending_decide:IN|uuid:abc") != 0) {
            broken.add("page arg does not round-trip");
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Picker paging self-test OK ({} cases: page sizes 4/6/8/10, lists 0-30)",
                    AdaptiveDifficultyMod.MOD_ID,
                    cases);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Picker paging self-test FAILED: {}", AdaptiveDifficultyMod.MOD_ID, broken);
        throw new IllegalStateException(
                "LegacyMechanics picker paging self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    /**
     * Unlocked difficulty titles survive a prestige-up. Builds title data (tier, combat and
     * challenge titles, mastery, a claimed score milestone, a counter, the equipped title), then
     * applies exactly what the prestige-up sync does to this data ({@code UnlockSystem.syncUnlocks}:
     * reset the level high-water mark, record the new prestige), carries it across a respawn copy
     * the way the Clone handler does ({@code writeToPlayerNbt} into a fresh tag, then
     * {@code fromPlayerNbt}), and checks every title field came through unchanged.
     */
    public static void verifyTitlesSurvivePrestige() {
        List<String> broken = new ArrayList<>();
        com.dbzlegacy.adaptivedifficulty.data.PlayerDifficultyData before =
                new com.dbzlegacy.adaptivedifficulty.data.PlayerDifficultyData();
        String[] owned = {"t1_awakened", "t3_elite", "boss_slayer", "untouchable"};
        for (String id : owned) {
            before.unlockTitle(id);
        }
        before.setActiveTitle("boss_slayer");
        before.titleProgress().setMasteryLevel("boss_slayer", 3);
        before.titleProgress().claimMilestone(50);
        before.titleProgress().addPlaySeconds(3_600L);
        before.setLastSeenPrestige(2);
        before.noteDmzLevel(40_000);
        int[] tiers = {1, 3, 5};
        for (int id : tiers) {
            before.unlockTier(id);
        }

        // Prestige-up, as UnlockSystem.syncUnlocks applies it to this data.
        before.resetHighestDmzLevel(0);
        before.setLastSeenPrestige(3);
        // Save to the LM player file and load it back, as DifficultyCache does through
        // LmPlayerStore: the record is written as SNBT text and parsed again.
        net.minecraft.nbt.CompoundTag fresh = new net.minecraft.nbt.CompoundTag();
        before.writeToPlayerNbt(fresh);
        try {
            fresh = net.minecraft.nbt.TagParser.m_129359_(fresh.toString());
        } catch (Exception e) {
            broken.add("LM file SNBT round trip failed: " + e);
        }
        com.dbzlegacy.adaptivedifficulty.data.PlayerDifficultyData after =
                com.dbzlegacy.adaptivedifficulty.data.PlayerDifficultyData.fromPlayerNbt(fresh);

        for (String id : owned) {
            if (!after.hasTitle(id)) {
                broken.add("title " + id + " lost across prestige");
            }
        }
        if (after.getTitles().size() != owned.length) {
            broken.add("title count changed: " + after.getTitles());
        }
        java.util.Set<Integer> wantTiers = new java.util.LinkedHashSet<>();
        for (int id : tiers) {
            wantTiers.add(id);
        }
        if (!before.getUnlockedTiers().equals(wantTiers)) {
            broken.add("unlocked tiers not set up: " + before.getUnlockedTiers());
        } else if (!after.getUnlockedTiers().equals(wantTiers)) {
            broken.add("unlocked tiers lost on save/load: " + after.getUnlockedTiers() + " want " + wantTiers);
        }
        if (!"boss_slayer".equals(after.getActiveTitle())) {
            broken.add("equipped title lost: '" + after.getActiveTitle() + "'");
        }
        if (after.titleProgress().masteryLevel("boss_slayer") != 3) {
            broken.add("mastery lost: " + after.titleProgress().masteryLevel("boss_slayer"));
        }
        if (!after.titleProgress().hasClaimedMilestone(50)) {
            broken.add("claimed score milestone lost");
        }
        if (after.titleProgress().playSecondsWithTier() != 3_600L) {
            broken.add("challenge counter lost: " + after.titleProgress().playSecondsWithTier());
        }
        // resetHighestDmzLevel clamps to level 1 at minimum - the ladder is still reset.
        if (after.getHighestDmzLevel() > 1L || after.getLastSeenPrestige() != 3) {
            broken.add("prestige-up itself changed (level ladder must still reset)");
        }
        if (broken.isEmpty()) {
            LmLog.event(
                    "[{}] Title persistence self-test OK (titles, equipped, mastery, milestones, counters, unlocked tiers survive save/load)",
                    AdaptiveDifficultyMod.MOD_ID);
            return;
        }
        AdaptiveDifficultyMod.LOGGER.error(
                "[{}] Title persistence self-test FAILED: {}", AdaptiveDifficultyMod.MOD_ID, broken);
        throw new IllegalStateException(
                "LegacyMechanics title persistence self-test failed (" + broken.size()
                        + " error(s)): " + broken);
    }

    private static FirstSuperformChoice.Candidate form(
            String group, String name, String formType, int unlockLevel) {
        return new FirstSuperformChoice.Candidate(group, name, formType, unlockLevel, false);
    }
}
