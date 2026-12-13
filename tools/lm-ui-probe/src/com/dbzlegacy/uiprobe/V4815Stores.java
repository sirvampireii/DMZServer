package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.character.CharacterServicesConfig;
import com.dbzlegacy.adaptivedifficulty.character.CharacterServicesStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.event.DifficultyEvents;
import com.dbzlegacy.adaptivedifficulty.gui.AdminInspectSessions;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * LM 4.8.15 probe (test only), fixes 5, 6 and 8 of the audit brief.
 *
 * <ul>
 *   <li>INSPECT: staff inspect resolves to the subject while the viewer is staff; a demoted viewer resolves to
 *       themselves (session dropped, actions run as the viewer); the session ends after 30 minutes; LM's real logout
 *       handler clears it for a viewer or a subject logout.</li>
 *   <li>STORE: a damaged dojos.json is moved aside with a timestamp (bytes kept), the staff reload reports the
 *       failure and keeps the loaded dojos, the good data is written back; a store that failed its first load (a
 *       fresh instance, as at boot) writes nothing at shutdown until something changes; the same for sparring.json.
 *       Saves leave no temp file behind.</li>
 *   <li>COOLDOWN: a race/class cooldown set and saved by the periodic pulse is still there after a simulated
 *       restart (a fresh store loads the file), with the right time left.</li>
 * </ul>
 *
 * Lines: {@code V4815 STORES <AREA> <what>: PASS|FAIL | detail}. Files, op status and store state are put back.
 */
public final class V4815Stores {
    private V4815Stores() {}

    private static Consumer<String> note;
    private static ServerPlayer player;

    public static void run(ServerPlayer p, Consumer<String> out) {
        player = p;
        note = out;
        try {
            inspect();
        } catch (Throwable t) {
            fail("INSPECT", t);
        }
        try {
            dojo();
        } catch (Throwable t) {
            fail("STORE", t);
        }
        try {
            spar();
        } catch (Throwable t) {
            fail("STORE", t);
        }
        try {
            cooldowns();
        } catch (Throwable t) {
            fail("COOLDOWN", t);
        }
    }

    // ------------------------------------------------------------------ fix 5: inspect sessions

    private static void inspect() throws Exception {
        MinecraftServer server = player.m_20194_();
        var pl = server.m_6846_();
        ServerPlayer subject = fake("V4815Subject");
        online(server, subject, true);
        boolean wasOp = pl.m_11303_(player.m_36316_());
        try {
            if (!wasOp) {
                pl.m_5749_(player.m_36316_());
            }
            UUID me = player.m_20148_();
            AdminInspectSessions.set(me, subject.m_20148_());
            ServerPlayer got = AdminInspectSessions.resolveSubject(player);
            String banner = AdminInspectSessions.inspectBannerLine(player);
            line("INSPECT", "staff inspect resolves to the subject and shows the Inspecting banner",
                    StaffAccess.isStaff(player) && got == subject && banner != null && banner.contains("Inspecting"),
                    "staff=" + StaffAccess.isStaff(player) + " got=" + name(got));

            long now = System.currentTimeMillis();
            ServerPlayer early = AdminInspectSessions.resolveSubject(player, now + AdminInspectSessions.TTL_MS - 60_000L);
            ServerPlayer late = AdminInspectSessions.resolveSubject(player, now + AdminInspectSessions.TTL_MS + 1_000L);
            line("INSPECT", "a session still works at 29 minutes and ends at 30 (the viewer acts on themselves)",
                    early == subject && late == player && AdminInspectSessions.subjectId(me) == null,
                    "29m=" + name(early) + " 30m=" + name(late) + " left=" + AdminInspectSessions.subjectId(me));

            AdminInspectSessions.set(me, subject.m_20148_());
            pl.m_5750_(player.m_36316_());
            boolean staffNow = StaffAccess.isStaff(player);
            ServerPlayer demoted = AdminInspectSessions.resolveSubject(player);
            ServerPlayer actor = AdminInspectSessions.resolveActor(player, "coins_spend");
            line("INSPECT", "a viewer who is no longer staff resolves to themselves; the session is dropped and actions"
                            + " run as the viewer", !staffNow && demoted == player && actor == player
                            && AdminInspectSessions.subjectId(me) == null && AdminInspectSessions.inspectBannerLine(player) == null,
                    "staff=" + staffNow + " got=" + name(demoted) + " actor=" + name(actor));
            pl.m_5749_(player.m_36316_());
            ServerPlayer back = AdminInspectSessions.resolveSubject(player);
            line("INSPECT", "after re-op the old session stays ended (a new inspect is needed)", back == player, name(back));

            // Logout: LM's real handler, called directly (posting on the whole bus reaches other mods' handlers that
            // expect a network channel; a fake player has none).
            ServerPlayer viewer = fake("V4815Viewer");
            AdminInspectSessions.set(viewer.m_20148_(), subject.m_20148_());
            new DifficultyEvents().onLogout(new PlayerEvent.PlayerLoggedOutEvent(viewer));
            boolean viewerGone = AdminInspectSessions.subjectId(viewer.m_20148_()) == null;
            ServerPlayer subject2 = fake("V4815Subject2");
            AdminInspectSessions.set(viewer.m_20148_(), subject2.m_20148_());
            AdminInspectSessions.set(me, subject2.m_20148_());
            new DifficultyEvents().onLogout(new PlayerEvent.PlayerLoggedOutEvent(subject2));
            boolean subjectGone = AdminInspectSessions.subjectId(viewer.m_20148_()) == null
                    && AdminInspectSessions.subjectId(me) == null;
            line("INSPECT", "the logout handler ends inspect when the viewer logs out, and every session on a subject"
                    + " who logs out", viewerGone && subjectGone, "viewer=" + viewerGone + " subject=" + subjectGone);
        } finally {
            AdminInspectSessions.clear(player.m_20148_());
            if (wasOp && !pl.m_11303_(player.m_36316_())) {
                pl.m_5749_(player.m_36316_());
            } else if (!wasOp && pl.m_11303_(player.m_36316_())) {
                pl.m_5750_(player.m_36316_());
            }
            online(server, subject, false);
        }
    }

