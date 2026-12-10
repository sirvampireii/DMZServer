package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.AdaptiveDifficultyMod;
import com.dbzlegacy.adaptivedifficulty.config.DifficultyConfig;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogNotice;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraChangelogScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.util.StaffAccess;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.7 probe (test only), part A: the in-game changelog. Lines read
 * {@code V487 CHANGELOG <AREA> <what>: PASS|FAIL | detail}. Pages are opened the way the game opens them: the key's
 * action ({@link UltraGuiActions#dispatch} with {@code page:changelog} and no page arg, as the client sends it), the
 * command (the real dispatcher), menu clicks. The real key press runs on the probe client after the server checks
 * ({@code uikeypress}, answered with {@code uikeyrec}). The probe player's seen version and any override file are put
 * back at the end.
 */
public final class V487Changelog {
    private V487Changelog() {}

    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();
    private static final String KEY_NAME = "Open the LM changelog";
    /** Ticks left to wait for the client's key report; 0 = not waiting. */
    private static int keyWait;
    private static Consumer<String> keyNote;

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        SEEN.clear();
        net.minecraft.world.level.GameType was = player.f_8941_.m_9290_();
        try {
            boot(note);
            realLogin(player, note);
            keyAction(player, note, keep);
            list(player, note, keep);
            notes(player, note, keep);
            search(player, note, keep);
            categories(player, note, keep);
            tile(player, note, keep);
            notice(player, note);
            player.m_143403_(net.minecraft.world.level.GameType.CREATIVE);   // staff subcommands: creative in game
            staffCommands(player, note);
            overrides(player, note, keep);
            player.m_143403_(was);
            playerView(player, note, keep);
            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            List<String> st = UltraChangelogScreens.selfTest();
            line(note, "FIT", "every changelog page opened here, and every page id built as player and staff, fits the"
                    + " 300 px budget", over.isEmpty() && st.isEmpty(), SEEN.size() + " pages opened, "
                    + UltraChangelogScreens.allPageIds().size() + " ids built; tallest " + tallest()
                    + (over.isEmpty() ? "" : " over: " + over) + (st.isEmpty() ? "" : " self-test: " + st));
        } catch (Throwable t) {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            String trace = sw.toString().replace('\n', ' ');
            note.accept("V487 CHANGELOG ERROR: FAIL | " + (trace.length() > 600 ? trace.substring(0, 600) : trace));
        } finally {
            player.m_143403_(was);
            try {
                Files.deleteIfExists(overrideFile());
            } catch (Throwable ignored) {
            }
            ChangelogData.reload();
            ChangelogNotice.markSeen(player.m_20148_(), AdaptiveDifficultyMod.VERSION);
        }
        // The real key press on the probe client (answered later by uikeyrec; see clientReport).
        keyNote = note;
        keyWait = 20 * 30;
        player.m_213846_(Component.m_237113_("uikeypress " + KEY_NAME));
    }

    /** UiProbe tick: true while waiting for the client's key report (the script is written when it arrives). */
    public static boolean tick(Runnable write) {
        if (keyWait <= 0) {
            return false;
        }
        if (--keyWait == 0) {
            keyNote.accept("V487 CHANGELOG KEY the probe client pressed the bound key and reported: FAIL | no uikeyrec in"
                    + " 30 s");
            write.run();
            return false;
        }
        return true;
    }

    /** UiProbe chat: the client's {@code uikeyrec ...} line after pressing the bound key. */
    public static void clientReport(String raw, Consumer<String> note) {
        String r = raw == null ? "" : raw;
        boolean registered = r.contains("name=" + KEY_NAME) && r.contains("cat=Legacy Mechanics");
        boolean unbound = r.contains("defaultUnbound=true") && r.contains("unbound=true");
        line(note, "KEY", "Controls > Legacy Mechanics has 'Open the LM changelog', unbound by default", registered && unbound,
                r);
        line(note, "KEY", "bound and pressed on the real client, it opens the What's new list (LM menu, title What's new,"
                + " Notes buttons)", r.contains("lm=true") && r.contains("screen=What's new") && r.contains("notes=true"),
                r);
        keyWait = 0;
    }

    // ------------------------------------------------------------------ checks

    private static void boot(Consumer<String> note) {
        String log = log();
        // The boot group that runs ChangelogData / ChangelogNotice / UltraChangelogScreens.selfTest logs this line only
        // when every test in it passed.
        boolean selfTest = log.contains("Momentum / free trial / guide / skin self-test OK");
        List<String> now = new ArrayList<>(ChangelogData.selfTest());
        now.addAll(ChangelogNotice.selfTest());
        line(note, "BOOT", "boot self-test passed (changelog data, override rules, join notice rule, every page in budget)",
                selfTest && now.isEmpty(), "bootLineOk=" + selfTest + (now.isEmpty() ? "" : " " + now));
        ChangelogData.Loaded l = ChangelogData.get();
        // 4.8.8: later releases sit on top. 4.8.11 (Addendum 5): 4.7.0 to 4.8.4 are backfilled below, so 4.8.7, 4.8.6, 4.8.5
        // are three releases in a row (in order) somewhere in the list, the oldest release is 4.7.0.
        int n3 = -1;
        for (int i = 0; i < l.releases().size(); i++) {
            n3 = "4.8.7".equals(l.releases().get(i).version()) ? i : n3;
        }
        n3 = n3 >= 0 && n3 + 2 < l.releases().size() ? n3 : -1;
        line(note, "BOOT", "the built-in changelog loads with no problems: newest first, 4.8.7, 4.8.6, 4.8.5 in a row,"
                + " back to 4.7.0",
                l.errors().isEmpty() && n3 >= 0 && AdaptiveDifficultyMod.VERSION.equals(l.releases().get(0).version())
                        && "4.8.7".equals(l.releases().get(n3).version())
                        && "4.8.6".equals(l.releases().get(n3 + 1).version())
                        && "4.8.5".equals(l.releases().get(n3 + 2).version()) && l.entryCount() >= 16
                        && "4.7.0".equals(l.releases().get(l.releases().size() - 1).version()),
                l.releases().size() + " releases, " + l.entryCount() + " entries, errors=" + l.errors());
    }

    /** The probe client's own login (a fresh account each rig run) got the line, a chat line only. */
    private static void realLogin(ServerPlayer p, Consumer<String> note) {
        Component sent = ChangelogNotice.lastSent(p.m_20148_());
        String seen = ChangelogNotice.seen(p.m_20148_());
        line(note, "NOTICE", "the probe player's real login (fresh account) got the What's new line and is marked seen",
                sent != null && sent.getString().contains("Legacy Mechanics updated to " + AdaptiveDifficultyMod.VERSION)
                        && AdaptiveDifficultyMod.VERSION.equals(seen),
                "sent=" + (sent == null ? "none" : sent.getString()) + " seen=" + seen);
    }

    private static void keyAction(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        // Exactly what HudOverlay sends: screen hub, action page:changelog, args {} (no page: a fresh trail).
        GuiOpenPacket a = shot(keep, "list", seen(UltraScreenSpec.captureSends(
                () -> UltraGuiActions.dispatch(p, "hub", "page:changelog", "{}"))));
        line(note, "KEY", "the key's action (page:changelog on hub, no page arg) opens the What's new list", isList(a),
                page(a));
    }

    private static final String VERSION_LINE = "[0-9]+[.][0-9]+[.][0-9]+ [|] .*";

    /** Every page of a list, following Older from {@code first}. */
    static List<GuiOpenPacket> walk(ServerPlayer p, GuiOpenPacket first) {
        List<GuiOpenPacket> out = new ArrayList<>();
        GuiOpenPacket cur = first;
        for (int i = 0; i < 80 && cur != null; i++) {     // 4.8.11: the backfilled history is ~45 pages
            out.add(cur);
            JsonObject older = find(cur, "page:changelog:", "Older");
            if (older == null) {
                break;
            }
            cur = last(click(p, "hub", cur.pageId(), bare(older.get("id").getAsString())));
        }
        return out;
    }

    /** The version lines of every page, in order ("4.8.7 | 2026-11-30 | 3 changes | client update"). */
    static List<String> versionLines(List<GuiOpenPacket> pages) {
        List<String> out = new ArrayList<>();
        for (GuiOpenPacket g : pages) {
            for (String l : lines(g)) {
                if (l.matches(VERSION_LINE)) {
                    out.add(l);
                }
            }
        }
        return out;
    }

    private static void list(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        GuiOpenPacket a = last(cmd(p, "lm changelog"));
        List<GuiOpenPacket> pages = walk(p, a);
        List<String> vs = versionLines(pages);
        List<ChangelogData.Release> rels = ChangelogData.releases();
        boolean rows = vs.size() == rels.size();
        for (int i = 0; rows && i < rels.size(); i++) {
            ChangelogData.Release r = rels.get(i);
            int n = r.entries().size();
            rows = vs.get(i).equals(r.version() + " | " + r.date() + " | " + n + (n == 1 ? " change" : " changes")
                    + (r.clientUpdate() ? " | client update" : ""));
        }
        line(note, "LIST", "/lm changelog opens the list: every release newest first with its date,"
                + " change count and client update tag, across the pages", isList(a) && rows
                && rels.size() == nr() && pages.stream().anyMatch(g -> has(g, "[HUD & Menus] See every major LM change in game"))
                && pages.stream().anyMatch(g -> has(g, "+3 more in the notes"))
                && pages.stream().anyMatch(g -> has(g, "[Admin] The Legacy Mechanics client is now required"))
                && has(a, " of " + nr() + ", newest first."), String.join(" / ", vs) + " | pages=" + pages.size());
        boolean notesEach = true;
        for (GuiOpenPacket g : pages) {
            for (String l : lines(g)) {
                if (l.matches(VERSION_LINE)) {
                    String v = l.substring(0, l.indexOf(' '));
                    notesEach &= action(g, "page:changelog:" + v, "Notes: " + v);
                }
            }
        }
        GuiOpenPacket lastPage = pages.get(pages.size() - 1);
        line(note, "LIST", "buttons: Notes per release, Category, Newest (dim on the first page), Older (dim on the last);"
                + " staff see Add entry (4.8.11: a button)", pages.size() >= 2 && notesEach
                && action(a, "page:changelog:categories", "Category") && dim(a, "Newest")
                && action(a, "page:changelog:list:all:1", "Older") && action(a, "nav:", null)
                && dim(lastPage, "Older") && action(a, "page:changelog:add", "Add entry"), buttons(a));
        shot(keep, "list-older", List.of(lastPage));
        GuiOpenPacket back = last(click(p, "hub", lastPage.pageId(), "page:changelog"));
        line(note, "LIST", "the last page reads 'Release N of N' and Newest goes back to the first page",
                (has(lastPage, "Release " + nr() + " of " + nr()) || has(lastPage, "-" + nr() + " of " + nr()))
                        && action(lastPage, "page:changelog", "Newest") && isList(back),
                String.join(" / ", lines(lastPage)));
    }

    private static void notes(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        GuiOpenPacket a = shot(keep, "notes-486", cmd(p, "lm changelog 4.8.6"));
        int pages = 0;
        String head = a == null ? "" : lines(a).isEmpty() ? "" : lines(a).get(0);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("page 1 of (\\d+)").matcher(head);
        if (m.find()) {
            pages = Integer.parseInt(m.group(1));
        }
        line(note, "NOTES", "/lm changelog 4.8.6 opens its notes: header, Client update badge, bold title in the system"
                + " colour, category line, points",
                a != null && "changelog:4.8.6".equals(a.pageId()) && head.startsWith("Version 4.8.6 | 2026-11-30")
                        && has(a, "Client update - players needed the new mod version.")
                        && has(a, "The Legacy Mechanics client is now required") && has(a, "- There is no longer a setting")
                        && rawLines(a).stream().anyMatch(l -> l.contains("The Legacy Mechanics client is now required")
                                && l.contains("§l")),
                String.join(" / ", lines(a)));
        line(note, "NOTES", "staff see the entry id on the category line", has(a, "Admin | id 486-client-required"),
                "");
        // Step through every page with Next page, then Older into 4.8.5, then Newer back.
        boolean steps = action(a, "page:changelog:4.8.7", "Newer: 4.8.7") && action(a, "page:changelog", "All releases");
        GuiOpenPacket cur = a;
        StringBuilder walk = new StringBuilder(page(a));
        for (int i = 1; i < pages && cur != null; i++) {
            steps &= action(cur, "page:changelog:4.8.6:" + i, "Next page");
            cur = last(click(p, "hub", cur.pageId(), "page:changelog:4.8.6:" + i));
            walk.append(" > ").append(page(cur));
            steps &= cur != null && lines(cur).get(0).contains("page " + (i + 1) + " of " + pages)
                    && action(cur, "page:changelog:4.8.6" + (i == 1 ? "" : ":" + (i - 1)), "Previous page");
        }
        steps &= cur != null && action(cur, "page:changelog:4.8.5", "Older: 4.8.5");
        GuiOpenPacket o = cur == null ? null : last(click(p, "hub", cur.pageId(), "page:changelog:4.8.5"));
        GuiOpenPacket n = last(click(p, "hub", "changelog:4.8.6", "page:changelog:4.8.7"));
        // 4.8.8: Newer is dim only on the newest release; from 4.8.7 it now leads to the newer one.
        boolean newerOk = "4.8.7".equals(newest()) ? dim(n, "Newer")
                : !ChangelogData.get().releases().isEmpty() && action(n, "page:changelog:", "Newer");
        line(note, "NOTES", "Next page steps through the release, then Older opens 4.8.5; Newer opens 4.8.7 (dim Newer"
                + " only on the newest release)", pages >= 2 && steps && o != null && o.pageId().equals("changelog:4.8.5")
                && n != null && n.pageId().equals("changelog:4.8.7") && newerOk, walk + " | pages=" + pages);
        shot(keep, "notes-487", List.of(n));
        int[] rc = new int[1];
        List<GuiOpenPacket> none = UltraScreenSpec.captureSends(() -> rc[0] = run(p, "lm changelog 9.9.9"));
        line(note, "NOTES", "/lm changelog 9.9.9 (no such release) opens nothing and says so", rc[0] == 0 && none.isEmpty(),
                "rc=" + rc[0] + " menus=" + none.size());
    }

    private static void search(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        GuiOpenPacket a = shot(keep, "search-dojo", cmd(p, "lm changelog search dojo"));
        List<String> rows = new ArrayList<>();
        for (String l : lines(a)) {
            if (l.startsWith("[")) {
                rows.add(l);
            }
        }
        line(note, "SEARCH", "/lm changelog search dojo filters: only dojo changes, header names the search, Clear search",
                a != null && "changelog:find:dojo".equals(a.pageId()) && has(a, "What's new - search 'dojo'")
                        // Any Dojo change: which ones fit on page 1 moves with every release that mentions a dojo.
                        && !rows.isEmpty() && !has(a, "[Admin]")
                        && (has(a, "[Dojo] ") || has(a, "Dojo and sparring menus"))   // 4.8.11's dojo change leads page 1
                        && action(a, "page:changelog", "Clear search"),
                String.join(" / ", lines(a)));
        GuiOpenPacket none = last(cmd(p, "lm changelog search zzzqqq"));
        line(note, "SEARCH", "a search with no match says so in plain words", has(none, "Nothing matches 'zzzqqq'"),
                String.join(" / ", lines(none)));
    }

    private static void categories(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        GuiOpenPacket c = shot(keep, "categories", click(p, "hub", "changelog", "page:changelog:categories"));
        List<ChangelogData.Release> rels = ChangelogData.releases();
        boolean counts = true;
        StringBuilder det = new StringBuilder();
        for (String cat : ChangelogData.CATEGORIES) {
            int n = ChangelogData.count(rels, cat);
            det.append(cat).append('=').append(n).append(' ');
            counts &= n == 0 ? dim(c, cat + " (0)") : action(c, "page:changelog:list:" + ChangelogData.slug(cat),
                    cat + " (" + n + ")");
        }
        line(note, "CATEGORIES", "the categories page lists all ten with counts (empty ones dim), Show all marked",
                c != null && has(c, "Showing: all.") && counts && confirm(c, "Show all (" + ne() + ")"), det + buttons(c));
        GuiOpenPacket d = shot(keep, "list-dojo", click(p, "hub", "changelog:categories", "page:changelog:list:dojo"));
        boolean onlyDojo = d != null;
        for (String l : lines(d)) {
            if (l.startsWith("[") && !l.startsWith("[Dojo]")) {
                onlyDojo = false;
            }
        }
        line(note, "CATEGORIES", "Dojo narrows the list to dojo changes; the Category button shows Dojo",
                onlyDojo && has(d, "What's new - Dojo") && confirm(d, "Dojo") && has(d, "[Dojo] ")
                        && has(d, "matching changes"),
                String.join(" / ", lines(d)) + " " + buttons(d));
        GuiOpenPacket e = last(click(p, "hub", "changelog:list:dojo", "page:changelog:categories:dojo"));
        line(note, "CATEGORIES", "back on categories, Dojo is the marked one", confirm(e, "Dojo (")
                && has(e, "Showing: Dojo.") && action(e, "page:changelog", "Show all"), buttons(e));
    }

    private static void tile(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        GuiOpenPacket more = shot(keep, "more-staff", open(p, "hub", "more"));
        JsonObject t = find(more, "page:changelog", "What's new");
        GuiOpenPacket a = last(click(p, "hub", "more", "page:changelog"));
        line(note, "TILE", "hub More has the What's new tile (staff: its own row under Staff Admin) and it opens the list",
                t != null && isList(a) && find(more, "open:admin", "Staff Admin") != null,
                buttons(more));
    }

    private static void notice(ServerPlayer p, Consumer<String> note) {
        var srv = p.m_20194_();
        DifficultyConfig cfg = DifficultyConfig.get();
        long delayMs = cfg.changelogNoticeDelaySeconds * 1000L;
        ChangelogNotice.forget(p.m_20148_());
        boolean blank = ChangelogNotice.seen(p.m_20148_()).isEmpty();
        List<GuiOpenPacket> menus = UltraScreenSpec.captureSends(() -> {
            ChangelogNotice.onLogin(p);
        });
        boolean queued = ChangelogNotice.pending(p.m_20148_());
        Component before = ChangelogNotice.lastSent(p.m_20148_());
        List<GuiOpenPacket> early = UltraScreenSpec.captureSends(() -> ChangelogNotice.pulse(srv,
                System.currentTimeMillis() + delayMs - 2000L));
        boolean notYet = ChangelogNotice.pending(p.m_20148_()) && ChangelogNotice.lastSent(p.m_20148_()) == before;
        List<GuiOpenPacket> due = UltraScreenSpec.captureSends(() -> ChangelogNotice.pulse(srv,
                System.currentTimeMillis() + delayMs + 1000L));
        Component sent = ChangelogNotice.lastSent(p.m_20148_());
        boolean sentNow = sent != null && sent != before && !ChangelogNotice.pending(p.m_20148_());
        String click = sent == null || sent.m_7383_().m_131182_() == null ? "" : sent.m_7383_().m_131182_().m_130623_();
        line(note, "NOTICE", "a fresh account: the line is queued at login and sent " + cfg.changelogNoticeDelaySeconds
                        + " s later (not before), marked seen",
                blank && queued && notYet && sentNow && AdaptiveDifficultyMod.VERSION.equals(ChangelogNotice.seen(p.m_20148_())),
                "blank=" + blank + " queued=" + queued + " notYet=" + notYet + " sent=" + sentNow);
        line(note, "NOTICE", "it is one clickable chat line ('Legacy Mechanics updated to " + AdaptiveDifficultyMod.VERSION
                        + " - see what's new', click runs /lm changelog, hover names it) and no menu opens",
                sent != null && sent.getString().replaceAll("§.", "").startsWith("Legacy Mechanics updated to " + AdaptiveDifficultyMod.VERSION
                        + " - see what's new") && "/lm changelog".equals(click)
                        && sent.m_7383_().m_131186_() != null && menus.isEmpty() && early.isEmpty() && due.isEmpty(),
                (sent == null ? "none" : sent.getString()) + " click=" + click + " menus=" + (menus.size() + early.size()
                        + due.size()));
        GuiOpenPacket opened = last(cmd(p, click.startsWith("/") ? click.substring(1) : click));
        line(note, "NOTICE", "the click's command opens the What's new list", isList(opened), page(opened));
        ChangelogNotice.onLogin(p);
        boolean again = ChangelogNotice.pending(p.m_20148_());
        ChangelogNotice.markSeen(p.m_20148_(), "4.8.6");
        ChangelogNotice.onLogin(p);
        boolean older = ChangelogNotice.pending(p.m_20148_());
        ChangelogNotice.onLogout(p);
        // 4.8.9: a version newer than any build (4.8.8 was "newer" only while the server ran 4.8.7).
        ChangelogNotice.markSeen(p.m_20148_(), "99.0.0");
        ChangelogNotice.onLogin(p);
        boolean newer = ChangelogNotice.pending(p.m_20148_());
        ChangelogNotice.markSeen(p.m_20148_(), AdaptiveDifficultyMod.VERSION);
        line(note, "NOTICE", "never again for the same version; an account that saw an older version gets it, one that saw"
                + " this (or a newer) one does not", !again && older && !newer,
                "sameVersionQueued=" + again + " olderQueued=" + older + " newerQueued=" + newer);
        // The guard: a fake player (no network login) is never queued.
        com.mojang.authlib.GameProfile gp = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(
                ("uiprobe:V487Fake:" + System.nanoTime()).getBytes(StandardCharsets.UTF_8)), "V487Fake");
        ServerPlayer fake = net.minecraftforge.common.util.FakePlayerFactory.get(p.m_284548_(), gp);
        ChangelogNotice.onLogin(fake);
        line(note, "NOTICE", "a fake player is never queued", !ChangelogNotice.pending(fake.m_20148_()), "");
    }

    private static void staffCommands(ServerPlayer p, Consumer<String> note) {
        String name = p.m_6302_();
        int rf = run(p, "lm changelog forget " + name);
        boolean cleared = ChangelogNotice.seen(p.m_20148_()).isEmpty();
        ChangelogNotice.onLogin(p);
        boolean queued = ChangelogNotice.pending(p.m_20148_());
        ChangelogNotice.onLogout(p);
        line(note, "STAFF", "/lm changelog forget <player> clears the record, so the line shows at the next login",
                rf == 1 && cleared && queued, "rc=" + rf + " cleared=" + cleared + " queuedAtLogin=" + queued);
        Component before = ChangelogNotice.lastSent(p.m_20148_());
        List<GuiOpenPacket> menus = new ArrayList<>();
        int[] rn = new int[1];
        menus.addAll(UltraScreenSpec.captureSends(() -> rn[0] = run(p, "lm changelog notice " + name)));
        Component after = ChangelogNotice.lastSent(p.m_20148_());
        line(note, "STAFF", "/lm changelog notice <player> re-sends the line now (a chat line, no menu)",
                rn[0] == 1 && after != null && after != before && menus.isEmpty()
                        && AdaptiveDifficultyMod.VERSION.equals(ChangelogNotice.seen(p.m_20148_())),
                "rc=" + rn[0] + " menus=" + menus.size());
        String status = com.dbzlegacy.adaptivedifficulty.command.MechanicsCommands.changelogStatusText().replaceAll("§.", "");
        int rs = run(p, "lm changelog status");
        line(note, "STAFF", "/lm changelog status names the switch, the join notice, this version, releases, entries and"
                        + " load problems", rs == 1 && status.contains("Changelog: on") && status.contains("Join notice: on")
                        && status.contains("This version: " + AdaptiveDifficultyMod.VERSION) && status.contains("Releases: " + nr())
                        && status.contains("Entries: " + ne()) && status.contains("Load problems: none"),
                status.replace('\n', ' '));
    }

    private static Path overrideFile() {
        return ChangelogData.overridesDir().resolve("zz-uiprobe.json");
    }

    private static void overrides(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep)
            throws Exception {
        Path f = overrideFile();
        Files.createDirectories(f.getParent());
        Files.writeString(f, "{\"entries\":[{\"id\":\"486-board-post-logout\",\"version\":\"4.8.6\",\"date\":\"2026-11-30\","
                + "\"title\":\"Staff override: posts leave every board\",\"category\":\"Sparring\",\"clientUpdate\":true,"
                + "\"order\":6,\"points\":[\"Replaced by a config file.\"]},{\"id\":\"485-dojo-hud\",\"hidden\":true},"
                + "{\"id\":\"zz-future\",\"version\":\"9.0.0\",\"date\":\"2026-11-30\",\"title\":\"Too new\","
                + "\"category\":\"Dojo\"}]}", StandardCharsets.UTF_8);
        int rc = run(p, "lm changelog reload");
        ChangelogData.Loaded l = ChangelogData.get();
        ChangelogData.Release r6 = ChangelogData.release("4.8.6");
        ChangelogData.Release r5 = ChangelogData.release("4.8.5");
        boolean replaced = r6 != null && r6.entries().stream().anyMatch(
                e -> e.id().equals("486-board-post-logout") && e.title().startsWith("Staff override"));
        boolean hidden = r5 != null && r5.entries().size() == 5
                && r5.entries().stream().noneMatch(e -> e.id().equals("485-dojo-hud"));
        boolean problem = l.errors().size() == 1 && l.errors().get(0).contains("zz-future")
                && l.errors().get(0).contains("newer than this server");
        String status = com.dbzlegacy.adaptivedifficulty.command.MechanicsCommands.changelogStatusText().replaceAll("§.", "");
        line(note, "OVERRIDE", "/lm changelog reload picks up a config file live: same id replaces, hidden hides, a bad"
                        + " entry is skipped and named in status", rc == 1 && replaced && hidden && problem
                        && status.contains("Hidden: 1") && status.contains("Override files: 1") && status.contains("zz-future"),
                "rc=" + rc + " replaced=" + replaced + " hidden=" + hidden + " errors=" + l.errors());
        GuiOpenPacket notes = last(cmd(p, "lm changelog 4.8.6"));
        GuiOpenPacket notesLast = notes;
        for (int i = 1; i < 8 && notesLast != null && find(notesLast, "page:changelog:4.8.6:" + i, "Next page") != null; i++) {
            notesLast = last(click(p, "hub", notesLast.pageId(), "page:changelog:4.8.6:" + i));
        }
        GuiOpenPacket older = null;
        for (GuiOpenPacket g : walk(p, last(cmd(p, "lm changelog")))) {
            if (has(g, "4.8.5 | 2026-11-28")) {
                older = g;
            }
        }
        line(note, "OVERRIDE", "the menus show it: the replaced title on the 4.8.6 notes, 5 changes for 4.8.5 in the list",
                has(notesLast, "Staff override: posts leave every board") && has(older, "4.8.5 | 2026-11-28 | 5 changes"),
                page(notesLast) + " / " + String.join(" / ", lines(older)));
        Files.deleteIfExists(f);
        run(p, "lm changelog reload");
        ChangelogData.Release back = ChangelogData.release("4.8.5");
        line(note, "OVERRIDE", "removing the file and reloading brings the built-in entries back",
                back != null && back.entries().size() == 6 && ChangelogData.get().errors().isEmpty()
                        && ChangelogData.get().hiddenCount() == 0, "");
    }

    /** The probe player without staff: More puts What's new in the free third cell; no staff hint or entry ids. */
    private static void playerView(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        var pl = p.m_20194_().m_6846_();
        boolean wasOp = pl.m_11303_(p.m_36316_());
        try {
            if (wasOp) {
                pl.m_5750_(p.m_36316_());
            }
            boolean staffNow = StaffAccess.isStaff(p);
            GuiOpenPacket more = shot(keep, "more-player", open(p, "hub", "more"));
            JsonObject tile = find(more, "page:changelog", "What's new");
            JsonObject skins = find(more, "page:skins", "Menu skins");
            boolean sameRow = tile != null && skins != null && tile.get("y").getAsInt() == skins.get("y").getAsInt();
            GuiOpenPacket list = shot(keep, "list-player", seen(UltraScreenSpec.captureSends(
                    () -> UltraGuiActions.dispatch(p, "hub", "page:changelog", "{}"))));
            GuiOpenPacket notes = shot(keep, "notes-486-player", open(p, "hub", "changelog:4.8.6"));
            // 4.8.7 D: with four 4.8.7 entries page 1 fits only 4.8.7 (pages are cut by height); 4.8.6 follows on page 2.
            line(note, "PLAYER", "a player's More has What's new in the third cell of the Menu skins row; the list (4.8.7 first on"
                    + " page 1) has no staff hint and the notes no entry ids", !staffNow && sameRow && isList(list)
                    && !has(list, "Add entry") && !has(notes, "| id ")
                    && (has(list, "Release 1 of " + nr() + ", newest first.")
                            || has(list, "Releases 1-2 of " + nr() + ", newest first."))
                    && has(list, newest() + " | "),
                    "staff=" + staffNow + " " + String.join(" / ", lines(list)) + " " + buttons(more));
        } finally {
            if (wasOp) {
                pl.m_5749_(p.m_36316_());
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V487 CHANGELOG " + area + " " + what + ": " + pf(ok)
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    private static String tallest() {
        int h = 0;
        String at = "";
        for (GuiOpenPacket g : SEEN) {
            int x = UltraScreenSelfTest.nativePanelHeight(g);
            if (x > h) {
                h = x;
                at = g.pageId();
            }
        }
        return h + " px (" + at + ")";
    }

    private static List<GuiOpenPacket> seen(List<GuiOpenPacket> got) {
        if (got != null) {
            SEEN.addAll(got);
        }
        return got;
    }

    private static List<GuiOpenPacket> open(ServerPlayer p, String screen, String page) {
        return seen(UltraScreenSpec.captureSends(() -> UltraGui.open(p, screen, page)));
    }

    private static List<GuiOpenPacket> click(ServerPlayer p, String screen, String page, String actionId) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        return seen(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(p, screen, actionId, args.toString())));
    }

    private static int run(ServerPlayer p, String command) {
        var srv = p.m_20194_();
        return srv.m_129892_().m_230957_(p.m_20203_(), command);
    }

    private static List<GuiOpenPacket> cmd(ServerPlayer p, String command) {
        return seen(UltraScreenSpec.captureSends(() -> run(p, command)));
    }

    private static GuiOpenPacket shot(BiConsumer<String, List<GuiOpenPacket>> keep, String tag, List<GuiOpenPacket> got) {
        GuiOpenPacket g = last(got);
        if (g != null) {
            keep.accept("v487changelog " + tag, List.of(g));
        }
        return g;
    }

    /** 4.8.8: releases and entries as built now (later releases are added on top of 4.8.7, 4.8.6, 4.8.5). */
    private static int nr() {
        return ChangelogData.get().releases().size();
    }

    private static int ne() {
        return ChangelogData.get().entryCount();
    }

    private static String newest() {
        return ChangelogData.get().releases().get(0).version();
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static String page(GuiOpenPacket p) {
        return p == null ? "none" : p.screenId() + "|" + p.pageId();
    }

    private static boolean isList(GuiOpenPacket p) {
        return p != null && "hub".equals(p.screenId()) && "changelog".equals(p.pageId()) && has(p, "What's new")
                && "What's new".equals(p.title());
    }

    private static List<String> rawLines(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
            out.add(el.isJsonPrimitive() ? el.getAsString() : "");
        }
        return out;
    }

    private static List<String> lines(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        for (String l : rawLines(p)) {
            out.add(l.replaceAll("§.", "").trim());
        }
        return out;
    }

    private static int indexOf(List<String> ls, String t) {
        for (int i = 0; i < ls.size(); i++) {
            if (ls.get(i).contains(t)) {
                return i;
            }
        }
        return -1;
    }

    private static String text(GuiOpenPacket p) {
        if (p == null) {
            return "";
        }
        return (p.buttonsJson() + " " + String.join(" ", lines(p))).replaceAll("§.", "").replace("\\u0027", "'");
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return text(p).contains(t);
    }

    private static boolean action(GuiOpenPacket p, String actionId, String label) {
        return find(p, actionId, label) != null;
    }

    /** A dim, inert button with this label. */
    private static boolean dim(GuiOpenPacket p, String label) {
        JsonObject b = find(p, UltraGuiActions.NO_ACTION, label);
        return b != null && b.has("style") && "dim".equals(b.get("style").getAsString());
    }

    /** A selected (confirm style) button with this label. */
    private static boolean confirm(GuiOpenPacket p, String label) {
        if (p == null) {
            return false;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            String l = b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "";
            if (l.startsWith(label) && b.has("style") && "confirm".equals(b.get("style").getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static JsonObject find(GuiOpenPacket p, String actionId, String label) {
        if (p == null) {
            return null;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            String id = bare(b.has("id") ? b.get("id").getAsString() : "");
            String l = b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "";
            boolean idOk = actionId.endsWith(":") ? id.startsWith(actionId) : id.equals(actionId);
            if (idOk && (label == null || l.contains(label))) {
                return b;
            }
        }
        return null;
    }

    private static String buttons(GuiOpenPacket p) {
        StringBuilder sb = new StringBuilder();
        if (p == null) {
            return "";
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            sb.append('[').append(bare(b.has("id") ? b.get("id").getAsString() : "")).append('=')
                    .append(b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "").append(']');
        }
        return sb.toString();
    }

    private static String bare(String id) {
        if (id.startsWith("@")) {
            int c = id.indexOf(':');
            return c > 0 ? id.substring(c + 1) : id;
        }
        return id;
    }

    private static String log() {
        try {
            return Files.readString(Path.of("logs", "latest.log"), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            try {
                return new String(Files.readAllBytes(Path.of("logs", "latest.log")), StandardCharsets.ISO_8859_1);
            } catch (Throwable t2) {
                return "";
            }
        }
    }
}
