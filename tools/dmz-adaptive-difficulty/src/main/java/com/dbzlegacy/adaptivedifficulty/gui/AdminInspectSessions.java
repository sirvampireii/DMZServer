package com.dbzlegacy.adaptivedifficulty.gui;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraStyle;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Staff inspect: viewer (admin) UUID → subject UUID. Ultra panels paint and apply actions on the
 * subject while the admin keeps the GUI open ({@link com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui}
 * resolves the subject; packets still go to the viewer).
 *
 * <p>4.8.15: a session is checked on every resolution. It ends (the viewer acts on themselves again, and the drop
 * is logged) when the viewer is no longer staff, when the subject is offline, or {@link #TTL_MS} after it started.
 * Logout of either side clears it ({@code DifficultyEvents.onLogout} → {@link #clearAllInvolving}).
 */
public final class AdminInspectSessions {
    /** 4.8.15: a session lasts at most 30 minutes from its start. */
    public static final long TTL_MS = 30L * 60L * 1000L;

    private record Session(UUID subject, long startedAt) {}

    private static final Map<UUID, Session> VIEWER_TO_SUBJECT = new ConcurrentHashMap<>();

    private AdminInspectSessions() {}

    public static void set(UUID viewerId, UUID subjectId) {
        if (viewerId == null || subjectId == null) {
            return;
        }
        if (viewerId.equals(subjectId)) {
            VIEWER_TO_SUBJECT.remove(viewerId);
            return;
        }
        VIEWER_TO_SUBJECT.put(viewerId, new Session(subjectId, System.currentTimeMillis()));
    }

    public static void clear(UUID viewerId) {
        if (viewerId != null) {
            VIEWER_TO_SUBJECT.remove(viewerId);
        }
    }

    /** Ends every session where this player is the viewer or the subject (logout of either side). */
    public static void clearAllInvolving(UUID playerId) {
        if (playerId == null) {
            return;
        }
        VIEWER_TO_SUBJECT.remove(playerId);
        VIEWER_TO_SUBJECT.entrySet().removeIf(e -> playerId.equals(e.getValue().subject()));
    }

    /** Raw stored subject (no checks); prefer {@link #resolveSubject}. */
    public static UUID subjectId(UUID viewerId) {
        Session s = viewerId == null ? null : VIEWER_TO_SUBJECT.get(viewerId);
        return s == null ? null : s.subject();
    }

    public static boolean isInspecting(UUID viewerId) {
        UUID subject = subjectId(viewerId);
        return subject != null && !subject.equals(viewerId);
    }

    /** Subject for GUI data/actions, or {@code viewer} when not inspecting (or the session just ended). */
    public static ServerPlayer resolveSubject(ServerPlayer viewer) {
        return resolveSubject(viewer, System.currentTimeMillis());
    }

    /** {@link #resolveSubject(ServerPlayer)} at a given time (the expiry check reads {@code nowMs}). */
    public static ServerPlayer resolveSubject(ServerPlayer viewer, long nowMs) {
        if (viewer == null) {
            return null;
        }
        UUID vid = viewer.m_20148_();
        Session session = VIEWER_TO_SUBJECT.get(vid);
        if (session == null || session.subject().equals(vid)) {
            return viewer;
        }
        if (!StaffAccess.isStaff(viewer)) {
            drop(viewer, session, "the viewer is no longer staff");
            return viewer;
        }
        if (nowMs - session.startedAt() >= TTL_MS) {
            drop(viewer, session, "it reached its 30 minute limit");
            return viewer;
        }
        MinecraftServer server = viewer.m_20194_();
        ServerPlayer subject = server == null ? null : server.m_6846_().m_11259_(session.subject());
        if (subject == null) {
            drop(viewer, session, "the inspected player is offline");
            return viewer;
        }
        return subject;
    }

    private static void drop(ServerPlayer viewer, Session session, String why) {
        if (VIEWER_TO_SUBJECT.remove(viewer.m_20148_(), session)) {
            AdaptiveDifficultyMod.LOGGER.info("[{}] staff inspect by {} of {} ended: {}",
                    AdaptiveDifficultyMod.MOD_ID, viewer.m_7755_().getString(), session.subject(), why);
        }
    }

    /**
     * Who performs a GUI action. Staff-only admin ops (reload/syslog/…) always run as the clicking
     * staff member — not the inspect target ({@code StaffAccess} would reject the subject).
     */
    public static ServerPlayer resolveActor(ServerPlayer viewer, String action) {
        if (viewer == null) {
            return null;
        }
        if (action == null || action.isBlank()) {
            return resolveSubject(viewer);
        }
        String a = action.trim().toLowerCase(Locale.ROOT);
        return switch (a) {
            case "admin",
                    "reload",
                    "reloadconfig",
                    "syslog",
                    "guitest_ack" -> viewer;
            default -> resolveSubject(viewer);
        };
    }

    /** Banner for Ultra body copy while inspecting, or null when not inspecting. */
    public static String inspectBannerLine(ServerPlayer viewer) {
        if (viewer == null || !isInspecting(viewer.m_20148_())) {
            return null;
        }
        ServerPlayer subject = resolveSubject(viewer);
        if (subject == null || subject.m_20148_().equals(viewer.m_20148_())) {
            return null;
        }
        return UltraStyle.YELLOW
                + "Inspecting "
                + UltraStyle.VALUE
                + subject.m_7755_().getString()
                + UltraStyle.YELLOW
                + " - edits apply to them";
    }
}
