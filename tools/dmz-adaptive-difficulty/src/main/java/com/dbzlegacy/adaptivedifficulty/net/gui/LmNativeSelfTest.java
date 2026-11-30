package com.dbzlegacy.adaptivedifficulty.net.gui;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenIds;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/**
 * LM 4.7.58 boot self-test for the native client path (runs on the server with the Ultra
 * self-tests; a failure logs an ERROR, or stops boot under {@code -Dlm.selftest.strict=true}).
 *
 * <p>Pins: the channel name and protocol, the open / hello codecs, what each widget needs
 * ({@link LmNativeProtocol#analyze}), every routing branch ({@link LmNativeNetwork#decide}; 4.8.2: no
 * KaiPath bridge, a player without the LM client is turned away; 4.8.6: no toggle, the login gate and the
 * hello version check, displayTest MATCH_VERSION), the
 * scale-to-fit math ({@link NativeMenuFit}) at 1080p GUI scale 3 and 4, and that every packet the
 * menu builders produce is drawable by the protocol-1 client. If a menu constant this test pins
 * moves, update the pin here in the same change.
 */
public final class LmNativeSelfTest {
    private LmNativeSelfTest() {}

    public static void run() {
        List<String> broken = new ArrayList<>();
        channel(broken);
        codecs(broken);
        needs(broken);
        routing(broken);
        fit(broken);
        builders(broken);
        if (!broken.isEmpty()) {
            throw new IllegalStateException("LM native client self-test failed: " + String.join("; ", broken));
        }
        AdaptiveDifficultyMod.LOGGER.info("[{}] LM native client self-test OK (channel {}, protocol {}, {} features)",
                AdaptiveDifficultyMod.MOD_ID, LmNativeNetwork.CHANNEL_ID, LmNativeProtocol.PROTOCOL_VERSION,
                LmNativeProtocol.CLIENT_FEATURES.size());
    }

    private static void check(List<String> broken, boolean ok, String what) {
        if (!ok) {
            broken.add(what);
        }
    }

    private static void channel(List<String> broken) {
        String id = LmNativeNetwork.CHANNEL_ID.toString();
        check(broken, "legacymechanics:native_ui".equals(id), "native channel is " + id);
        check(broken, !id.equals(UltraGuiProtocol.channelId(AdaptiveDifficultyMod.MOD_ID)),
                "native channel reuses the retired KaiPath bridge channel name");
        check(broken, !id.endsWith(":gui") && !id.startsWith("kaipath:"),
                "native channel uses a KaiPath-owned name");
        check(broken, "1".equals(LmNativeProtocol.PROTOCOL_VERSION) && "1".equals(UltraGuiProtocol.PROTOCOL_VERSION),
                "protocol strings moved off \"1\"");
        check(broken, LmNativeProtocol.MSG_OPEN == 0 && LmNativeProtocol.MSG_ACTION == 1
                && LmNativeProtocol.MSG_HELLO == 2 && LmNativeProtocol.MSG_PREFS == 3 && LmNativeProtocol.MSG_HUD == 4
                && LmNativeProtocol.MSG_MODEL_SYNC == 5, "native message ids moved");
    }

