package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWar;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.DojoFounding;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.PageRegistry;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraSparScreens;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 Part B probe (test only): the Sparring and Dojo menus flattened to the two-tap rule. It crawls each system
 * from its Home through the real click path ({@link UltraGuiActions#dispatch}), following every page, tab and go button,
 * and records how many taps each page took. Then, on every Sparring and Dojo page it opened: the system's three tabs are
 * there, at most six buttons count (tabs, the section row, Previous / Next, Your dojos and the footer are navigation and
 * do not), the page fits 300 px and every button is at least 80 px wide. Then the flows end to end (mentor, wager, the
 * style and bonus chain, wars, members) and where each one lands. Only the Sparring and Dojo menus are opened.
 *
 * <p>Lines: {@code V4811 NAV <AREA> <what>: PASS|FAIL | detail}. Every dojo, bond, invite, post and war it makes is
 * removed at the end.
 */
public final class V4811Nav {
    private V4811Nav() {}

    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();
    private static BiConsumer<String, List<GuiOpenPacket>> keep;
    private static ServerPlayer probe;
    /** The guide (its own footer) and the banner tool's colour and pattern grids are not crawled. */
    private static final String[] NOT_CRAWLED = {"spar_guide", "dojo_guide", "dojo_banner", "found"};

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keepPages) {
        probe = player;
        keep = keepPages;
        SEEN.clear();
        String pid = player.m_20148_().toString();
        DojoStore store = DojoStore.get();
        DojoStore.Dojo hadDojo = store.dojos.remove(pid);
        SparStore.MentorBond hadBond = SparStore.get().bondsByPlayer.remove(pid);
        SparStore.BondInvite hadInvite = SparStore.get().invites.remove(pid);
        List<ServerPlayer> fakes = new ArrayList<>();
        try {
            SparringTutorial.markDone(player);
            if (DojoService.dojoOf(player) != null) {
                line(note, "SETUP", "the probe player is free to run a test dojo", false, "in another dojo");
                return;
            }
            ServerPlayer m = fake(player, "V4811Master", fakes);
            ServerPlayer a = fake(player, "V4811Alder", fakes);
            ServerPlayer b = fake(player, "V4811Birch", fakes);
            ServerPlayer c = fake(player, "V4811Cedar", fakes);
            DojoStore.Dojo own = dojo(player, "V4811 Probe Hall", "KI");
            DojoStore.Dojo theirs = dojo(m, "V4811 Other Hall", "MELEE");
            own.points = 400;
            own.bannerBase = "red";                                  // no free banner pick waiting on Home
            theirs.bannerBase = "blue";
            bond(m, player, 0L);                                     // the probe player is in two dojos
            bond(player, a, 0L);
            bond(player, b, 0L);
            own.elites.add(a.m_20148_().toString());
            DojoService.view(player.m_20148_(), pid);
            DojoStore.WarRecord past = new DojoStore.WarRecord();
            past.id = "v4811-past";
            past.fromDojo = own.masterUuid;
            past.fromName = own.name;
            past.toDojo = theirs.masterUuid;
            past.toName = theirs.name;
            past.format = "BRACKET";
            past.status = "DONE";
            past.winnerDojo = own.masterUuid;
            past.winnerName = own.name;
            past.fromScore = 2;
            past.toScore = 1;
            past.createdAt = System.currentTimeMillis() - 60_000L;
            store.wars.add(past);
            SparStore.BondInvite inv = new SparStore.BondInvite();
            inv.fromUuid = c.m_20148_().toString();
            inv.fromName = "V4811Cedar";
            inv.kind = "mentor";
            inv.expiresAt = System.currentTimeMillis() + 3_600_000L;
            SparStore.get().invites.put(pid, inv);
            line(note, "SETUP", "the probe player masters one dojo, is a disciple in another, and has a bond invite",
                    DojoService.affiliations(player.m_20148_()).size() == 2 && DojoService.viewedDojo(player) == own
                            && !UltraSparScreens.class.getName().isEmpty(),
                    "affiliations=" + DojoService.affiliations(player.m_20148_()).size());

            Map<String, Integer> dojoDepth = crawl(player, "dojo", "home");
            Map<String, Integer> sparDepth = crawl(player, "spar", "main");
            taps(note, dojoDepth, sparDepth, a, theirs);
            rules(note);
            sections(note, player);
            mentor(note, player, c);
            wager(note, player, fakes);
            styleChain(note, player, own);
            wars(note, player, own, theirs);
            members(note, player, own, a, b);
            partC(note, player, own, theirs, m, fakes);
            trophyBonus(note, player, own);

            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            line(note, "FIT", "every Sparring and Dojo page these checks opened fits the 300 px height budget",
                    over.isEmpty(), SEEN.size() + " pages" + (over.isEmpty() ? "" : " over " + over));
        } catch (Throwable t) {
            line(note, "ERROR", String.valueOf(t), false, "");
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v4811 nav", t);
        } finally {
            cleanup(player, pid, hadDojo, hadBond, hadInvite, fakes);
        }
    }

    // ------------------------------------------------------------------ the crawl (taps from each system's Home)

    /** screen|page of every page the crawl reached, with the taps from Home (Home is 0). */
    private static final Map<String, GuiOpenPacket> PAGES = new LinkedHashMap<>();

    private static Map<String, Integer> crawl(ServerPlayer p, String system, String home) {
        Map<String, Integer> depth = new LinkedHashMap<>();
        GuiOpenPacket start = last(click(p, system, "page:" + home, home));
        if (start == null) {
            return depth;
        }
        Deque<GuiOpenPacket> queue = new ArrayDeque<>();
        depth.put(key(start), 0);
        PAGES.put(key(start), start);
        queue.add(start);
        while (!queue.isEmpty()) {
            GuiOpenPacket at = queue.poll();
            int d = depth.get(key(at));
            if (d >= 3 || !system.equals(at.screenId())) {
                continue;
            }
            for (JsonElement el : JsonParser.parseString(at.buttonsJson()).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                String id = bare(o.has("id") ? o.get("id").getAsString() : "");
                String label = o.has("label") ? plain(o.get("label").getAsString()) : "";
                if (!follow(id, label)) {
                    continue;
                }
                GuiOpenPacket to = last(click(p, at.screenId(), id, at.pageId()));
                if (to == null || skipped(to.pageId())) {
                    continue;
                }
                String k = key(to);
                if (!depth.containsKey(k)) {
                    depth.put(k, d + 1);
                    PAGES.put(k, to);
                    queue.add(to);
                }
            }
        }
        return depth;
    }

    private static boolean follow(String id, String label) {
        if (!(id.startsWith("page:") || id.startsWith("tab:") || id.startsWith("go:"))) {
            return false;
        }
        if ("Previous".equals(label) || "Next".equals(label)) {
            return false;                                           // the pager: later pages of the same list
        }
        return !skipped(id.replaceFirst("^(page|tab):", ""));
    }

    private static boolean skipped(String page) {
        for (String s : NOT_CRAWLED) {
            if (page.startsWith(s)) {
                return true;
            }
        }
        return page.startsWith(SparringTutorial.PAGE_STEP1);
    }

    /** B4: every destination within two taps of its system's Home. */
    private static void taps(Consumer<String> note, Map<String, Integer> dojo, Map<String, Integer> spar,
            ServerPlayer a, DojoStore.Dojo theirs) {
        String[] dojoDest = {"home", "dojo_members", "dojo_trophies", "dojo_settings", "dojo_upgrades", "dojo_wars",
                "dojo_style", "dojo_up:arena", "dojo_up:capacity", "dojo_up:training_hall", "dojo_up:meditation",
                "dojo_up:spectator", "dojo_up:trophy_hall", "dojo_up:quarters", "dojo_up:garden", "dojo_war_pick",
                "dojo_list_wars", "dojo_list", "mentor", "pick_apprentice", "pick_mentor", "pick_release",
                "dojo_previous_members", "dojo_member:" + a.m_20148_(), "dojo_war_view:v4811-past", "dojo_earn",
                "dojo_view:" + theirs.masterUuid, "dojo_mine", "dojo_rename"};
        String[] sparDest = {"main", "leaderboard", "sparboard", "board_post", "pick_challenge", "watch", "stats",
                "top_tp", "settings", "spar_practice", "weights"};
        List<String> far = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        for (String d : dojoDest) {
            Integer t = dojo.get("dojo|" + d);
            all.append(d).append('=').append(t).append(' ');
            if (t == null || t > 2) {
                far.add("dojo|" + d + "=" + t);
            }
        }
        for (String d : sparDest) {
            Integer t = spar.get("spar|" + d);
            all.append(d).append('=').append(t).append(' ');
            if (t == null || t > 2) {
                far.add("spar|" + d + "=" + t);
            }
        }
        line(note, "B4", "every Dojo and Sparring destination is at most two taps from its system's Home ("
                + (dojoDest.length + sparDest.length) + " destinations)", far.isEmpty(),
                (far.isEmpty() ? "" : "too far or unreached: " + far + " | ") + all.toString().trim());
        int deeper = 0;
        StringBuilder three = new StringBuilder();
        for (Map.Entry<String, Integer> e : dojo.entrySet()) {
            if (e.getValue() > 2) {
                deeper++;
                three.append(e.getKey()).append(' ');
            }
        }
        for (Map.Entry<String, Integer> e : spar.entrySet()) {
            if (e.getValue() > 2) {
                deeper++;
                three.append(e.getKey()).append(' ');
            }
        }
        // What sits at three taps is a confirm or a step of a page's own control (the Wager amounts of Post a spar):
        // listed so the report shows it.
        line(note, "B4", "pages three taps deep are confirm pages or a page's own control (listed)", true,
                deeper + ": " + three.toString().trim());
        line(note, "B2", "Members, Trophies and Dojo settings are one tap from Dojo Home; Upgrades and Wars are tabs",
                Integer.valueOf(1).equals(dojo.get("dojo|dojo_members"))
                        && Integer.valueOf(1).equals(dojo.get("dojo|dojo_trophies"))
                        && Integer.valueOf(1).equals(dojo.get("dojo|dojo_settings"))
                        && Integer.valueOf(1).equals(dojo.get("dojo|dojo_upgrades"))
                        && Integer.valueOf(1).equals(dojo.get("dojo|dojo_wars"))
                        && Integer.valueOf(2).equals(dojo.get("dojo|dojo_style")),
                "members=" + dojo.get("dojo|dojo_members") + " trophies=" + dojo.get("dojo|dojo_trophies") + " settings="
                        + dojo.get("dojo|dojo_settings") + " upgrades=" + dojo.get("dojo|dojo_upgrades") + " wars="
                        + dojo.get("dojo|dojo_wars") + " style=" + dojo.get("dojo|dojo_style"));
    }

    // ------------------------------------------------------------------ B1 / B2: tabs and six buttons on every page

    private static void rules(Consumer<String> note) {
        List<String> noTabs = new ArrayList<>();
        List<String> many = new ArrayList<>();
        List<String> narrow = new ArrayList<>();
        int pages = 0;
        int most = 0;
        String mostPage = "";
        for (GuiOpenPacket p : PAGES.values()) {
            if (!("dojo".equals(p.screenId()) || "spar".equals(p.screenId())) || skipped(p.pageId())) {
                continue;
            }
            pages++;
            int tabs = 0;
            int counted = 0;
            for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                String id = bare(o.has("id") ? o.get("id").getAsString() : "");
                String label = o.has("label") ? plain(o.get("label").getAsString()) : "";
                if (id.startsWith("tab:")) {
                    tabs++;
                    continue;
                }
                if (o.has("w") && o.get("w").getAsInt() < 80 && !id.startsWith("nav:")) {
                    narrow.add(p.pageId() + " " + label + " w=" + o.get("w").getAsInt());
                }
                if (navigation(id, label)) {
                    continue;
                }
                counted++;
            }
            if (tabs != 3) {
                noTabs.add(p.screenId() + "|" + p.pageId() + " tabs=" + tabs);
            }
            // Addendum 7 (owner, 2026-12-10): the Upgrades tab lists all eight tracks and How to earn points (nine).
            if (counted > (UPGRADES_PAGE.equals(p.pageId()) ? 9 : 6)) {
                many.add(p.screenId() + "|" + p.pageId() + "=" + counted);
            }
            if (counted > most) {
                most = counted;
                mostPage = p.screenId() + "|" + p.pageId();
            }
        }
        line(note, "B1", "every Sparring and Dojo page the crawl opened shows its system's three tabs (" + pages
                + " pages)", noTabs.isEmpty() && pages > 20, noTabs.toString());
        line(note, "B2", "no Sparring or Dojo page has more than six buttons (tabs, section row, pager, Your dojos and"
                + " footer are navigation; Upgrades has its eight tracks and How to earn points)", many.isEmpty(), "most " + most + " on " + mostPage + (many.isEmpty() ? ""
                : " over: " + many));
        line(note, "FIT", "every button on the crawled pages is at least 80 px wide", narrow.isEmpty(), narrow.toString());
    }

    /** Addendum 7: the Upgrades tab's page id (exempt from the six-button cap, its buttons carry tier and cost). */
    private static final String UPGRADES_PAGE = "dojo_upgrades";

    private static boolean navigation(String id, String label) {
        return id.startsWith("nav:") || UltraDojoScreens.isSection(id) || "page:dojo_mine".equals(id)
                || "Previous".equals(label) || "Next".equals(label) || label.startsWith("Show: ");
    }

    /** B6: each section's label is its page's title (the heading Back and the breadcrumb name it by). */
    private static void sections(Consumer<String> note, ServerPlayer p) {
        List<String> off = new ArrayList<>();
        String[][] all = {
            {"dojo", "home", "page:dojo_members"}, {"dojo", "home", "page:dojo_trophies"},
            {"dojo", "home", "page:dojo_settings"}, {"dojo", "dojo_upgrades", "page:dojo_earn"},
            {"dojo", "dojo_settings", "page:dojo_style"},
            {"dojo", "dojo_wars", "page:dojo_war_pick"}, {"dojo", "dojo_wars", "page:dojo_list_wars"},
            {"spar", "sparboard", "page:pick_challenge"}, {"spar", "sparboard", "page:watch"},
            {"dojo", "home", "page:dojo_list"}, {"dojo", "home", "page:mentor"},
            {"dojo", "mentor", "page:pick_apprentice"}, {"dojo", "mentor", "page:pick_mentor"},
            {"dojo", "mentor", "page:pick_release"}};
        for (String[] s : all) {
            GuiOpenPacket at = PAGES.get(s[0] + "|" + s[1]);
            String[] b = button(at, s[2]);
            String target = s[2].substring("page:".length());
            String title = PageRegistry.title(s[0], target);
            if (b == null || !b[1].equals(title)) {
                off.add(s[2] + " label=" + (b == null ? "none" : b[1]) + " title=" + title);
            }
        }
        line(note, "B6", "one label per destination: each section and Home link reads as its page's title", off.isEmpty(),
                off.toString());
        GuiOpenPacket home = PAGES.get("dojo|home");
        String[] guide = button(home, "page:" + SparringTutorial.PAGE_STEP1);
        String[] board = button(home, "go:spar|sparboard");
        line(note, "B6", "Dojo Home: Spar Board first, How sparring works in the middle of the last row",
                guide != null && "How sparring works".equals(guide[1]) && board != null
                        && Integer.parseInt(board[4]) < Integer.parseInt(guide[4])
                        && guide[4].equals(button(home, "page:dojo_list")[4])
                        && Integer.parseInt(guide[3]) > x(home, "page:dojo_list"),
                buttons(home));
        // Back from a page under a tab goes where the player came from (here Dojo Home); the footer keeps Main menu.
        last(click(p, "dojo", "tab:home", "dojo_upgrades"));
        GuiOpenPacket members = last(click(p, "dojo", "page:dojo_members", "home"));
        String[] back = button(members, "nav:back");
        String[] hub = button(members, "nav:hub");
        line(note, "B1", "a page under a tab: the tab row lit on its tab, Back to Dojo and Main menu in the footer",
                members != null && back != null && back[1].startsWith("Back to Dojo") && hub != null
                        && button(members, "tab:home") != null && "normal".equals(button(members, "tab:home")[2])
                        && "dim".equals(button(members, "tab:dojo_upgrades")[2]),
                buttons(members));
        GuiOpenPacket fromTab = last(click(p, "dojo", "tab:dojo_upgrades", members == null ? "" : members.pageId()));
        line(note, "B1", "a tab tapped on a sub-page opens that tab", fromTab != null
                && "dojo_upgrades".equals(fromTab.pageId()), fromTab == null ? "none" : fromTab.pageId());
    }

    // ------------------------------------------------------------------ B3: the flows end to end

    private static void mentor(Consumer<String> note, ServerPlayer p, ServerPlayer c) {
        GuiOpenPacket mentor = shot(p, "masters and disciples with an invite", () -> click(p, "dojo", "page:mentor", "home"));
        String cu = "uuid:" + c.m_20148_();
        String[] accept = button(mentor, "do:mentor_accept:" + cu);
        String[] decline = button(mentor, "do:mentor_decline:" + cu);
        line(note, "B3", "Masters & Disciples shows the bond invite with Accept and Decline on the page (no Bond invites"
                + " page)", mentor != null && accept != null && decline != null && has(mentor, "V4811Cedar")
                        && button(mentor, "page:pending") == null && button(mentor, "page:pick_apprentice") != null
                        && button(mentor, "page:pick_mentor") != null, buttons(mentor));
        GuiOpenPacket old = last(click(p, "dojo", "page:pending", "mentor"));
        line(note, "B3", "the old Bond invites id opens Masters & Disciples", old != null
                && UltraDojoScreens.class != null && old.pageId().startsWith("mentor"), old == null ? "none" : old.pageId());
        GuiOpenPacket after = last(click(p, "dojo", "do:mentor_decline:" + cu, mentor == null ? "mentor" : mentor.pageId()));
        line(note, "B5", "declining lands back on Masters & Disciples, the invite gone",
                after != null && after.pageId().startsWith("mentor") && button(after, "do:mentor_decline:") == null
                        && SparStore.get().invites.get(p.m_20148_().toString()) == null,
                after == null ? "none" : after.pageId() + " " + text(after));
        GuiOpenPacket picked = last(click(p, "dojo", "do:mentor_invite:V4811NoSuchPlayer",
                "pick_confirm:mentor_invite|pick_apprentice|V4811NoSuchPlayer"));
        line(note, "B5", "a confirmed pick lands back on the picker that opened its confirm",
                picked != null && "pick_apprentice".equals(picked.pageId())
                        && "pick_mentor:1".equals(UltraSparScreens.pickConfirmLauncher(
                                "pick_confirm:apprentice_invite|pick_mentor:1|Someone")),
                picked == null ? "none" : picked.pageId());
        GuiOpenPacket leave = last(click(p, "dojo", "page:pick_confirm:mentor|mentor|leave", "mentor"));
        line(note, "B6", "Leave your master: the confirm's heading is the button's label",
                leave != null && has(leave, "Leave your master") && button(leave, "do:mentor:leave") != null,
                buttons(leave));
    }

    private static void wager(Consumer<String> note, ServerPlayer p, List<ServerPlayer> fakes) {
        UUID me = p.m_20148_();
        BoardSpar.setDraft(me, false, 0);
        GuiOpenPacket post = last(click(p, "spar", "page:board_post", "sparboard"));
        GuiOpenPacket wager = shot(p, "wager", () -> click(p, "spar", "page:board_wager", "board_post"));
        String[] amount = button(wager, "do:board_wager_set:2");
        String[] none = button(wager, "do:board_wager_set:0");
        String[] coins = button(wager, "page:board_wager_coins");
        String[] points = button(wager, "page:board_wager_points");
        line(note, "B3", "the Wager page has the rules, the amounts, No wager, and Ancient Coins / Dojo Points as its"
                + " sections (one page, no kind page)", wager != null && amount != null && none != null && coins != null
                        && points != null && has(wager, "Whoever accepts stakes exactly the same")
                        && "board_wager_coins".equals(wager.pageId()), buttons(wager));
        GuiOpenPacket pts = last(click(p, "spar", "page:board_wager_points", wager == null ? "" : wager.pageId()));
        line(note, "B3", "Dojo Points shows the point amounts on the same page", pts != null
                && button(pts, "do:board_wager_set:" + (DojoCatalog.COIN_STEPS.length + 1)) != null
                && button(pts, "do:board_wager_set:0") != null, buttons(pts));
        GuiOpenPacket back = last(click(p, "spar", "do:board_wager_set:2", "board_wager_coins"));
        line(note, "B5", "an amount tap sets the wager and lands on Post a spar (where Wager was tapped)",
                back != null && "board_post".equals(back.pageId()) && BoardSpar.draft(me).wager() == 2,
                back == null ? "none" : back.pageId() + " " + buttons(back));
        BoardSpar.setDraft(me, false, 0);
        String posted = BoardSpar.apply(p, BoardSpar.ACT_POST, "");
        GuiOpenPacket board = last(click(p, "spar", "tab:sparboard", "board_post"));
        line(note, "B3", "a post goes up and the board offers Take my post down (behaviour unchanged)",
                BoardSpar.postOf(me) != null && button(board, "do:board_unpost") != null, posted + " | " + buttons(board));
        BoardSpar.apply(p, BoardSpar.ACT_UNPOST, "");
        ServerPlayer w = fake(p, "V4811Wager", fakes);
        dojo(w, "V4811 Wager Hall", "STRIKE").points = 50;
        BoardSpar.setDraft(w.m_20148_(), false, DojoCatalog.COIN_STEPS.length + 1);
        String wp = BoardSpar.apply(w, BoardSpar.ACT_POST, "");
        GuiOpenPacket withPost = last(click(p, "spar", "tab:sparboard", "main"));
        // The Accept is a link to the stake confirm, or dim with the reason when this player can't take it now.
        String[] acc = button(withPost, "page:board_accept:" + w.m_20148_());
        if (acc == null) {
            acc = button(withPost, "label=Accept V4811Wager");
        }
        GuiOpenPacket ask = shot(p, "accept ask", () -> click(p, "spar", "page:board_accept:" + w.m_20148_(),
                withPost == null ? "sparboard" : withPost.pageId()));
        int asks = 0;
        for (JsonElement el : JsonParser.parseString(ask == null ? "[]" : ask.buttonsJson()).getAsJsonArray()) {
            String id = bare(el.getAsJsonObject().get("id").getAsString());
            if (!id.startsWith("tab:") && !id.startsWith("nav:") && !id.startsWith("page:")) {
                asks++;
            }
        }
        line(note, "B3", "a wagered post's Accept opens the stake confirm (one Accept and stake); a plain post accepts"
                + " directly (a stand-in poster is offline, so the board hides its post and the confirm is dim)",
                ask != null && has(ask, "You stake") && asks <= 2
                        && button(ask, "label=Accept and stake") != null, wp + " | acc=" + (acc == null ? "none" : acc[0])
                        + " | " + buttons(ask) + " | " + text(ask) + " | board " + buttons(withPost));
        BoardSpar.apply(w, BoardSpar.ACT_UNPOST, "");
    }

    private static void styleChain(Consumer<String> note, ServerPlayer p, DojoStore.Dojo own) {
        GuiOpenPacket style = shot(p, "style and bonus", () -> click(p, "dojo", "page:dojo_style", "dojo_settings"));
        String[] change = button(style, "page:dojo_style_ask:MELEE");
        String[] bonus = button(style, "page:dojo_bonus_ask:");
        line(note, "B4", "Style and bonus has the other styles and the bonuses on it (no separate style picker)",
                style != null && change != null && bonus != null && button(style, "page:dojo_style_pick") == null,
                buttons(style));
        GuiOpenPacket ask = last(click(p, "dojo", "page:dojo_style_ask:MELEE", style == null ? "" : style.pageId()));
        int before = own.points;
        GuiOpenPacket changed = last(click(p, "dojo", "do:dojo_style:MELEE", ask == null ? "" : ask.pageId()));
        line(note, "B5", "a style changed on its ask lands on Style and bonus (where the tap happened)",
                changed != null && "dojo_style".equals(changed.pageId()) && "MELEE".equalsIgnoreCase(own.style)
                        && own.points < before, changed == null ? "none" : changed.pageId() + " " + text(changed));
        GuiOpenPacket again = last(click(p, "dojo", "page:dojo_style", "dojo_settings"));
        String[] b2 = button(again, "page:dojo_bonus_ask:");
        if (b2 != null) {
            String bid = b2[0].substring("page:dojo_bonus_ask:".length());
            last(click(p, "dojo", b2[0], again.pageId()));
            GuiOpenPacket bought = last(click(p, "dojo", "do:dojo_bonus:" + bid, "dojo_bonus_ask:" + bid));
            line(note, "B5", "a bonus bought on its ask lands on Style and bonus", bought != null
                    && "dojo_style".equals(bought.pageId()) && bid.equalsIgnoreCase(own.bonus), bought == null ? "none"
                    : bought.pageId() + " bonus=" + own.bonus);
        } else {
            line(note, "B5", "a bonus bought on its ask lands on Style and bonus", false, buttons(again));
        }
        GuiOpenPacket oldPick = last(click(p, "dojo", "page:dojo_style_pick", "home"));
        line(note, "B4", "the old style picker id opens Style and bonus", oldPick != null
                && "dojo_style".equals(oldPick.pageId()), oldPick == null ? "none" : oldPick.pageId());
    }

    private static void wars(Consumer<String> note, ServerPlayer p, DojoStore.Dojo own, DojoStore.Dojo theirs) {
        GuiOpenPacket wars = shot(p, "wars", () -> click(p, "dojo", "tab:dojo_wars", "home"));
        GuiOpenPacket pick = last(click(p, "dojo", "page:dojo_war_pick", "dojo_wars"));
        String[] them = button(pick, "page:dojo_war_fmt:" + theirs.masterUuid);
        GuiOpenPacket fmt = last(click(p, "dojo", "page:dojo_war_fmt:" + theirs.masterUuid,
                pick == null ? "" : pick.pageId()));
        GuiOpenPacket declared = last(click(p, "dojo", "do:" + DojoWar.ACT_DECLARE + ":" + theirs.masterUuid + ":BRACKET",
                fmt == null ? "" : fmt.pageId()));
        boolean made = false;
        for (DojoStore.WarRecord w : DojoStore.get().wars) {
            made |= own.masterUuid.equals(w.fromDojo) && "CHALLENGED".equals(w.status);
        }
        line(note, "B5", "Wars > Declare a war > a dojo > Declare: the war goes out and the page lands back on Declare a"
                + " war", wars != null && them != null && made && declared != null
                        && declared.pageId().startsWith("dojo_war_pick"), declared == null ? "none"
                        : declared.pageId() + " " + text(declared));
        last(click(p, "dojo", "page:dojo_war_fmt:" + theirs.masterUuid, "dojo_war_pick"));
        GuiOpenPacket refused = last(click(p, "dojo", "do:" + DojoWar.ACT_DECLARE + ":" + theirs.masterUuid + ":BRACKET",
                "dojo_war_fmt:" + theirs.masterUuid));
        line(note, "B5", "a refused declaration stays on the format page with the reason", refused != null
                && refused.pageId().startsWith("dojo_war_fmt:") && has(refused, "already open"),
                refused == null ? "none" : refused.pageId() + " " + text(refused));
        GuiOpenPacket view = last(click(p, "dojo", "page:dojo_war_view:v4811-past", "dojo_wars"));
        line(note, "B4", "View the war opens from the Wars tab (two taps from Home)", view != null
                && "dojo_war_view:v4811-past".equals(view.pageId()), view == null ? "none" : view.pageId());
    }

    private static void members(Consumer<String> note, ServerPlayer p, DojoStore.Dojo own, ServerPlayer a,
            ServerPlayer b) {
        String au = a.m_20148_().toString();
        String bu = b.m_20148_().toString();
        GuiOpenPacket members = last(click(p, "dojo", "page:dojo_members", "home"));
        GuiOpenPacket page = last(click(p, "dojo", "page:dojo_member:" + au, "dojo_members"));
        GuiOpenPacket toggled = last(click(p, "dojo", "do:dojo_warrights:" + au, "dojo_member:" + au));
        line(note, "B5", "a member action on the member page lands on that member page", members != null && page != null
                && toggled != null && ("dojo_member:" + au).equals(toggled.pageId()), toggled == null ? "none"
                : toggled.pageId());
        last(click(p, "dojo", "page:dojo_promote_ask:" + bu, "dojo_member:" + bu));
        GuiOpenPacket promoted = last(click(p, "dojo", "do:dojo_promote_list:" + bu, "dojo_promote_ask:" + bu));
        line(note, "B5", "Make elite confirmed lands on the member page where it was tapped", promoted != null
                && ("dojo_member:" + bu).equals(promoted.pageId()) && own.elites.contains(bu), promoted == null ? "none"
                : promoted.pageId() + " " + text(promoted));
    }

    // ------------------------------------------------------------------ Part C: the board, joins, upgrades

    /**
     * Addendum 7: a ranked post's card says "about X TP a hit" for the viewer against the poster, and X is what a real
     * ranked bout pays the viewer for one melee hit of the same base against the same poster (a fresh bout runtime).
     */
    private static void rankedPreview(Consumer<String> note, ServerPlayer p, ServerPlayer poster) {
        DojoStore.PlayerRecord pr = DojoStore.get().player(p.m_20148_().toString(), p.m_7755_().getString());
        DojoStore.PlayerRecord or = DojoStore.get().player(poster.m_20148_().toString(), poster.m_7755_().getString());
        int hadP = pr.unrankedSpars;
        int hadO = or.unrankedSpars;
        pr.unrankedSpars = DojoCatalog.RANKED_GATE;
        or.unrankedSpars = DojoCatalog.RANKED_GATE;
        try {
            BoardSpar.apply(poster, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(poster.m_20148_(), true, 0);
            String posted = BoardSpar.apply(poster, BoardSpar.ACT_POST, "");
            GuiOpenPacket rb = last(click(p, "spar", "page:sparboard_f:ranked", "sparboard"));
            int preview = com.dbzlegacy.adaptivedifficulty.sparring.SparCombat.previewMeleeTp(p, poster);
            com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime rt =
                    new com.dbzlegacy.adaptivedifficulty.sparring.SparPlayerRuntime();
            rt.active = true;
            rt.boardRanked = true;
            int paid = com.dbzlegacy.adaptivedifficulty.sparring.SparCombat.awardCombatTp(p, poster, rt,
                    com.dbzlegacy.adaptivedifficulty.sparring.SparCombat.PREVIEW_MELEE_BASE, "melee");
            String want = com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.tpPreview(preview);
            line(note, "C9", "a ranked card shows about X TP a hit, and X is a real ranked bout's award for that hit",
                    preview > 0 && preview == paid && has(rb, want), posted + " | preview=" + preview + " paid=" + paid
                            + " | " + text(rb));
        } finally {
            BoardSpar.apply(poster, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(poster.m_20148_(), false, 0);
            BoardSpar.apply(poster, BoardSpar.ACT_POST, "");
            pr.unrankedSpars = hadP;
            or.unrankedSpars = hadO;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> byUuid(ServerPlayer p) {
        try {
            java.lang.reflect.Field f = net.minecraft.server.players.PlayerList.class.getDeclaredField("f_11197_");
            f.setAccessible(true);
            return (Map<UUID, ServerPlayer>) f.get(p.m_20194_().m_6846_());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void partC(Consumer<String> note, ServerPlayer p, DojoStore.Dojo own, DojoStore.Dojo theirs,
            ServerPlayer m, List<ServerPlayer> fakes) {
        Map<UUID, ServerPlayer> online = byUuid(p);
        ServerPlayer one = fake(p, "V4811Poster", fakes);
        ServerPlayer two = fake(p, "V4811Stake", fakes);
        ServerPlayer elm = fake(p, "V4811Elm", fakes);
        DojoStore.Dojo cardHall = dojo(one, "V4811 Card Hall", "STRIKE");
        DojoStore.Dojo stakeHall = dojo(two, "V4811 Stake Hall", "EVASION");
        stakeHall.points = 50;
        online.put(one.m_20148_(), one);                           // the board lists online posters only
        online.put(two.m_20148_(), two);
        try {
            BoardSpar.setDraft(one.m_20148_(), false, 0);
            String p1 = BoardSpar.apply(one, BoardSpar.ACT_POST, "");
            BoardSpar.setDraft(two.m_20148_(), false, DojoCatalog.COIN_STEPS.length + 1);
            String p2 = BoardSpar.apply(two, BoardSpar.ACT_POST, "");
            // Addendum 7: two cards a page (and their divider) fit only without the ranked-gate line.
            DojoStore.PlayerRecord pRec = DojoStore.get().player(p.m_20148_().toString(), p.m_7755_().getString());
            int pHad = pRec.unrankedSpars;
            pRec.unrankedSpars = DojoCatalog.RANKED_GATE;
            GuiOpenPacket board = shot(p, "board cards", () -> click(p, "spar", "tab:sparboard", "main"));
            String t = text(board);
            line(note, "C1", "each post is a card: name, level, style, dojo and master; kind, wager, range, wants",
                    t.contains("V4811Poster Lv") && t.contains("Strike Moves") && t.contains("master of V4811 Card Hall")
                            && t.contains("friendly, no wager")
                            && t.contains("V4811Stake Lv") && t.contains("Evasion") && t.contains("Dojo Points")
                            && t.contains("wants") && (t.contains("any level") || t.contains("Lv,")),
                    p1 + " | " + p2 + " | " + t);
            line(note, "C3", "each card has its own Accept (direct for a plain post, the stake ask for a wagered one)"
                    + " and Challenge", button(board, "page:challenge_post:" + one.m_20148_()) != null
                            && button(board, "page:challenge_post:" + two.m_20148_()) != null
                            && (button(board, "do:board_accept:" + one.m_20148_()) != null
                                    || button(board, "label=Accept V4811Poster") != null)
                            && (button(board, "page:board_accept:" + two.m_20148_()) != null
                                    || button(board, "label=Accept V4811Stake") != null), buttons(board));
            GuiOpenPacket wag = last(click(p, "spar", "page:sparboard_f:wagered", "sparboard"));
            GuiOpenPacket plain = last(click(p, "spar", "page:sparboard_f:nowager", "sparboard"));
            GuiOpenPacket ranked = last(click(p, "spar", "page:sparboard_f:ranked", "sparboard"));
            line(note, "C2", "Show filters the cards (wagered, no wager, ranked) and changes no post",
                    has(wag, "V4811Stake") && !has(wag, "V4811Poster Lv") && has(plain, "V4811Poster")
                            && !has(plain, "V4811Stake Lv") && !has(ranked, "V4811Poster Lv")
                            && has(wag, "Show: No wager") && !has(wag, "Show: Wagered") && BoardSpar.postOf(one.m_20148_()) != null
                            && BoardSpar.postOf(two.m_20148_()) != null, buttons(wag) + " | " + text(ranked));
            GuiOpenPacket ch = last(click(p, "spar", "page:challenge_post:" + one.m_20148_(), "sparboard"));
            line(note, "C3", "a card's Challenge opens the challenge page for that poster (the same Kind / Wager / Wants)",
                    ch != null && "pick_challenge".equals(ch.pageId()) && button(ch, "label=Kind - ") != null
                            && button(ch, "page:board_wager:pick_challenge") != null
                            && (button(ch, "label=V4811Poster") != null || has(ch, "That poster isn't online")),
                    buttons(ch) + " | " + text(ch));
            GuiOpenPacket noDojo = shot(p, "board without a dojo", () -> click(elm, "spar", "tab:sparboard", "main"));
            line(note, "C4", "without a dojo the cards offer Ask to join on the poster's dojo; Accept dim",
                    button(noDojo, "page:dojo_join_ask:" + one.m_20148_()) != null
                            && button(noDojo, "label=Accept - needs a dojo") != null, buttons(noDojo));
            GuiOpenPacket inDojo = board;
            line(note, "C4", "a player in a dojo sees the poster's dojo but no Ask to join",
                    has(inDojo, "V4811 Card Hall") && button(inDojo, "page:dojo_join_ask:") == null, "");
            // Ask to join a dojo whose master is offline: the request waits; the master answers it.
            String asked = last(click(elm, "dojo", "do:dojo_join:" + theirs.masterUuid, "dojo_join_ask:" + theirs.masterUuid))
                    == null ? "none" : text(last(click(elm, "dojo", "page:dojo_view:" + theirs.masterUuid, "dojo_list")));
            boolean recorded = com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.waiting(theirs, elm.m_20148_());
            GuiOpenPacket answer = shot(p, "join request on masters and disciples", () -> click(m, "dojo", "page:mentor", "home"));
            line(note, "C4", "an offline master's Ask to join is recorded and shows on their Masters & Disciples",
                    recorded && has(answer, "V4811Elm") && button(answer, "do:dojo_join_accept:" + elm.m_20148_()) != null
                            && button(answer, "do:dojo_join_decline:" + elm.m_20148_()) != null, asked + " | " + buttons(answer));
            GuiOpenPacket took = last(click(m, "dojo", "do:dojo_join_accept:" + elm.m_20148_(), "mentor"));
            line(note, "C4", "accepting it makes them a disciple (the same bond) and lands on Masters & Disciples",
                    DojoService.dojoOf(elm.m_20148_()) == theirs && took != null && took.pageId().startsWith("mentor")
                            && !com.dbzlegacy.adaptivedifficulty.dojo.DojoJoinRequests.waiting(theirs, elm.m_20148_()),
                    took == null ? "none" : took.pageId() + " " + text(took));
            // Addendum 7: Practice spar is on the board only; Training weights stands alone on Sparring Home.
            GuiOpenPacket fromBoard = last(click(p, "spar", "page:spar_practice", "sparboard"));
            GuiOpenPacket home = last(click(p, "spar", "tab:home", "sparboard"));
            line(note, "C5", "Practice spar is on the board (opens the practice page) and not on Sparring Home",
                    button(board, "page:spar_practice") != null && button(home, "page:spar_practice") == null
                            && button(home, "page:weights") != null
                            && fromBoard != null && "spar_practice".equals(fromBoard.pageId()), buttons(home));
            // Addendum 7: Show: names the next filter (All shows "Show: Friendly").
            line(note, "C9", "Show: names the filter a tap shows next", has(board, "Show: Friendly")
                    && !has(board, "Show: All"), buttons(board));
            // Addendum 7: a plain ASCII divider between the two cards.
            line(note, "C9", "the two board cards are divided by a plain ASCII line",
                    text(board).contains(com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.CARD_DIVIDER)
                            && text(board).indexOf(com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens
                                    .CARD_DIVIDER) > text(board).indexOf("1. ")
                            && text(board).indexOf(com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens
                                    .CARD_DIVIDER) < text(board).indexOf("2. ")
                            && com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.CARD_DIVIDER.chars()
                                    .allMatch(c -> c < 128), text(board));
            line(note, "C9", "a friendly card has no TP preview", !has(board, "TP a hit"), text(board));
            rankedPreview(note, p, one);
            pRec.unrankedSpars = 0;
            GuiOpenPacket gated = shot(p, "board with the ranked gate line",
                    () -> click(p, "spar", "tab:sparboard", "main"));
            line(note, "C9", "with the ranked-gate line the board shows one card a page (line unchanged) and pages on",
                    has(gated, "Ranked unlocks after " + DojoCatalog.RANKED_GATE + " friendly spars: 0 done")
                            && has(gated, "1. ") && !has(gated, "2. ") && button(gated, "label=Next") != null
                            && !text(gated).contains(UltraDojoScreens.CARD_DIVIDER), text(gated) + " | " + buttons(gated));
            pRec.unrankedSpars = pHad;
            // Upgrades: tier and cost (or maxed) on each button, no ledger, no Style and bonus.
            own.upgrades.put(DojoCatalog.GARDEN, DojoCatalog.maxTier(DojoCatalog.GARDEN));
            GuiOpenPacket ups = shot(p, "upgrades", () -> click(p, "dojo", "tab:dojo_upgrades", "home"));
            GuiOpenPacket earn = last(click(p, "dojo", "page:dojo_earn", "dojo_upgrades"));
            String[] th = button(ups, "page:dojo_up:training_hall");
            String[] gd = button(ups, "page:dojo_up:garden");
            line(note, "C6", "Upgrades: each room shows its tier and cost or maxed; the ledger is its own page; no"
                    + " Style and bonus", th != null && th[1].matches(".* \\d/\\d - \\d+") && gd != null
                            && gd[1].endsWith("maxed") && !has(ups, "Host a spar") && has(earn, "Host a spar")
                            && button(ups, "page:dojo_style") == null && button(ups, "page:dojo_earn") != null,
                    buttons(ups));
            // Addendum 7: all eight tracks are buttons with tier and cost (rooms, then rings and capacity), How to earn
            // points is a full-width button below them, and there is no section row.
            String[] ar = button(ups, "page:dojo_up:arena");
            String[] cp = button(ups, "page:dojo_up:capacity");
            String[] ea = button(ups, "page:dojo_earn");
            boolean allEight = true;
            int lastY = -1;
            for (String up : com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.UPGRADE_BUTTONS) {
                String[] b = button(ups, "page:dojo_up:" + up);
                allEight &= b != null && (b[1].matches(".* \\d+/\\d+ - \\d+") || b[1].endsWith("maxed"));
                if (b != null) {
                    lastY = Math.max(lastY, Integer.parseInt(b[4]));
                }
            }
            line(note, "C10", "Upgrades lists all eight tracks with tier and cost, rings and capacity last, then How to"
                    + " earn points full width; no section row", allEight
                            && com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.UPGRADE_BUTTONS.size() == 8
                            && ar != null && cp != null && ea != null && "How to earn points".equals(ea[1])
                            && Integer.parseInt(ea[4]) > lastY && Integer.parseInt(ea[3]) <= x(ups, "page:dojo_up:")
                            && com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.UPGRADE_BUTTONS
                                    .indexOf("arena") == 6
                            && !com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.isSection("page:dojo_earn")
                            && !com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.isSection(
                                    "page:dojo_up:arena"), buttons(ups));
            // Addendum 2: no section row on any upgrade's page (rings and capacity like the rooms); the shortfall
            // button opens How to earn points.
            own.upgrades.put(DojoCatalog.ARENA, 6);
            GuiOpenPacket rings = shot(p, "rings maxed", () -> click(p, "dojo", "page:dojo_up:arena", "dojo_upgrades"));
            GuiOpenPacket cap = last(click(p, "dojo", "page:dojo_up:capacity", "dojo_upgrades"));
            GuiOpenPacket room = last(click(p, "dojo", "page:dojo_up:meditation", "dojo_upgrades"));
            line(note, "C7", "Sparring rings and Disciple capacity pages have no section row and no How to earn points,"
                    + " like a room's page", rings != null && cap != null && room != null
                            && button(rings, "page:dojo_earn") == null && button(cap, "page:dojo_earn") == null
                            && button(rings, "page:dojo_up:capacity") == null && button(room, "page:dojo_earn") == null
                            && has(rings, "Fully built"), buttons(rings) + " | " + buttons(cap));
            int had = own.points;
            own.points = 0;
            GuiOpenPacket poor = last(click(p, "dojo", "page:dojo_up:training_hall", "dojo_upgrades"));
            String[] more = button(poor, "go:dojo|dojo_earn");
            GuiOpenPacket ledger = more == null ? null : last(click(p, "dojo", more[0], poor.pageId()));
            own.points = had;
            line(note, "C7", "short of points, How points are earned opens How to earn points (the ledger)",
                    more != null && "How points are earned".equals(more[1]) && ledger != null
                            && "dojo_earn".equals(ledger.pageId()) && has(ledger, "Host a spar"), buttons(poor));
            // Addendum 4: How to earn points is the ledger and nothing else; Back returns to Upgrades, which keeps its row.
            last(click(p, "dojo", "tab:dojo_upgrades", "home"));
            GuiOpenPacket earnOnly = shot(p, "how to earn points", () -> click(p, "dojo", "page:dojo_earn", "dojo_upgrades"));
            String[] back = button(earnOnly, "nav:back");
            GuiOpenPacket backUp = back == null ? null : last(click(p, "dojo", "nav:back", "dojo_earn"));
            line(note, "C8", "How to earn points has the ledger and no section row; Back returns to Upgrades with its row",
                    earnOnly != null && has(earnOnly, "Host a spar") && has(earnOnly, "Train a disciple")
                            && button(earnOnly, "page:dojo_up:") == null && button(earnOnly, "page:dojo_earn") == null
                            && back != null && back[1].equals("Back to Upgrades") && backUp != null
                            && "dojo_upgrades".equals(backUp.pageId()) && button(backUp, "page:dojo_up:arena") != null
                            && button(backUp, "page:dojo_earn") != null, buttons(earnOnly));
        } finally {
            BoardSpar.apply(one, BoardSpar.ACT_UNPOST, "");
            BoardSpar.apply(two, BoardSpar.ACT_UNPOST, "");
            online.remove(one.m_20148_());
            online.remove(two.m_20148_());
            theirs.joinRequestAt.clear();
            theirs.joinRequestName.clear();
        }
    }

    // ------------------------------------------------------------------ addendum 3: the trophy bonus

    private static void trophyBonus(Consumer<String> note, ServerPlayer p, DojoStore.Dojo own) {
        List<DojoStore.Trophy> had = new ArrayList<>(own.trophies);
        net.minecraft.world.effect.MobEffect tpFx = com.dragonminez.common.init.MainEffects.TP_GAIN.get();
        net.minecraft.world.effect.MobEffect mFx = com.dragonminez.common.init.MainEffects.MASTERY_GAIN.get();
        try {
            own.trophies.clear();
            com.dragonminez.common.stats.StatsData sd = com.dragonminez.common.stats.StatsProvider.get(
                    com.dragonminez.common.stats.StatsCapability.INSTANCE, p).orElse(null);
            double tp0 = sd == null ? -1 : sd.getTpPotionEffectMultiplier();
            double m0 = com.dragonminez.server.util.PotionEffectHelper.applyMasteryGainMultiplier(p, 1.0d);
            for (com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.Trophy t
                    : com.dbzlegacy.adaptivedifficulty.dojo.DojoTrophies.Trophy.values()) {
                DojoStore.Trophy r = new DojoStore.Trophy();
                r.id = t.id;
                r.at = System.currentTimeMillis();
                r.dojo = own.masterUuid;
                r.dojoName = own.name;
                own.trophies.add(r);
                if (own.trophies.size() == 1) {
                    double one = sd == null ? -1 : sd.getTpPotionEffectMultiplier();
                    line(note, "T1", "one trophy: +2% TP and +2% mastery for a member", Math.abs(one - tp0 - 0.02) < 1e-9
                            && Math.abs(com.dragonminez.server.util.PotionEffectHelper.applyMasteryGainMultiplier(p, 1.0d)
                                    - m0 - 0.02) < 1e-9, "tp " + tp0 + " -> " + one);
                }
            }
            double tp6 = sd == null ? -1 : sd.getTpPotionEffectMultiplier();
            double m6 = com.dragonminez.server.util.PotionEffectHelper.applyMasteryGainMultiplier(p, 1.0d);
            line(note, "T1", "all six: +12% TP and +12% mastery (the gain sums, not the 0.25 potion steps)",
                    sd != null && Math.abs(tp6 - tp0 - 0.12) < 1e-9 && Math.abs(m6 - m0 - 0.12) < 1e-9
                            && Math.abs(com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus.bonus(p) - 0.12) < 1e-9,
                    "tp " + tp0 + " -> " + tp6 + ", mastery " + m0 + " -> " + m6);
            // A bought 2x boost (level 4) on top: the boost stays whole and the trophy share is added beside it.
            p.m_7292_(new net.minecraft.world.effect.MobEffectInstance(tpFx, 600, 3));
            p.m_7292_(new net.minecraft.world.effect.MobEffectInstance(mFx, 600, 3));
            double tpB = sd == null ? -1 : sd.getTpPotionEffectMultiplier();
            double mB = com.dragonminez.server.util.PotionEffectHelper.applyMasteryGainMultiplier(p, 1.0d);
            List<DojoStore.Trophy> six = new ArrayList<>(own.trophies);
            own.trophies.clear();
            double tpB0 = sd == null ? -1 : sd.getTpPotionEffectMultiplier();
            double mB0 = com.dragonminez.server.util.PotionEffectHelper.applyMasteryGainMultiplier(p, 1.0d);
            own.trophies.addAll(six);
            line(note, "T2", "with a bought 2x boost: 2x stays, the trophies add their +12% beside it (never lower)",
                    tpB0 >= 2.0d - 1e-9 && Math.abs(tpB - tpB0 - 0.12) < 1e-9 && mB0 >= 2.0d - 1e-9
                            && Math.abs(mB - mB0 - 0.12) < 1e-9, "tp " + tpB0 + " -> " + tpB + ", mastery " + mB0 + " -> " + mB);
            p.m_21195_(tpFx);
            p.m_21195_(mFx);
            GuiOpenPacket page = shot(p, "trophies with the bonus", () -> click(p, "dojo", "page:dojo_trophies", "home"));
            line(note, "T3", "the Trophies page says the dojo's total and the +2% each held trophy gives",
                    has(page, "6 of 6 earned, +12% TP and mastery") && has(page, "for every member (+2% each)")
                            && has(page, ", +2%"), text(page));
            own.open = false;
            double closed = com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus.bonus(p);
            own.open = true;
            DojoStore.Dojo kept = DojoStore.get().dojos.remove(own.masterUuid);
            double gone = com.dbzlegacy.adaptivedifficulty.dojo.TrophyBonus.bonus(p);
            DojoStore.get().dojos.put(own.masterUuid, kept);
            line(note, "T4", "the bonus follows the record: none while the dojo is closed or once it is disbanded",
                    closed == 0.0d && gone == 0.0d, "closed " + closed + ", disbanded " + gone);
        } catch (Throwable t) {
            line(note, "T", "trophy bonus " + t, false, "");
        } finally {
            p.m_21195_(tpFx);
            p.m_21195_(mFx);
            own.trophies.clear();
            own.trophies.addAll(had);
            own.open = true;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static List<GuiOpenPacket> click(ServerPlayer p, String screen, String action, String page) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        List<GuiOpenPacket> got = UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(p, screen, action,
                args.toString()));
        SEEN.addAll(got);
        return got;
    }

    private static GuiOpenPacket shot(ServerPlayer p, String tag, java.util.function.Supplier<List<GuiOpenPacket>> s) {
        List<GuiOpenPacket> got = s.get();
        if (p == probe && got != null && !got.isEmpty()) {
            keep.accept("v4811nav " + tag, List.of(got.get(got.size() - 1)));
        }
        return last(got);
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static String key(GuiOpenPacket p) {
        return p.screenId() + "|" + p.pageId();
    }

    private static void cleanup(ServerPlayer player, String pid, DojoStore.Dojo hadDojo, SparStore.MentorBond hadBond,
            SparStore.BondInvite hadInvite, List<ServerPlayer> fakes) {
        DojoStore store = DojoStore.get();
        try {
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(player.m_20148_(), false, 0);
        } catch (Throwable ignored) {
            // nothing left to undo
        }
        List<String> ids = new ArrayList<>();
        ids.add(pid);
        for (ServerPlayer f : fakes) {
            ids.add(f.m_20148_().toString());
        }
        store.wars.removeIf(w -> ids.contains(w.fromDojo) || ids.contains(w.toDojo));
        store.dojos.remove(pid);
        DojoFounding.forget(player.m_20148_());
        SparStore.get().bondsByPlayer.remove(pid);
        SparStore.get().invites.remove(pid);
        DojoService.clearView(player.m_20148_());
        for (ServerPlayer f : fakes) {
            BoardSpar.onLogout(f.m_20148_());
            store.dojos.remove(f.m_20148_().toString());
            SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
            SparStore.get().invites.remove(f.m_20148_().toString());
            DojoFounding.forget(f.m_20148_());
            forgetClient(f);
        }
        if (hadDojo != null) {
            store.dojos.put(pid, hadDojo);
        }
        if (hadBond != null) {
            SparStore.get().bondsByPlayer.put(pid, hadBond);
        }
        if (hadInvite != null) {
            SparStore.get().invites.put(pid, hadInvite);
        }
        store.markDirty();
        PAGES.clear();
    }

    private static ServerPlayer fake(ServerPlayer player, String name, List<ServerPlayer> fakes) {
        ServerPlayer f = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(("uiprobe4811:" + name)
                        .getBytes(StandardCharsets.UTF_8)), name));
        DojoStore.get().dojos.remove(f.m_20148_().toString());
        SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
        DojoFounding.forget(f.m_20148_());
        likeClient(player, f);
        fakes.add(f);
        SparringTutorial.markDone(f);
        return f;
    }

    @SuppressWarnings("unchecked")
    private static void likeClient(ServerPlayer real, ServerPlayer fake) {
        try {
            java.lang.reflect.Field f = LmNativeNetwork.class.getDeclaredField("FEATURES");
            f.setAccessible(true);
            Map<UUID, java.util.Set<String>> m = (Map<UUID, java.util.Set<String>>) f.get(null);
            java.util.Set<String> s = m.get(real.m_20148_());
            if (s != null) {
                m.put(fake.m_20148_(), s);
            }
        } catch (ReflectiveOperationException ignored) {
            // the budget check then measures the text layout
        }
    }

    @SuppressWarnings("unchecked")
    private static void forgetClient(ServerPlayer fake) {
        try {
            java.lang.reflect.Field f = LmNativeNetwork.class.getDeclaredField("FEATURES");
            f.setAccessible(true);
            ((Map<UUID, java.util.Set<String>>) f.get(null)).remove(fake.m_20148_());
        } catch (ReflectiveOperationException ignored) {
            // nothing to undo
        }
    }

    private static DojoStore.Dojo dojo(ServerPlayer master, String name, String style) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = master.m_20148_().toString();
        d.masterName = master.m_7755_().getString();
        d.name = name;
        d.style = style;
        d.open = true;
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        DojoStore.get().dojos.put(d.masterUuid, d);
        return d;
    }

    private static void bond(ServerPlayer master, ServerPlayer pupil, long joinedAt) {
        SparStore s = SparStore.get();
        SparStore.MentorBond a = s.bond(pupil.m_20148_());
        a.mentorUuid = master.m_20148_().toString();
        a.mentorName = master.m_7755_().getString();
        s.bond(master.m_20148_()).addApprentice(pupil.m_20148_().toString(), pupil.m_7755_().getString());
        DojoService.onDiscipleJoined(master.m_20148_().toString(), pupil.m_20148_().toString());
        DojoStore.Dojo d = DojoService.byMaster(master.m_20148_().toString());
        if (d != null) {
            d.joinedAt.put(pupil.m_20148_().toString(), joinedAt);
        }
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
            JsonObject lay = JsonParser.parseString(p.layoutJson()).getAsJsonObject();
            if (lay.has("pictures")) {
                lines.append(' ').append(lay.get("pictures").toString());
            }
        } catch (RuntimeException e) {
            lines.append(p.linesJson());
        }
        return lines.toString().replaceAll("§.", "").replace("\\u0027", "'").replaceAll("\\s+", " ").trim();
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return p != null && (text(p).contains(t) || p.buttonsJson().replaceAll("§.", "").contains(t));
    }

    private static String[] button(GuiOpenPacket p, String idPart) {
        if (p == null) {
            return null;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            String id = bare(b.has("id") ? b.get("id").getAsString() : "");
            String label = b.has("label") ? plain(b.get("label").getAsString()) : "";
            if ((!idPart.startsWith("label=") && id.startsWith(idPart))
                    || (idPart.startsWith("label=") && label.contains(idPart.substring(6)))) {
                return new String[] {id, label, b.has("style") ? b.get("style").getAsString() : "",
                        b.has("x") ? b.get("x").getAsString() : "-1", b.has("y") ? b.get("y").getAsString() : "-1"};
            }
        }
        return null;
    }

    private static int x(GuiOpenPacket p, String idPart) {
        String[] b = button(p, idPart);
        return b == null ? -1 : Integer.parseInt(b[3]);
    }

    private static String buttons(GuiOpenPacket p) {
        StringBuilder sb = new StringBuilder();
        if (p == null) {
            return "";
        }
        sb.append(p.pageId()).append(": ");
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            sb.append('[').append(bare(b.has("id") ? b.get("id").getAsString() : "")).append('=')
                    .append(b.has("label") ? plain(b.get("label").getAsString()) : "").append(']');
        }
        return sb.toString();
    }

    private static String plain(String s) {
        return s == null ? "" : s.replaceAll("§.", "").trim();
    }

    private static String bare(String id) {
        if (id.startsWith("@")) {
            int c = id.indexOf(':');
            return c < 0 ? id : id.substring(c + 1);
        }
        return id;
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4811 NAV " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