    // ------------------------------------------------------------------ fix 6: damaged store files

    private static final byte[] BROKEN = "{\"dojos\": {\"x\": {\"name\": \"half a fi".getBytes(StandardCharsets.UTF_8);

    private static void dojo() throws Exception {
        DojoStore store = DojoStore.get();
        Path file = DojoStore.path();
        store.markDirty();
        store.save();
        byte[] good = Files.readAllBytes(file);
        int dojos = store.dojos.size();
        List<Path> before = quarantined(file);
        try {
            line("STORE", "dojos.json is saved through a temp file and rename (no temp file left, file parses)",
                    !Files.exists(file.resolveSibling("dojos.json.tmp")) && parses(file), good.length + " bytes");

            Files.write(file, BROKEN);
            DojoService.StaffResult r = DojoService.reloadByStaff();
            List<Path> moved = added(file, before);
            boolean kept = moved.size() == 1 && Arrays.equals(Files.readAllBytes(moved.get(0)), BROKEN);
            line("STORE", "staff dojo reload of a damaged dojos.json reports a failure (not \"0 dojos\") and keeps the"
                            + " dojos already loaded", !r.ok() && r.text().contains("Could not read") && !r.text().contains("0 dojos.")
                            && store.dojos.size() == dojos && store.lastLoadFailed(),
                    r.text() + " | dojos " + store.dojos.size() + "/" + dojos);
            line("STORE", "the damaged file is moved aside with a timestamp, its bytes unchanged, and the original path"
                    + " is free", kept && !Files.exists(file) && moved.get(0).getFileName().toString().startsWith("dojos.json.corrupt-"),
                    moved.toString());
            store.saveIfNeeded();
            line("STORE", "the good dojo data still in memory is written back to dojos.json",
                    Files.exists(file) && parses(file) && countDojos(file) == dojos, "file dojos " + (Files.exists(file) ? countDojos(file) : -1));

            // As at boot: a store that has never loaded (fresh instance) meets a damaged file.
            Files.write(file, BROKEN);
            List<Path> before2 = quarantined(file);
            DojoStore fresh = fresh(DojoStore.class);
            boolean loaded = fresh.load();
            List<Path> moved2 = added(file, before2);
            fresh.save();   // what the shutdown save does
            boolean noEmptyWrite = !Files.exists(file);
            line("STORE", "a first load of a damaged dojos.json starts empty and the shutdown save writes nothing over"
                            + " the path", !loaded && fresh.dojos.isEmpty() && moved2.size() == 1 && noEmptyWrite
                            && Arrays.equals(Files.readAllBytes(moved2.get(0)), BROKEN),
                    "loaded=" + loaded + " moved=" + moved2 + " fileAfterSave=" + Files.exists(file));
            fresh.markDirty();
            fresh.save();
            line("STORE", "once something changes, that store saves normally again", Files.exists(file) && parses(file), "");
        } finally {
            Files.write(file, good);
            for (Path q : added(file, before)) {
                Files.deleteIfExists(q);
            }
            store.load();
        }
    }