    private static void codecs(List<String> broken) {
        String layout = "{\"panelWidth\":426,\"panelHeight\":250,\"center\":true,\"margin\":10,"
                + "\"playerModel\":{\"x\":330,\"y\":46,\"width\":86,\"height\":120,\"rotate\":false}}";
        GuiOpenPacket open = new GuiOpenPacket("difficulty", "Difficulty " + UltraStyle.CONFIRM + "Tiers", "tiers",
                "[]", "tiers", "[\"a\",\"b\"]",
                "[{\"id\":\"@difficulty:nav:none\",\"label\":\"Summon locked\",\"style\":\"dim\",\"x\":10,"
                        + "\"y\":60,\"w\":150,\"h\":16}]",
                426, 250, layout, "[{\"id\":\"@config:input:x\",\"type\":\"text\",\"x\":10,\"y\":80,\"w\":200,\"h\":16}]");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GuiOpenPacket.encode(open, buf);
        GuiOpenPacket back = GuiOpenPacket.decode(buf);
        check(broken, open.title().equals(back.title()) && open.buttonsJson().equals(back.buttonsJson())
                && open.layoutJson().equals(back.layoutJson()) && open.inputsJson().equals(back.inputsJson())
                && open.panelWidth() == back.panelWidth() && open.panelHeight() == back.panelHeight()
                && open.activeTab().equals(back.activeTab()), "native open round trip lost a field");
        FriendlyByteBuf hb = new FriendlyByteBuf(Unpooled.buffer());
        NativeHelloPacket.encode(new NativeHelloPacket(AdaptiveDifficultyMod.VERSION,
                LmNativeProtocol.clientFeaturesJson()), hb);
        NativeHelloPacket hello = NativeHelloPacket.decode(hb);
        check(broken, AdaptiveDifficultyMod.VERSION.equals(hello.clientVersion())
                && LmNativeProtocol.parseFeatures(hello.featuresJson()).equals(
                        LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson())), "hello round trip lost a field");
        // 4.7.62: message 3, the player's menu look.
        FriendlyByteBuf pb = new FriendlyByteBuf(Unpooled.buffer());
        NativePrefsPacket.encode(new NativePrefsPacket("zeno_omni", false, true), pb);
        NativePrefsPacket prefs = NativePrefsPacket.decode(pb);
        check(broken, "zeno_omni".equals(prefs.skin()) && !prefs.backgrounds() && prefs.lite()
                && LmNativeProtocol.MSG_PREFS == 3, "menu look round trip lost a field");
        // 4.8.2: message 5, the body-parts world sync (the bridge's message 3 payload), hello-gated.
        FriendlyByteBuf mb = new FriendlyByteBuf(Unpooled.buffer());
        String parts = "{\"schema\":1,\"subject\":\"uuid:00000000-0000-0000-0000-0000000000ff\",\"bodyParts\":[]}";
        GuiModelSyncPacket.encode(new GuiModelSyncPacket(parts, GuiModelSyncPacket.REASON_LOGIN), mb);
        GuiModelSyncPacket sync = GuiModelSyncPacket.decode(mb);
        check(broken, parts.equals(sync.partsJson()) && GuiModelSyncPacket.REASON_LOGIN.equals(sync.reason()),
                "body-parts world sync round trip lost a field");
        check(broken, !LmNativeProtocol.CLIENT_FEATURES.contains(LmNativeProtocol.FEATURE_BODY_PARTS_SYNC)
                && LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson(true, true))
                        .contains(LmNativeProtocol.FEATURE_BODY_PARTS_SYNC)
                && !LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson(true, false))
                        .contains(LmNativeProtocol.FEATURE_BODY_PARTS_SYNC),
                "bodyPartsSync must be hello-only, listed by a client with DMZUltra");
        FriendlyByteBuf ab = new FriendlyByteBuf(Unpooled.buffer());
        GuiActionPacket.encode(new GuiActionPacket("difficulty", "@difficulty:page:tier_ask:3", "{\"value\":\"x\"}"), ab);
        GuiActionPacket action = GuiActionPacket.decode(ab);
        check(broken, "@difficulty:page:tier_ask:3".equals(action.actionId())
                && "{\"value\":\"x\"}".equals(action.argsJson()), "action round trip lost a field");
    }

    private static GuiOpenPacket withLayout(String layout, String inputs) {
        return new GuiOpenPacket("character", "Character", "main", "[]", "", "[]", "[]", 426, 250, layout, inputs);
    }

    private static void needs(List<String> broken) {
        Set<String> client = new LinkedHashSet<>(LmNativeProtocol.CLIENT_FEATURES);
        LmNativeProtocol.Needs plain = LmNativeProtocol.analyze(withLayout("{\"center\":true}", "[]"), id -> true);
        check(broken, plain.hard().isEmpty() && plain.soft().isEmpty(), "plain menu needs " + plain);
        // Spin stopped at any angle (here: back toward the viewer) resets to front-facing, never the back.
        float stopped = LmNativeProtocol.previewFacing(LmNativeProtocol.spinAfterPacket(180f, false));
        check(broken, stopped == LmNativeProtocol.PREVIEW_FRONT_YAW && LmNativeProtocol.PREVIEW_FRONT_YAW == 180f
                && LmNativeProtocol.spinAfterPacket(97f, true) == 97f,
                "model preview stops front-facing (body yaw 180), was " + stopped);
        LmNativeProtocol.Needs inputs = LmNativeProtocol.analyze(withLayout("{}",
                "[{\"id\":\"a\",\"type\":\"text\"},{\"id\":\"b\",\"type\":\"paged_book\"}]"), id -> true);
        check(broken, inputs.hard().contains("textInput") && inputs.hard().contains("pagedBook")
                && inputs.metBy(client), "text field / paged book not drawable natively");
        LmNativeProtocol.Needs slider = LmNativeProtocol.analyze(withLayout("{}",
                "[{\"id\":\"s\",\"type\":\"slider\"}]"), id -> true);
        check(broken, slider.hard().contains("input:slider") && !slider.hardMetBy(client),
                "an unknown widget must not count as drawable");
        String standIn = UUID.nameUUIDFromBytes("lm-selftest-standin".getBytes()).toString();
        String formModel = "{\"playerModel\":{\"x\":330,\"y\":46,\"width\":86,\"height\":120,\"subject\":\"uuid:"
                + standIn + "\",\"parts\":{\"schema\":1,\"form\":{\"race\":\"saiyan\",\"form\":\"ssj\"},"
                + "\"bodyParts\":[{\"id\":\"saiyan_tail\",\"source\":\"dmzultra\",\"slot\":\"tail\"}]}}}";
        LmNativeProtocol.Needs offline = LmNativeProtocol.analyze(withLayout(formModel, "[]"), id -> false);
        check(broken, offline.soft().contains(LmNativeProtocol.FEATURE_FORMS)
                && offline.soft().contains(LmNativeProtocol.FEATURE_BODY_PARTS) && offline.hardMetBy(client)
                && !offline.metBy(client), "a made-up figure with a form must ask for the form feature");
        LmNativeProtocol.Needs online = LmNativeProtocol.analyze(withLayout(formModel, "[]"), id -> true);
        check(broken, online.soft().isEmpty() && online.metBy(client),
                "a real player's model draws from their own entity");
        LmNativeProtocol.Needs local = LmNativeProtocol.analyze(withLayout(
                "{\"playerModel\":{\"x\":1,\"y\":1,\"width\":9,\"height\":9,\"subject\":\"local\","
                        + "\"parts\":{\"form\":{\"race\":\"saiyan\"}}}}", "[]"), id -> false);
        check(broken, local.soft().isEmpty() && local.metBy(client), "the viewer's own model is always native");
        LmNativeProtocol.Needs fill = LmNativeProtocol.analyze(withLayout(
                "{\"fillScreen\":true,\"designWidth\":426,\"designHeight\":240}", "[]"), id -> true);
        check(broken, fill.hard().contains("fillScreen") && fill.metBy(client), "config editor box not drawable");
        check(broken, !client.contains(LmNativeProtocol.FEATURE_FORMS) && !client.contains(LmNativeProtocol.FEATURE_BODY_PARTS),
                "the client advertises form/body pieces it does not draw");
        // 4.7.61: an LM client with DragonMineZ and DMZUltra draws the made-up figure (Preview forms) itself.
        Set<String> dressed = LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson(true, true));
        Set<String> formsOnly = LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson(true, false));
        check(broken, offline.metBy(dressed) && !offline.metBy(formsOnly)
                && LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson()).containsAll(client)
                && LmNativeProtocol.parseFeatures(LmNativeProtocol.clientFeaturesJson())
                        .contains(LmNativeProtocol.FEATURE_MENU_SKINS)
                && !client.contains(LmNativeProtocol.FEATURE_MENU_SKINS),
                "Preview forms must go native only when the client draws forms and body parts");
    }

    private static void routing(List<String> broken) {
        Set<String> client = new LinkedHashSet<>(LmNativeProtocol.CLIENT_FEATURES);
        LmNativeProtocol.Needs none = new LmNativeProtocol.Needs(Set.of(), Set.of());
        LmNativeProtocol.Needs softGap = new LmNativeProtocol.Needs(Set.of("playerModel"),
                Set.of(LmNativeProtocol.FEATURE_FORMS));
        LmNativeProtocol.Needs hardGap = new LmNativeProtocol.Needs(Set.of("input:slider"), Set.of());
        // 4.8.2: no KaiPath bridge. No LM client is turned away (install message), whatever the menu needs.
        check(broken, LmNativeNetwork.decide(false, none, client) == LmNativeNetwork.Route.NO_CLIENT
                && LmNativeNetwork.decide(false, softGap, client) == LmNativeNetwork.Route.NO_CLIENT
                && LmNativeNetwork.decide(false, hardGap, client) == LmNativeNetwork.Route.NO_CLIENT,
                "no LM client must be rejected with the install message (there is no bridge)");
        check(broken, LmNativeNetwork.decide(true, none, client) == LmNativeNetwork.Route.NATIVE,
                "an LM client gets every menu it draws natively");
        check(broken, LmNativeNetwork.decide(true, softGap, client) == LmNativeNetwork.Route.NATIVE,
                "a missing preview hint still draws natively");
        check(broken, LmNativeNetwork.decide(true, hardGap, client) == LmNativeNetwork.Route.REFUSE,
                "a missing widget must be refused, never half drawn");
        boolean bridgeGone = true;
        for (LmNativeNetwork.Route r : LmNativeNetwork.Route.values()) {
            bridgeGone &= !"BRIDGE".equals(r.name());
        }
        check(broken, bridgeGone, "the KaiPath bridge route must stay gone");
        // 4.8.6: the client is required with no toggle, and the turn-away message names the LM client jar.
        boolean toggleGone;
        try {
            com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig.class.getDeclaredField("requireLmClient");
            toggleGone = false;
        } catch (NoSuchFieldException e) {
            toggleGone = true;
        }
        check(broken, toggleGone, "the requireLmClient toggle must stay gone (the LM client is required, no toggle)");
        boolean oneArgGate;
        try {
            LmNativeNetwork.class.getMethod("rejectWithoutClient", net.minecraft.server.level.ServerPlayer.class);
            oneArgGate = true;
        } catch (NoSuchMethodException e) {
            oneArgGate = false;
        }
        check(broken, oneArgGate && LmNativeNetwork.mustReject(false) && !LmNativeNetwork.mustReject(true),
                "the login gate must reject every login without the LM client, unconditionally");
        // 4.8.7 (D): DUK agents are exempt, by DUK's own Agents.isAgent only (true only for DUK's AgentPlayer), so a
        // Forge FakePlayer (LM's probe players) is never exempt. Null is never an agent; without DUK the lookup fails
        // closed (no method, isDukAgent false) and the gate still rejects.
        check(broken, !LmNativeNetwork.isDukAgent(null)
                && "com.dmzlegacy.ultimatekey.agent.Agents".equals(LmNativeNetwork.DUK_AGENTS_CLASS)
                && "isAgent".equals(LmNativeNetwork.DUK_IS_AGENT_METHOD),
                "the DUK agent exemption is DUK's own Agents.isAgent, and null is never an agent");
        java.lang.reflect.Method dukM = LmNativeNetwork.dukIsAgentMethod();
        boolean dukPresent = net.minecraftforge.fml.ModList.get() != null
                && net.minecraftforge.fml.ModList.get().isLoaded("dmzultimatekey");
        check(broken, dukPresent ? (dukM != null && dukM.getDeclaringClass().getName().equals(LmNativeNetwork.DUK_AGENTS_CLASS)
                        && dukM.getParameterCount() == 1
                        && dukM.getParameterTypes()[0] == net.minecraft.world.entity.Entity.class)
                        : dukM == null && LmNativeNetwork.mustReject(false),
                "without DUK the agent lookup fails closed (the gate still rejects); with DUK it resolves to Agents.isAgent(Entity)");
        String install = LmNativeNetwork.requiredClientMessage();
        check(broken, install.contains("Legacy Mechanics client") && install.contains("LegacyMechanics-"
                + AdaptiveDifficultyMod.VERSION + ".jar") && !install.contains("KaiPath"),
                "the install message names the LM client jar, never KaiPath");
        // 4.8.6: a hello from another LM version disconnects, with both versions and the install line.
        String mismatch = LmNativeNetwork.versionMismatchMessage("4.0.0");
        check(broken, LmNativeNetwork.helloVersionMismatch("4.0.0")
                && LmNativeNetwork.helloVersionMismatch(AdaptiveDifficultyMod.VERSION + ".1")
                && !LmNativeNetwork.helloVersionMismatch(AdaptiveDifficultyMod.VERSION)
                && !LmNativeNetwork.helloVersionMismatch("") && !LmNativeNetwork.helloVersionMismatch(null),
                "a hello version mismatch must disconnect (a matching or blank version must not)");
        check(broken, mismatch.contains("4.0.0") && mismatch.contains("version " + AdaptiveDifficultyMod.VERSION)
                && mismatch.contains("LegacyMechanics-" + AdaptiveDifficultyMod.VERSION + ".jar")
                && !mismatch.contains("Invalid"),
                "the version mismatch message names both versions and the install line");
        check(broken, modsTomlMatchVersion(),
                "mods.toml must set displayTest = \"MATCH_VERSION\" for legacymechanics");
    }

    /** 4.8.6: the shipped mods.toml declares displayTest MATCH_VERSION for the legacymechanics entry. */
    private static boolean modsTomlMatchVersion() {
        try {
            java.nio.file.Path toml = net.minecraftforge.fml.loading.FMLLoader.getLoadingModList()
                    .getModFileById(AdaptiveDifficultyMod.MOD_ID).getFile().findResource("META-INF", "mods.toml");
            String text = java.nio.file.Files.readString(toml);
            int entry = text.indexOf("modId = \"" + AdaptiveDifficultyMod.MOD_ID + "\"");
            int next = entry < 0 ? -1 : text.indexOf("[[", entry);
            String block = entry < 0 ? "" : text.substring(entry, next < 0 ? text.length() : next);
            return block.contains("displayTest = \"MATCH_VERSION\"");
        } catch (Throwable t) {
            return false;
        }
    }

    private static void fit(List<String> broken) {
        int m = UltraStyle.PANEL_MARGIN;
        check(broken, NativeMenuFit.MIN_SCALE == 0.5f, "scale floor moved off 0.5");
        check(broken, UltraStyle.MENU_W == 426 && UltraStyle.MENU_GAP == 6 && UltraStyle.MENU_BTN_H == 16,
                "menu metrics moved (426 wide, 6px gaps, 16px buttons): update this pin with them");
        // 1080p GUI scale 4 = 480x270, GUI scale 3 = 640x360.
        NativeMenuFit.Placement small = NativeMenuFit.place(480, 270, 426, 214, m, false, 0, 0);
        check(broken, small.scale() == 1f && !small.scrolls() && Math.abs(small.x() - 27f) < 0.01f,
                "a short menu must render at native size, centered");
        NativeMenuFit.Placement tall4 = NativeMenuFit.place(480, 270, 426, 400, m, false, 0, 0);
        check(broken, Math.abs(tall4.scale() - 0.625f) < 0.001f && !tall4.scrolls(),
                "a 400px menu must scale to fit GUI 4 without scrolling");
        NativeMenuFit.Placement tall3 = NativeMenuFit.place(640, 360, 426, 400, m, false, 0, 0);
        check(broken, Math.abs(tall3.scale() - 0.85f) < 0.001f && !tall3.scrolls(),
                "a 400px menu must scale to fit GUI 3 without scrolling");
        NativeMenuFit.Placement huge = NativeMenuFit.place(480, 270, 426, 600, m, false, 0, 0);
        check(broken, huge.scale() == 0.5f && Math.abs(huge.maxScroll() - 50f) < 0.01f,
                "past the 0.5x floor the whole menu scrolls");
        NativeMenuFit.Placement box = NativeMenuFit.place(480, 270, 1920, 1080, 0, true, 426, 240);
        check(broken, Math.abs(box.scale() - 1.125f) < 0.001f && !box.scrolls(),
                "the config editor box must fill the window");
    }

    private static void builders(List<String> broken) {
        Set<String> client = new LinkedHashSet<>(LmNativeProtocol.CLIENT_FEATURES);
        int seen = 0;
        for (String id : UltraScreenIds.BUILDER_IDS) {
            if (id == null || id.isBlank()) {
                continue;
            }
            List<GuiOpenPacket> packets;
            try {
                packets = UltraScreenSpec.captureSends(() -> UltraScreenSelfTest.probeBuilderForRoundTrip(id));
            } catch (Throwable t) {
                continue; // the Ultra self-test reports builder failures
            }
            for (GuiOpenPacket p : packets) {
                seen++;
                LmNativeProtocol.Needs n = LmNativeProtocol.analyze(p, uuid -> true);
                if (!n.hardMetBy(client)) {
                    broken.add("menu " + p.screenId() + "/" + p.pageId() + " needs " + n.missing(client));
                }
            }
        }
        check(broken, seen > 0, "no builder packets to check");
    }
}
