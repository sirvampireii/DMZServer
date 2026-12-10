package com.dbzlegacy.adaptivedifficulty.net.gui;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.util.LmLog;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ConnectionData;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * LM 4.7.58: the LM client's own menu channel, {@code legacymechanics:native_ui} protocol "1".
 *
 * <p>Both sides register it (the server from {@link LmGuiNetwork#register}, the client from its
 * boot class). The Forge handshake accepts a missing channel on both sides (the LM client joins
 * servers without LM); the server reads the client's channel list from the login handshake, so it
 * knows at login whether the LM client is there.
 *
 * <p>LM 4.8.2: the LM client is mandatory and this is the only menu channel. The KaiPath bridge
 * ({@code legacymechanics:gui}) is gone. 4.8.6: the client is required with no toggle: a player
 * without the LM client is always turned away at login ({@link #rejectWithoutClient}), and a client
 * whose hello names a different LM version is disconnected ({@link #helloVersionMismatch}). A menu
 * open for a player without the client ({@link #route} returns {@link Route#NO_CLIENT}, the install
 * message) only happens if something bypassed the login gate. A menu goes here or nowhere.
 *
 * <p>Isolation: this class is loaded on the client too. It never names a client class, and it
 * reaches {@link LmGuiNetwork} only inside server-side handler bodies.
 */
public final class LmNativeNetwork {
    private LmNativeNetwork() {}

    public static final ResourceLocation CHANNEL_ID =
            new ResourceLocation(AdaptiveDifficultyMod.MOD_ID, LmNativeProtocol.CHANNEL_PATH);

    /** Where one menu goes. */
    public enum Route {
        /** The LM client draws it. */
        NATIVE,
        /** LM client without a widget this menu needs: tell the player to update instead. */
        REFUSE,
        /**
         * 4.8.2: no LM client: the install message, no menu. The KaiPath bridge route ({@code BRIDGE}) is gone.
         * 4.8.6: the login gate turns every such player away, so this is only the defensive answer for a
         * player who got past it.
         */
        NO_CLIENT
    }

    private static SimpleChannel channel;
    private static volatile Consumer<GuiOpenPacket> clientOpener;
    private static volatile Consumer<NativePrefsPacket> clientPrefs;
    private static volatile Consumer<NativeHudPacket> clientHud;
    private static volatile Consumer<GuiModelSyncPacket> clientModelSync;
    private static final Map<UUID, Set<String>> FEATURES = new ConcurrentHashMap<>();
    private static final Map<UUID, String> CLIENT_VERSION = new ConcurrentHashMap<>();

    /** Server: register the channel. Safe to call twice. */
    public static void register() {
        register(null);
    }

    /**
     * Register the channel (once per game). The client passes the callback that opens a menu; it runs
     * on the client main thread.
     */
    public static synchronized void register(Consumer<GuiOpenPacket> opener) {
        if (opener != null) {
            clientOpener = opener;
        }
        if (channel != null) {
            return;
        }
        SimpleChannel ch = NetworkRegistry.newSimpleChannel(
                CHANNEL_ID,
                () -> LmNativeProtocol.PROTOCOL_VERSION,
                NetworkRegistry.acceptMissingOr(LmNativeProtocol.PROTOCOL_VERSION),
                NetworkRegistry.acceptMissingOr(LmNativeProtocol.PROTOCOL_VERSION));
        ch.messageBuilder(GuiOpenPacket.class, LmNativeProtocol.MSG_OPEN, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GuiOpenPacket::encode)
                .decoder(GuiOpenPacket::decode)
                .consumerMainThread(LmNativeNetwork::onClientOpen)
                .add();
        ch.messageBuilder(GuiActionPacket.class, LmNativeProtocol.MSG_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(GuiActionPacket::encode)
                .decoder(GuiActionPacket::decode)
                .consumerNetworkThread(LmNativeNetwork::onServerAction)
                .add();
        ch.messageBuilder(NativeHelloPacket.class, LmNativeProtocol.MSG_HELLO, NetworkDirection.PLAY_TO_SERVER)
                .encoder(NativeHelloPacket::encode)
                .decoder(NativeHelloPacket::decode)
                .consumerNetworkThread(LmNativeNetwork::onServerHello)
                .add();
        // 4.7.62: the player's menu look, only to clients whose hello listed menuSkins.
        ch.messageBuilder(NativePrefsPacket.class, LmNativeProtocol.MSG_PREFS, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(NativePrefsPacket::encode)
                .decoder(NativePrefsPacket::decode)
                .consumerMainThread(LmNativeNetwork::onClientPrefs)
                .add();
        // 4.7.72: native HUD elements, only to clients whose hello listed hud.
        ch.messageBuilder(NativeHudPacket.class, LmNativeProtocol.MSG_HUD, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(NativeHudPacket::encode)
                .decoder(NativeHudPacket::decode)
                .consumerMainThread(LmNativeNetwork::onClientHud)
                .add();
        // 4.8.2: the equipped body-parts world sync (was bridge message 3), only to clients whose hello listed
        // bodyPartsSync. Same payload as the bridge's GuiModelSyncPacket.
        ch.messageBuilder(GuiModelSyncPacket.class, LmNativeProtocol.MSG_MODEL_SYNC, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GuiModelSyncPacket::encode)
                .decoder(GuiModelSyncPacket::decode)
                .consumerMainThread(LmNativeNetwork::onClientModelSync)
                .add();
        channel = ch;
        AdaptiveDifficultyMod.LOGGER.info(
                "[{}] native menu channel {} protocol={} (msg0 open S>C, msg1 action C>S, msg2 hello C>S, msg3 look S>C,"
                        + " msg4 hud S>C, msg5 body parts S>C)",
                AdaptiveDifficultyMod.MOD_ID, CHANNEL_ID, LmNativeProtocol.PROTOCOL_VERSION);
    }

    // ------------------------------------------------------------------ client side (no client classes)

    private static void onClientOpen(GuiOpenPacket msg, Supplier<NetworkEvent.Context> ctx) {
        Consumer<GuiOpenPacket> opener = clientOpener;
        if (opener != null && msg != null) {
            opener.accept(msg);
        }
        ctx.get().setPacketHandled(true);
    }

    /** Client: true when the server's Forge handshake listed LM and this channel. */
    public static boolean serverHasChannel(Connection connection) {
        return channel != null && handshakeHasLm(connection);
    }

    /** Client: send a click (byte-identical to a bridge GuiActionPacket). */
    public static void sendAction(String screenId, String actionId, String argsJson) {
        if (channel == null) {
            // 4.8.12 (D): never drop a tap silently - say which one never left the client.
            com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.LOGGER.error(
                    "[{}] menu tap not sent: the LM network channel is not registered (screenId={} actionId={})",
                    com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod.MOD_ID, screenId, actionId);
            return;
        }
        channel.sendToServer(new GuiActionPacket(screenId, actionId, argsJson));
    }

    /** Client: tell the server this client draws menus natively, and what it draws. */
    public static void sendHello(String clientVersion) {
        if (channel != null) {
            channel.sendToServer(new NativeHelloPacket(clientVersion,
                    LmNativeProtocol.clientFeaturesJson(LmNativeProtocol.clientDrawsForms(),
                            LmNativeProtocol.clientDrawsBodyParts())));
        }
    }

    // ------------------------------------------------------------------ server side

    /** Client: where the menu look goes (the LM client's MenuLook). */
    public static void onPrefs(Consumer<NativePrefsPacket> consumer) {
        clientPrefs = consumer;
    }

    /** Client: where HUD elements go (the LM client's HudOverlay). */
    public static void onHud(Consumer<NativeHudPacket> consumer) {
        clientHud = consumer;
    }

    private static void onClientHud(NativeHudPacket msg, Supplier<NetworkEvent.Context> ctx) {
        Consumer<NativeHudPacket> c = clientHud;
        if (c != null && msg != null) {
            c.accept(msg);
        }
        ctx.get().setPacketHandled(true);
    }

    /** Client: where body-parts world syncs go (the LM client's BodyPartPreview). */
    public static void onModelSync(Consumer<GuiModelSyncPacket> consumer) {
        clientModelSync = consumer;
    }

    private static void onClientModelSync(GuiModelSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        Consumer<GuiModelSyncPacket> c = clientModelSync;
        if (c != null && msg != null) {
            c.accept(msg);
        }
        ctx.get().setPacketHandled(true);
    }

    private static void onClientPrefs(NativePrefsPacket msg, Supplier<NetworkEvent.Context> ctx) {
        Consumer<NativePrefsPacket> c = clientPrefs;
        if (c != null && msg != null) {
            c.accept(msg);
        }
        ctx.get().setPacketHandled(true);
    }

    private static void onServerAction(GuiActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        // Log, then dispatch on the main thread.
        LmGuiNetwork.handleGuiAction(msg, ctx);
    }

    /*
     * 4.8.7 (D): no DUK agent exemption is needed here. The hello (and its version check) runs only when a real network
     * packet arrives from a connected client; a DUK agent is a server-side player that never sends one. The only gate an
     * agent can meet is the login gate, rejectWithoutClient, which exempts it.
     */
    private static void onServerHello(NativeHelloPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        ServerPlayer sender = context.getSender();
        if (sender != null && msg != null) {
            Set<String> features = LmNativeProtocol.parseFeatures(msg.featuresJson());
            FEATURES.put(sender.m_20148_(), features);
            CLIENT_VERSION.put(sender.m_20148_(), msg.clientVersion());
            LmLog.event("[{}] native client hello player={} lmClient={} server={} features={}",
                    AdaptiveDifficultyMod.MOD_ID, sender.m_7755_().getString(), msg.clientVersion(),
                    AdaptiveDifficultyMod.VERSION, features);
            // 4.8.6: belt and braces behind the login gate: a client on another LM version is sent away.
            if (helloVersionMismatch(msg.clientVersion())) {
                String clientVersion = msg.clientVersion();
                context.enqueueWork(() -> rejectVersionMismatch(sender, clientVersion));
                context.setPacketHandled(true);
                return;
            }
            // 4.7.62: the client draws in the player's skin from the first menu on.
            context.enqueueWork(() -> sendPrefs(sender));
            // 4.7.87: login notices that waited to learn whether this client takes the HUD.
            context.enqueueWork(() -> com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.helloArrived(sender));
            // 4.8.2: the first body-parts world sync, once the client said it takes message 5.
            context.enqueueWork(() -> LmGuiNetwork.onClientAdvertisement(sender));
        }
        context.setPacketHandled(true);
    }

    /**
     * True when this player's client has the LM client: its Forge login handshake listed the
     * {@code legacymechanics} mod and the {@code legacymechanics:native_ui} channel.
     *
     * <p>Only the handshake counts. Forge's channel "remote present" check also trusts the
     * {@code minecraft:register} list, and a KaiPath-only client can carry LM channel names there
     * (4.7.58 test: it routed a KaiPath-only player's menus to a channel it does not have).
     */
    public static boolean hasNativeClient(ServerPlayer player) {
        if (player == null || channel == null) {
            return false;
        }
        return handshakeHasLm(LmGuiNetwork.connectionOf(player));
    }

    /** The Forge handshake data of {@code connection} lists the LM mod and the native channel. */
    static boolean handshakeHasLm(Connection connection) {
        if (connection == null) {
            return false;
        }
        try {
            ConnectionData data = NetworkHooks.getConnectionData(connection);
            return data != null && data.getChannels().containsKey(CHANNEL_ID)
                    && data.getModList().contains(AdaptiveDifficultyMod.MOD_ID);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** What the player's LM client said it draws (the protocol-1 list until its hello arrives). */
    public static Set<String> features(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null ? f : LmNativeProtocol.parseFeatures("");
    }

    /** 4.7.87: this player's LM client hello has arrived (its feature list is known). */
    public static boolean helloArrived(ServerPlayer player) {
        return player != null && FEATURES.containsKey(player.m_20148_());
    }

    /** LM client version from the hello, or "" before it arrives. */
    public static String clientVersion(ServerPlayer player) {
        String v = player == null ? null : CLIENT_VERSION.get(player.m_20148_());
        return v == null ? "" : v;
    }

    /** Where this menu goes for this player: the native channel, or a chat message instead. */
    public static Route route(ServerPlayer player, GuiOpenPacket packet) {
        boolean nativeClient = hasNativeClient(player);
        Set<String> supported = features(player);
        LmNativeProtocol.Needs needs = nativeClient
                ? LmNativeProtocol.analyze(packet, id -> isOnline(player, id))
                : new LmNativeProtocol.Needs(Set.of(), Set.of());
        Route r = decide(nativeClient, needs, supported);
        if (nativeClient && !needs.metBy(supported)) {
            LmLog.event("[{}] native menu gap player={} screen={} page={} missing={} route={}",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), packet.screenId(), packet.pageId(),
                    needs.missing(supported), r);
        }
        return r;
    }

    /**
     * The routing rule, without a live player (the boot self-test checks every branch). 4.8.2: there is no
     * KaiPath bridge any more.
     * <ul>
     *   <li>no LM client: {@link Route#NO_CLIENT} (the install message; defensive only, 4.8.6: the login gate
     *       always turns such a player away);
     *   <li>LM client that draws everything the menu uses: native;
     *   <li>LM client missing only a preview hint: native (the base figure still draws);
     *   <li>LM client missing a widget: refused with a plain "update the mod" message, never half a menu.
     * </ul>
     */
    public static Route decide(boolean nativeClient, LmNativeProtocol.Needs needs, Set<String> supported) {
        if (!nativeClient) {
            return Route.NO_CLIENT;
        }
        if (needs.metBy(supported)) {
            return Route.NATIVE;
        }
        return needs.hardMetBy(supported) ? Route.NATIVE : Route.REFUSE;
    }

    private static boolean isOnline(ServerPlayer viewer, UUID id) {
        try {
            return viewer.m_20194_() != null && viewer.m_20194_().m_6846_().m_11259_(id) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Server: send one menu on the native channel. */
    public static void sendOpen(ServerPlayer player, GuiOpenPacket packet) {
        if (channel != null && player != null && packet != null) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** True when this player's LM client said it takes message 3 (menu skins). */
    public static boolean takesPrefs(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_MENU_SKINS);
    }

    /** 4.7.66: this player's LM client edits a custom skin (many fields per click, live swatch). */
    public static boolean takesCustomSkin(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_CUSTOM_SKIN);
    }

    /** 4.7.71: this player's LM client takes the navigation layer (history Back, breadcrumbs, hub search). */
    public static boolean takesNav(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_NAV);
    }

    /** 4.7.72: this player's LM client draws the native HUD (message 4). */
    public static boolean takesHud(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_HUD);
    }

    /** Server: send one HUD element (callers check {@link #takesHud} first; {@code LmHud} does). */
    public static void sendHud(ServerPlayer player, NativeHudPacket packet) {
        if (channel != null && player != null && packet != null && takesHud(player)) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /**
     * 4.8.2: this player's LM client draws text fields (protocol-1 feature {@code textInput}; every LM client has
     * it). Replaces the KaiPath-era {@code UltraClientFeatures.hasTextInput}. False for a player without the LM
     * client (a UI-probe stand-in), so such pages build their no-typing variant as before.
     */
    public static boolean takesTextInput(ServerPlayer player) {
        return hasNativeClient(player) && features(player).contains("textInput");
    }

    /** 4.8.2: this player's LM client draws equipped body parts in the world (message 5). Hello-only. */
    public static boolean takesModelSync(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_BODY_PARTS_SYNC);
    }

    /** Server: send one body-parts world sync (callers check {@link #takesModelSync} on the recipient). */
    public static void sendModelSync(ServerPlayer player, GuiModelSyncPacket packet) {
        if (channel != null && player != null && packet != null && takesModelSync(player)) {
            channel.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** 4.7.68: this player's LM client draws pictures in a page's body (the dojo upgrade previews). */
    public static boolean takesPictures(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(LmNativeProtocol.FEATURE_PICTURES);
    }

    /** 4.7.66: this player's LM client draws the color wheel. */
    public static boolean takesColorWheel(ServerPlayer player) {
        Set<String> f = player == null ? null : FEATURES.get(player.m_20148_());
        return f != null && f.contains(com.dbzlegacy.adaptivedifficulty.gui.ultra.ColorWheel.FEATURE);
    }

    /**
     * Server: send the player's menu look to their LM client (no-op for a client that cannot take it). The skin
     * string is the preset id, or for Custom the palette token (4.7.66, {@code MenuSkins.customToken}): the same
     * message 3 wire, so an LM client before 4.7.66 reads an unknown id and draws Saiyan Royal.
     */
    public static void sendPrefs(ServerPlayer player) {
        if (channel == null || player == null || !takesPrefs(player)) {
            return;
        }
        com.dbzlegacy.adaptivedifficulty.gui.ultra.MenuPrefs.Prefs p =
                com.dbzlegacy.adaptivedifficulty.gui.ultra.MenuPrefs.get(player);
        channel.send(PacketDistributor.PLAYER.with(() -> player),
                new NativePrefsPacket(p.skinOrDefault().id(), p.backgrounds(), p.lite()));
    }

    /** Forget the per-session hello (logout). */
    public static void clear(ServerPlayer player) {
        if (player != null) {
            FEATURES.remove(player.m_20148_());
            CLIENT_VERSION.remove(player.m_20148_());
            com.dbzlegacy.adaptivedifficulty.gui.ultra.LmHud.forget(player);
            com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraHubScreens.forgetDraft(player);
        }
    }

    /**
     * Plain-language reason shown when the login gate turns a player away, and (4.8.2) in chat when a
     * player without the LM client somehow opens a menu (4.8.6: only after a gate bypass).
     */
    public static String requiredClientMessage() {
        return "This server needs the Legacy Mechanics client mod. Add LegacyMechanics-"
                + AdaptiveDifficultyMod.VERSION + ".jar to your mods folder, then join again.";
    }

    /**
     * The login gate: true when a login must be turned away. 4.8.6: unconditional, there is no
     * {@code requireLmClient} toggle any more. Pure, so the boot self-test pins it.
     */
    public static boolean mustReject(boolean hasLmClient) {
        return !hasLmClient;
    }

    /** 4.8.7 (D): DUK's own agent check, called reflectively (LM never imports DUK code). */
    static final String DUK_AGENTS_CLASS = "com.dmzlegacy.ultimatekey.agent.Agents";
    static final String DUK_IS_AGENT_METHOD = "isAgent";
    /** The resolved {@code Agents.isAgent(Entity)}; null until the first lookup. */
    private static volatile java.lang.reflect.Method dukIsAgent;
    /** True once a lookup failed (DUK absent or changed), so the gate never retries the lookup per login. */
    private static volatile boolean dukLookupFailed;

    /**
     * 4.8.7 (D): true when {@code player} is a DUK agent, by DUK's own {@code Agents.isAgent(Entity)} (today exactly
     * is it an AgentPlayer). Not {@code instanceof FakePlayer}: DUK's AgentPlayer extends ServerPlayer directly, so that
     * check misses every agent. Any failure (DUK absent, method missing, the call throws) answers false, so an agent that
     * cannot be detected is turned away exactly as before 4.8.7. A real network login is never an AgentPlayer (Forge
     * builds that player from the handshake), so this cannot open the gate to a client.
     */
    public static boolean isDukAgent(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        java.lang.reflect.Method m = dukIsAgentMethod();
        if (m == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(null, player));
        } catch (Throwable t) {
            return false;
        }
    }

    /** The cached {@code Agents.isAgent(Entity)}, or null when DUK is absent or the method is not there. */
    static java.lang.reflect.Method dukIsAgentMethod() {
        java.lang.reflect.Method m = dukIsAgent;
        if (m != null || dukLookupFailed) {
            return m;
        }
        try {
            m = Class.forName(DUK_AGENTS_CLASS).getMethod(DUK_IS_AGENT_METHOD, net.minecraft.world.entity.Entity.class);
            if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.getReturnType() != boolean.class) {
                dukLookupFailed = true;
                return null;
            }
            dukIsAgent = m;
            return m;
        } catch (Throwable t) {
            dukLookupFailed = true;
            return null;
        }
    }

    /**
     * Disconnect a player whose Forge login handshake lacks the LM client, with the install message.
     * Returns true when the player was turned away. 4.8.6: always on, no toggle. It stays next to
     * {@code displayTest = "MATCH_VERSION"} because displayTest never reaches a login: the gate stops real players
     * without the LM client. 4.8.7 (D): DUK agents pass it (a server-side agent has no client to mismatch; it fires
     * the login event but never does the Forge network handshake). Every other player without the handshake, Forge
     * FakePlayers included, is still turned away.
     */
    public static boolean rejectWithoutClient(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        if (isDukAgent(player)) {
            AdaptiveDifficultyMod.LOGGER.info("[{}] LM client required: exempting DUK agent {} (no LM client)",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString());
            return false;
        }
        if (!mustReject(hasNativeClient(player))) {
            return false;
        }
        AdaptiveDifficultyMod.LOGGER.info("[{}] LM client required: turning away {} (no LM client)",
                AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString());
        try {
            player.f_8906_.m_9942_(Component.m_237113_(requiredClientMessage()));
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] LM client required: disconnect failed for {}",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), t);
        }
        return true;
    }

    /**
     * 4.8.6: true when a hello names an LM client version other than this server's. A blank version (no hello
     * data) is not a mismatch. Pure, so the boot self-test pins it.
     */
    public static boolean helloVersionMismatch(String clientVersion) {
        return clientVersion != null && !clientVersion.isBlank()
                && !clientVersion.trim().equals(AdaptiveDifficultyMod.VERSION);
    }

    /** 4.8.6: the disconnect text for a client on another LM version: both versions, then the install line. */
    public static String versionMismatchMessage(String clientVersion) {
        return "Your Legacy Mechanics client is version " + clientVersion + ", but this server runs version "
                + AdaptiveDifficultyMod.VERSION + ". Add LegacyMechanics-" + AdaptiveDifficultyMod.VERSION
                + ".jar to your mods folder (remove the old one), then join again.";
    }

    /** 4.8.6: disconnect a player whose hello named a different LM client version. */
    static void rejectVersionMismatch(ServerPlayer player, String clientVersion) {
        if (player == null) {
            return;
        }
        AdaptiveDifficultyMod.LOGGER.info("[{}] LM client version mismatch: turning away {} (client {} server {})",
                AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), clientVersion, AdaptiveDifficultyMod.VERSION);
        try {
            player.f_8906_.m_9942_(Component.m_237113_(versionMismatchMessage(clientVersion)));
        } catch (Throwable t) {
            AdaptiveDifficultyMod.LOGGER.warn("[{}] LM client version mismatch: disconnect failed for {}",
                    AdaptiveDifficultyMod.MOD_ID, player.m_7755_().getString(), t);
        }
    }
}