    private static void spar() throws Exception {
        SparStore store = SparStore.get();
        Path file = SparStore.path();
        store.markDirty();
        store.save();
        byte[] good = Files.readAllBytes(file);
        List<Path> before = quarantined(file);
        try {
            line("STORE", "sparring.json is saved through a temp file and rename (no temp file left, file parses)",
                    !Files.exists(file.resolveSibling(file.getFileName() + ".tmp")) && parses(file), good.length + " bytes");
            Files.write(file, BROKEN);
            SparStore fresh = fresh(SparStore.class);
            boolean loaded = fresh.load();
            List<Path> moved = added(file, before);
            fresh.save();
            line("STORE", "a damaged sparring.json is moved aside with its bytes and the shutdown save does not write an"
                            + " empty file over it", !loaded && moved.size() == 1 && !Files.exists(file)
                            && Arrays.equals(Files.readAllBytes(moved.get(0)), BROKEN),
                    "loaded=" + loaded + " moved=" + moved + " fileAfterSave=" + Files.exists(file));
        } finally {
            Files.write(file, good);
            for (Path q : added(file, before)) {
                Files.deleteIfExists(q);
            }
        }
    }

    // ------------------------------------------------------------------ fix 8: character service cooldowns

    private static void cooldowns() throws Exception {
        CharacterServicesStore store = CharacterServicesStore.get();
        String uuid = player.m_20148_().toString();
        CharacterServicesStore.PlayerRecord rec = store.record(uuid);
        long raceWas = rec.lastRaceChangeAt;
        long classWas = rec.lastClassChangeAt;
        long now = System.currentTimeMillis();
        long hourAgo = now - 3_600_000L;
        try {
            rec.lastRaceChangeAt = hourAgo;
            rec.lastClassChangeAt = hourAgo;
            store.markDirty();
            // The periodic pulse (once a minute in the server tick), well past its 60 s spacing.
            store.saveIfNeeded(now + 120_000L);
            CharacterServicesStore restarted = fresh(CharacterServicesStore.class);
            restarted.load();
            CharacterServicesStore.PlayerRecord after = restarted.record(uuid);
            long cd = CharacterServicesConfig.get().raceChange.cooldownMs;
            long left = Math.max(0L, after.lastRaceChangeAt + cd - System.currentTimeMillis());
            line("COOLDOWN", "race and class cooldowns saved by the periodic pulse are still set after a restart, with"
                            + " the right time left", after.lastRaceChangeAt == hourAgo && after.lastClassChangeAt == hourAgo
                            && cd > 3_600_000L && Math.abs(left - (cd - 3_600_000L)) < 60_000L,
                    "race=" + after.lastRaceChangeAt + " want " + hourAgo + " left " + (left / 60_000L) + "m of "
                            + (cd / 60_000L) + "m");
        } finally {
            rec.lastRaceChangeAt = raceWas;
            rec.lastClassChangeAt = classWas;
            store.markDirty();
            store.save();
        }
    }

    // ------------------------------------------------------------------ helpers

    private static <T> T fresh(Class<T> type) throws Exception {
        Constructor<T> c = type.getDeclaredConstructor();
        c.setAccessible(true);
        return c.newInstance();
    }

    private static List<Path> quarantined(Path file) throws Exception {
        String prefix = file.getFileName() + ".corrupt-";
        try (Stream<Path> s = Files.list(file.getParent())) {
            return new ArrayList<>(s.filter(x -> x.getFileName().toString().startsWith(prefix)).toList());
        }
    }

    private static List<Path> added(Path file, List<Path> before) throws Exception {
        List<Path> now = quarantined(file);
        now.removeAll(before);
        return now;
    }

    private static boolean parses(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).isJsonObject();
        } catch (Throwable t) {
            return false;
        }
    }

    private static int countDojos(Path file) {
        try {
            var o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            return o.has("dojos") ? o.getAsJsonObject("dojos").size() : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String name(ServerPlayer p) {
        return p == null ? "null" : p.m_7755_().getString();
    }

    private static ServerPlayer fake(String name) {
        return FakePlayerFactory.get(player.m_284548_(), new GameProfile(
                UUID.nameUUIDFromBytes(("uiprobe:" + name).getBytes(StandardCharsets.UTF_8)), name));
    }

    @SuppressWarnings("unchecked")
    private static void online(MinecraftServer server, ServerPlayer p, boolean on) throws Exception {
        Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11196_");
        f.setAccessible(true);
        List<ServerPlayer> list = (List<ServerPlayer>) f.get(server.m_6846_());
        Field g = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11197_");
        g.setAccessible(true);
        Map<UUID, ServerPlayer> by = (Map<UUID, ServerPlayer>) g.get(server.m_6846_());
        list.remove(p);
        by.remove(p.m_20148_());
        if (on) {
            list.add(p);
            by.put(p.m_20148_(), p);
        }
    }

    private static void fail(String area, Throwable t) {
        Throwable c = t.getCause() == null ? t : t.getCause();
        org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4815 stores " + area, t);
        line(area, "ran to the end", false, c.toString());
    }

    private static void line(String area, String what, boolean ok, String detail) {
        note.accept("V4815 STORES " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
