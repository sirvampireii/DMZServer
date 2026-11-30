package com.dbzlegacy.adaptivedifficulty.data;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.7 (A): the join notice. At the first login after LM updates, one clickable chat line ("Legacy Mechanics
 * updated to 4.8.7 - see what's new") a few seconds after the player joins; the click runs {@code /lm changelog}.
 * Never a menu: nothing here sends a menu packet (the 4.8.6 Part F rule, MenuRefresh.keep: a menu the player did not
 * open never pops up).
 *
 * <p>The last version a player was told about lives in their LM record ({@link LmPlayerStore}, key {@value #KEY}),
 * per account. It is written when the line is sent, so the line shows once per release and never again until a newer
 * release ships. Staff: {@code /lm changelog notice <player>} re-sends it, {@code /lm changelog forget <player>} clears
 * the record so it shows at the next login.
 */
public final class ChangelogNotice {
    private ChangelogNotice() {}

    public static final String KEY = "lm_changelog_seen_version";
    /** The command the line's click runs. */
    public static final String COMMAND = "/lm changelog";

    /** Players waiting for their notice: when it is due (epoch ms). */
    private static final Map<UUID, Long> DUE = new ConcurrentHashMap<>();
    /** The last line sent to each player this boot (the UI probe reads it). */
    private static final Map<UUID, Component> SENT = new ConcurrentHashMap<>();

    /** Pure rule: a player who saw nothing yet, or an older version, gets the notice; same or newer: nothing. */
    public static boolean shouldNotify(String seen, String current) {
        if (seen == null || seen.isBlank()) {
            return true;
        }
        return UltraVersion.compare(seen, current) < 0;
    }

    /** The version this player was last told about, or "" when never. */
    public static String seen(UUID account) {
        return account == null ? "" : LmPlayerStore.getString(LmPlayerStore.root(account), KEY, "");
    }

    /**
     * Login ({@code DifficultyEvents.onLogin}, after the LM client gate). Real players only, keyed on the LM client
     * ({@code hasNativeClient}), not on passing the gate: DUK agents pass the gate (4.8.7 D) but have no client to show
     * the line on, so nothing is queued or written for them. Turned-away logins never
     * reach it): queue the line when this account has not seen this version. Only a chat line is ever queued.
     */
    public static void onLogin(ServerPlayer player) {
        if (player == null || !com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork.hasNativeClient(player)) {
            return;
        }
        DifficultyConfig cfg = DifficultyConfig.get();
        if (cfg == null || !cfg.changelogEnabled || !cfg.changelogJoinNotice) {
            return;
        }
        if (!shouldNotify(seen(player.m_20148_()), AdaptiveDifficultyMod.VERSION)) {
            return;
        }
        long delay = Math.max(0, Math.min(600, cfg.changelogNoticeDelaySeconds)) * 1000L;
        DUE.put(player.m_20148_(), System.currentTimeMillis() + delay);
    }

    /** Logout: a queued line is dropped (the record is unchanged, so it shows at the next login). */
    public static void onLogout(ServerPlayer player) {
        if (player != null) {
            DUE.remove(player.m_20148_());
        }
    }

    /** True while the player's line is queued. */
    public static boolean pending(UUID account) {
        return account != null && DUE.containsKey(account);
    }

    /** Server tick (once a second): send every line that is due. */
    public static void pulse(MinecraftServer server) {
        pulse(server, System.currentTimeMillis());
    }

    /** {@link #pulse(MinecraftServer)} at a given time (the probe runs the clock forward). */
    public static void pulse(MinecraftServer server, long now) {
        if (server == null || DUE.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Long> e : new ArrayList<>(DUE.entrySet())) {
            if (e.getValue() > now) {
                continue;
            }
            DUE.remove(e.getKey());
            ServerPlayer p = server.m_6846_().m_11259_(e.getKey());
            if (p != null) {
                send(p);
            }
        }
    }

    /** The line itself: what changed, with a click that runs {@link #COMMAND} and a hover naming it. */
    public static Component line(String version) {
        DifficultyConfig cfg = DifficultyConfig.get();
        String text = cfg == null || cfg.changelogNoticeText == null || cfg.changelogNoticeText.isBlank()
                ? DifficultyConfig.DEFAULT_CHANGELOG_NOTICE : cfg.changelogNoticeText;
        text = UltraStyle.wireText(text.replace("{version}", version == null ? "" : version));
        // The whole line is the link (one clickable line, DUK's shape).
        MutableComponent line = Component.m_237113_(UltraStyle.GOLD + text + UltraStyle.GREEN + " [Open]");
        line.m_6270_(Style.f_131099_
                .m_131142_(new ClickEvent(ClickEvent.Action.RUN_COMMAND, COMMAND))
                .m_131144_(new HoverEvent(HoverEvent.Action.f_130831_,
                        Component.m_237113_("Click to see what changed (runs " + COMMAND + ")"))));
        return line;
    }

    /** Send the line now and mark this version seen (written at once, so a crash or relog right after keeps it). */
    public static void send(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Component c = line(AdaptiveDifficultyMod.VERSION);
        player.m_213846_(c);
        SENT.put(player.m_20148_(), c);
        markSeen(player.m_20148_(), AdaptiveDifficultyMod.VERSION);
    }

    public static void markSeen(UUID account, String version) {
        if (account == null) {
            return;
        }
        LmPlayerStore.root(account).m_128359_(KEY, version == null ? "" : version);
        LmPlayerStore.flush(account);
    }

    /** {@code /lm changelog forget}: clear the record so the line shows at the next login. */
    public static void forget(UUID account) {
        if (account == null) {
            return;
        }
        LmPlayerStore.root(account).m_128473_(KEY);
        LmPlayerStore.flush(account);
        DUE.remove(account);
    }

    /** The last line sent to this player this boot, or null (the UI probe). */
    public static Component lastSent(UUID account) {
        return account == null ? null : SENT.get(account);
    }

    /** Boot self-test of the pure rule and the line's click. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<>();
        String v = AdaptiveDifficultyMod.VERSION;
        if (!shouldNotify(null, v) || !shouldNotify("", v) || !shouldNotify("4.8.6", "4.8.7")
                || !shouldNotify("4.8.10", "4.8.11") || shouldNotify(v, v) || shouldNotify("4.8.8", "4.8.7")
                || shouldNotify("4.8.10", "4.8.9")) {
            bad.add("changelog notice: missing or older version notifies, same or newer does not");
        }
        if (!DifficultyConfig.DEFAULT_CHANGELOG_NOTICE.contains("{version}")) {
            bad.add("changelog notice: the default text names the version");
        }
        return bad;
    }
}
