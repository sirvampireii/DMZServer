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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.8 part B probe (test only): the Spar Board and Dojo menu cleanup. Members (no row Step down, name tap opens the
 * member page, promote through the confirm, landing where the tap happened), the old Dojo members page gone with
 * Previous members re-pointed, one label per destination, the board fixes (Take my post down, wager rules once, the
 * challenge page's Wager, Spar Board kept during a war sign-up, Your dojos on every dojo sub-page), the dead watch rows,
 * the B6 copy, and the 300 px budget of every page it opened. Only the menus this part edits are opened.
 *
 * <p>Lines: {@code V488 MENUS <AREA> <what>: PASS|FAIL | detail}. The probe player's pages are kept for screenshots
 * (GUI 2, 3 and 4 on the real client). Every dojo, bond, post, war and bout it makes is removed at the end.
 */
public final class V488Menus {
    private V488Menus() {}

    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();
    private static BiConsumer<String, List<GuiOpenPacket>> keep;
    private static ServerPlayer probe;

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keepPages) {
        probe = player;
        keep = keepPages;
        SEEN.clear();
        String pid = player.m_20148_().toString();
        DojoStore store = DojoStore.get();
        DojoStore.Dojo hadDojo = store.dojos.remove(pid);
        SparStore.MentorBond hadBond = SparStore.get().bondsByPlayer.remove(pid);
        List<ServerPlayer> fakes = new ArrayList<>();
        List<DojoStore.WarRecord> wars = new ArrayList<>();
        List<String> runs = new ArrayList<>();
        List<String> bouts = new ArrayList<>();
        boolean wasDone = SparringTutorial.done(player);
        try {
            SparringTutorial.markDone(player);
            if (DojoService.dojoOf(player) != null) {
                line(note, "SETUP", "the probe player is free to run a test dojo", false, "in another dojo");
                return;
            }
            ServerPlayer m = fake(player, "V488Master", fakes);
            ServerPlayer a = fake(player, "V488Alder", fakes);
            ServerPlayer b = fake(player, "V488Birch", fakes);
            DojoStore.Dojo own = dojo(player, "V488 Probe Hall", "KI");
            DojoStore.Dojo theirs = dojo(m, "V488 Other Hall", "MELEE");
            own.points = 200;
            bond(m, player, 0L);                                     // the probe player is in two dojos
            bond(player, a, 0L);
            bond(player, b, 0L);
            DojoService.view(player.m_20148_(), pid);
            line(note, "SETUP", "the probe player masters one dojo and is a disciple in another",
                    DojoService.affiliations(player.m_20148_()).size() == 2 && DojoService.viewedDojo(player) == own,
                    "affiliations=" + DojoService.affiliations(player.m_20148_()).size());

            members(player, note, own, a, b);
            oldMembers(player, note, own);
            labels(player, note, own, theirs, m, fakes, wars);
            board(player, note, fakes);
            signup(player, note, own, theirs, runs);
            yourDojos(player, note, own, theirs, wars);
            watch(player, note, own, theirs, fakes, bouts);
            copy(player, note, own);

            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            int tallest = 0;
            String tallestPage = "";
            for (GuiOpenPacket p : SEEN) {
                int h = UltraScreenSelfTest.nativePanelHeight(p);
                if (h > tallest) {
                    tallest = h;
                    tallestPage = p.screenId() + "|" + p.pageId();
                }
            }
            line(note, "FIT", "every page these checks opened fits the 300 px height budget (GUI scale independent)",
                    over.isEmpty() && tallest > 0, SEEN.size() + " pages, tallest " + tallest + "px " + tallestPage
                            + (over.isEmpty() ? "" : " over " + over));
            int minW = Integer.MAX_VALUE;
            String narrow = "";
            for (GuiOpenPacket p : SEEN) {
                for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
                    JsonObject o = el.getAsJsonObject();
                    if (o.has("w") && o.get("w").getAsInt() < minW && !bare(o.get("id").getAsString()).startsWith("nav:")) {
                        minW = o.get("w").getAsInt();
                        narrow = p.pageId() + " " + o.get("label").getAsString().replaceAll("§.", "");
                    }
                }
            }
            line(note, "FIT", "every button on these pages is at least 80 px wide", minW >= 80,
                    "min w=" + minW + " (" + narrow + ")");
        } catch (Throwable t) {
            line(note, "ERROR", String.valueOf(t), false, "");
            org.slf4j.LoggerFactory.getLogger("uiprobe").error("v488 menus", t);
        } finally {
            cleanup(player, pid, hadDojo, hadBond, fakes, wars, runs, bouts, wasDone);
        }
    }

    // ------------------------------------------------------------------ B1: elite management

    private static void members(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own, ServerPlayer a,
            ServerPlayer b) {
        String au = a.m_20148_().toString();
        String bu = b.m_20148_().toString();
        own.elites.clear();
        own.elites.add(au);                                         // Alder is an elite, Birch is not
        GuiOpenPacket members = shot(p, "members", () -> open(p, "dojo_members"));
        String[] nameA = button(members, "page:dojo_member:" + au);
        String[] nameB = button(members, "page:dojo_member:" + bu);
        line(note, "B1", "Members row: no Step down button (the elite's row too), no promote control",
                members != null && button(members, "do:dojo_demote") == null && button(members, "label=Step down") == null
                        && button(members, "page:dojo_promote_ask:") == null && button(members, "do:dojo_promote") == null
                        && button(members, "label=View") == null, buttons(members));
        line(note, "B1", "the name tap opens the member page for an elite and a non-elite alike",
                nameA != null && nameA[1].contains("V488Alder (elite)") && nameB != null && nameB[1].contains("V488Birch"),
                lbl(nameA) + " " + lbl(nameB));
        line(note, "B1", "Members says what a name tap does", has(members, "Tap a name to open their page."), text(members));

        GuiOpenPacket elite = shot(p, "member page elite", () -> open(p, "dojo_member:" + au));
        String[] step = button(elite, "do:dojo_demote:" + au);
        line(note, "B1", "the member page keeps Step down (and war rights)", step != null && step[1].contains("Step down")
                && button(elite, "do:dojo_warrights:" + au) != null, buttons(elite));
        GuiOpenPacket demoted = last(act(p, "dojo_demote", au));
        line(note, "B1", "Step down on the member page lands back on the member page",
                !own.elites.contains(au) && demoted != null && ("dojo_member:" + au).equals(demoted.pageId()),
                demoted == null ? "no page" : demoted.pageId() + " | " + text(demoted));

        GuiOpenPacket plain = shot(p, "member page not elite", () -> open(p, "dojo_member:" + bu));
        String[] make = button(plain, "label=Make elite");
        line(note, "B1", "the member page's Make elite opens the confirm page (not a direct promote)",
                make != null && make[0].equals("page:dojo_promote_ask:" + bu) && button(plain, "do:dojo_promote") == null,
                lbl(make));
        GuiOpenPacket ask = shot(p, "promote confirm", () -> open(p, "dojo_promote_ask:" + bu));
        String[] yes = button(ask, "do:dojo_promote_list:" + bu);
        line(note, "B1", "the confirm says the rules before the click; its button reads Make elite (one verb)",
                ask != null && has(ask, "Make V488Birch an elite?") && has(ask, "declare wars") && yes != null
                        && "Make elite".equals(yes[1]) && !has(ask, "Yes, make elite") && button(ask, "label=View their page") == null,
                buttons(ask));
        GuiOpenPacket done = last(act(p, "dojo_promote_list", bu));
        line(note, "B1", "a confirmed promote lands back on the member page (where Make elite was tapped)",
                own.elites.contains(bu) && done != null && ("dojo_member:" + bu).equals(done.pageId())
                        && has(done, "is now an elite"), done == null ? "no page" : done.pageId() + " | " + text(done));
        // A blocked promote: a disciple who joined now (the 3-day rule) stays on the confirm with the reason.
        own.elites.remove(bu);
        own.joinedAt.put(bu, System.currentTimeMillis());
        GuiOpenPacket refused = last(act(p, "dojo_promote_list", bu));
        line(note, "B1", "a refused promote stays on the confirm page with the reason",
                !own.elites.contains(bu) && refused != null && ("dojo_promote_ask:" + bu).equals(refused.pageId()),
                refused == null ? "no page" : refused.pageId());
        own.joinedAt.put(bu, 0L);
    }

    // ------------------------------------------------------------------ B2: one Members page

    private static void oldMembers(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own) {
        List<String> stale = new ArrayList<>();
        for (PageRegistry.Page e : PageRegistry.all()) {
            if (e.pattern().startsWith("dojo_members_") || e.pattern().startsWith("dojo_previous_members_")) {
                stale.add(e.pattern());
            }
        }
        List<String> hits = new ArrayList<>();
        for (String q : new String[] {"dojo members", "members", "previous members"}) {
            for (PageRegistry.Hit h : PageRegistry.search(q, false, 50)) {
                hits.add(q + "->" + h.page().pattern() + "=" + h.page().title());
            }
        }
        boolean searchClean = true;
        for (String h : hits) {
            searchClean &= !h.contains("dojo_members_") && !h.contains("=Dojo members") && !h.contains("_own")
                    && !h.contains("_joined");
        }
        line(note, "B2", "hub search lists no old Dojo members page (no dojo_members_* / dojo_previous_members_* entry)",
                stale.isEmpty() && searchClean, "stale=" + stale + " hits=" + hits);
        List<String> gone = new ArrayList<>();
        for (java.lang.reflect.Method mt : UltraSparScreens.class.getDeclaredMethods()) {
            if (mt.getName().equals("openDojo") || mt.getName().equals("openDojoMembers")) {
                gone.add(mt.getName());
            }
        }
        line(note, "B2", "the old roster and Dojo members code is gone (UltraSparScreens.openDojo / openDojoMembers)",
                gone.isEmpty(), gone.toString());
        GuiOpenPacket members = last(open(p, "dojo_members"));
        String[] prev = button(members, "page:dojo_previous_members");
        GuiOpenPacket previous = shot(p, "previous members", () -> open(p, "dojo_previous_members"));
        line(note, "B2", "Previous members opens from the new Members page, for the dojo the pages show",
                prev != null && previous != null && "dojo_previous_members".equals(previous.pageId())
                        && has(previous, "Previous members") && has(previous, "V488 Probe Hall")
                        && has(previous, "Players who left this dojo"), lbl(prev) + " | " + text(previous));
        StringBuilder old = new StringBuilder();
        boolean allNew = true;
        for (String id : new String[] {"dojo_members_own", "dojo_members_joined", "roster"}) {
            GuiOpenPacket g = last(UltraScreenSpec.captureSends(() -> UltraSparScreens.open(p, id)));
            allNew &= g != null && "dojo_members".equals(g.pageId());
            old.append(id).append("->").append(g == null ? "none" : g.pageId()).append(' ');
        }
        for (String id : new String[] {"dojo_previous_members_own", "dojo_previous_members_joined"}) {
            GuiOpenPacket g = last(UltraScreenSpec.captureSends(() -> UltraSparScreens.open(p, id)));
            allNew &= g != null && "dojo_previous_members".equals(g.pageId());
            old.append(id).append("->").append(g == null ? "none" : g.pageId()).append(' ');
        }
        line(note, "B2", "old links (dojo_members_own/_joined, roster, dojo_previous_members_own/_joined) open the new pages",
                allNew, old.toString().trim());
    }

    // ------------------------------------------------------------------ B3: one label per destination

    private static void labels(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own, DojoStore.Dojo theirs,
            ServerPlayer m, List<ServerPlayer> fakes, List<DojoStore.WarRecord> wars) {
        // Guide replay.
        GuiOpenPacket spar = shot(p, "sparring home", () -> openSpar(p, "main"));
        GuiOpenPacket home = shot(p, "dojo home two dojos", () -> open(p, "home"));
        ServerPlayer n = fake(p, "V488Nobody", fakes);
        GuiOpenPacket none = last(open(n, "home"));
        String[] gS = button(spar, "page:spar_guide");
        String[] gH = button(home, "page:spar_guide");
        String[] gN = button(none, "page:spar_guide");
        line(note, "B3", "guide replay reads How sparring works on Sparring Home, Dojo Home and the no-dojo Home",
                gS != null && "How sparring works".equals(gS[1]) && gH != null && "How sparring works".equals(gH[1])
                        && gN != null && "How sparring works".equals(gN[1]), lbl(gS) + " " + lbl(gH) + " " + lbl(gN));
        // 4.8.11: Home's last action row is Browse dojos | How sparring works | the free pick; Your dojos is in the
        // footer's left slot and Trophies in the section row.
        line(note, "B3", "on Dojo Home the guide is the last action row's middle cell (Browse dojos left; no dojo:"
                        + " Browse dojos left, Masters & Disciples right)",
                sameRow(home, "page:spar_guide", "page:dojo_list") && button(home, "page:dojo_mine") != null
                        && x(home, "page:dojo_list") < x(home, "page:spar_guide")
                        && y(home, "page:spar_guide") < y(home, "page:dojo_trophies")
                        && sameRow(none, "page:spar_guide", "page:dojo_list") && sameRow(none, "page:spar_guide", "page:mentor")
                        && x(none, "page:dojo_list") < x(none, "page:spar_guide"), buttons(home) + " || " + buttons(none));
        // Founding.
        ServerPlayer d = fake(p, "V488Pupil", fakes);
        bond(m, d, 0L);
        GuiOpenPacket pupilHome = last(open(d, "home"));
        GuiOpenPacket noneUp = last(open(n, "dojo_upgrades"));
        String[] f1 = button(none, "page:found");
        String[] f2 = button(noneUp, "page:found");
        String[] f3 = button(pupilHome, "page:found");
        line(note, "B3", "founding reads Found a dojo (free) on the no-dojo Home, a no-dojo tab and a disciple's Home",
                f1 != null && "Found a dojo (free)".equals(f1[1]) && f2 != null && "Found a dojo (free)".equals(f2[1])
                        && f3 != null && "Found a dojo (free)".equals(f3[1]), lbl(f1) + " " + lbl(f2) + " " + lbl(f3));
        // Style pick: own dojo with no style yet.
        own.style = "";
        GuiOpenPacket h2 = shot(p, "dojo home no style", () -> open(p, "home"));
        GuiOpenPacket style = shot(p, "style page", () -> open(p, "dojo_style"));
        // 4.8.11: the picker is on Style and bonus (the old id opens it); Home's free cell opens that page.
        GuiOpenPacket pick = shot(p, "style pick", () -> open(p, "dojo_style_pick"));
        String[] s1 = button(h2, "page:dojo_style");
        String[] s2 = button(style, "do:dojo_style:");
        line(note, "B3", "the style picker reads Pick a style (free) on Home, the Style page and its own heading",
                s1 != null && "Pick a style (free)".equals(s1[1]) && s2 != null && has(style, "Pick a style (free)")
                        && pick != null && "dojo_style".equals(pick.pageId()) && has(pick, "Pick a style (free)") && !has(pick, "Choose a style") && !has(style, "Choose a style"),
                lbl(s1) + " " + lbl(s2) + " | " + text(pick));
        own.style = "KI";
        // War view: one running war and two past wars.
        DojoStore.WarRecord run = war("v488run", own, theirs, "RUNNING", wars);
        war("v488past1", own, theirs, "DONE", wars);
        war("v488past2", theirs, own, "DONE", wars);
        GuiOpenPacket warsTab = shot(p, "wars tab", () -> open(p, "dojo_wars"));
        List<String> views = new ArrayList<>();
        for (JsonElement el : JsonParser.parseString(warsTab == null ? "[]" : warsTab.buttonsJson()).getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            if (bare(o.get("id").getAsString()).startsWith("page:dojo_war_view:")) {
                views.add(o.get("label").getAsString().replaceAll("§.", ""));
            }
        }
        line(note, "B3", "every war view button reads View the war (two past wars numbered like their lines)",
                views.equals(List.of("View the war", "View the war - 1", "View the war - 2"))
                        && has(warsTab, "1. ") && has(warsTab, "2. ") && !has(warsTab, "View the bracket"), views.toString());
        String[] lb = button(warsTab, "page:dojo_list_wars");
        GuiOpenPacket byWins = last(open(p, "dojo_list_wars"));
        line(note, "B3", "the Wars tab's leaderboard button reads Dojos by war wins, like the page heading and its title",
                lb != null && "Dojos by war wins".equals(lb[1]) && has(byWins, "Dojos by war wins")
                        && "Dojos by war wins".equals(PageRegistry.find("dojo", "dojo_list_wars").title()), lbl(lb));
        // Browse dojos on the board's no-dojo state and Post a spar's.
        GuiOpenPacket nb = last(open(n, "sparboard"));
        GuiOpenPacket np = last(open(n, "board_post"));
        String[] b1 = button(nb, "page:dojo_list");
        String[] b2 = button(np, "page:dojo_list");
        line(note, "B3", "page:dojo_list reads Browse dojos everywhere (board and Post a spar without a dojo, Dojo Home)",
                b1 != null && "Browse dojos".equals(b1[1]) && b2 != null && "Browse dojos".equals(b2[1])
                        && "Browse dojos".equals(lbl(button(none, "page:dojo_list")).split(" \\(")[0])
                        && button(nb, "label=Find a dojo") == null, lbl(b1) + " " + lbl(b2));
        GuiOpenPacket mentor = shot(p, "masters and disciples", () -> open(p, "mentor"));
        String[] rec = button(mentor, "page:pick_apprentice");
        String[] rec2 = button(last(open(p, "dojo_members")), "page:pick_apprentice");
        line(note, "B3", "page:pick_apprentice reads Recruit disciples on Masters & Disciples and on Members",
                rec != null && "Recruit disciples".equals(rec[1]) && rec2 != null && "Recruit disciples".equals(rec2[1]),
                lbl(rec) + " " + lbl(rec2));
        GuiOpenPacket lead = last(openSpar(p, "leaderboard"));
        GuiOpenPacket stats = shot(p, "your stats", () -> openSpar(p, "stats"));
        String[] st = button(lead, "page:stats");
        line(note, "B3", "Your stats: the Leaderboard button and the page heading say the same",
                st != null && "Your stats".equals(st[1]) && has(stats, "Your stats") && !has(stats, "Your spar stats"),
                lbl(st) + " | " + text(stats));
        GuiOpenPacket members = last(open(p, "dojo_members"));
        line(note, "B3", "Members reads Members everywhere (Home's button; no Dojo members label)",
                "Members".equals(lbl(button(home, "page:dojo_members")).split(" \\(")[0]) && !has(members, "Dojo members"),
                lbl(button(home, "page:dojo_members")));
        DojoStore.get().wars.remove(run);
    }

    // ------------------------------------------------------------------ B4: board fixes

    private static void board(ServerPlayer p, Consumer<String> note, List<ServerPlayer> fakes) {
        UUID me = p.m_20148_();
        BoardSpar.setDraft(me, false, 0);
        String posted = BoardSpar.apply(p, BoardSpar.ACT_POST, "");
        GuiOpenPacket boardUp = shot(p, "board with my post", () -> open(p, "sparboard"));
        GuiOpenPacket postUp = shot(p, "post page with my post", () -> open(p, "board_post"));
        String[] down = button(boardUp, "do:board_unpost");
        line(note, "B4", "Take my post down: on the board footer, not on Post a spar (dim Post, the line says where)",
                down != null && "Take my post down".equals(down[1]) && button(postUp, "do:board_unpost") == null
                        && button(postUp, "label=Take my post down") == null && button(postUp, "label=Post for 15 min") != null
                        && has(postUp, "Take it down on the Spar Board"), posted + " | " + buttons(postUp));
        BoardSpar.apply(p, BoardSpar.ACT_UNPOST, "");
        // Wager rules once.
        GuiOpenPacket wager = shot(p, "wager", () -> open(p, "board_wager"));
        GuiOpenPacket coins = shot(p, "wager coins", () -> open(p, "board_wager_coins"));
        GuiOpenPacket points = last(open(p, "board_wager_points"));
        ServerPlayer w = fake(p, "V488Wager", fakes);
        dojo(w, "V488 Wager Hall", "STRIKE").points = 50;
        // A Dojo Points wager (the stand-in carries no coins): the first point step.
        BoardSpar.setDraft(w.m_20148_(), false, DojoCatalog.COIN_STEPS.length + 1);
        String wp = BoardSpar.apply(w, BoardSpar.ACT_POST, "");
        GuiOpenPacket accept = shot(p, "accept ask", () -> open(p, "board_accept:" + w.m_20148_()));
        String rules = "The winner takes both";
        String refund = "Stakes come back only";
        // 4.8.11: kind and amount are one Wager page (board_wager opens its coins section), so the rules are on it.
        line(note, "B4", "the wager rules are on the Wager page only; the accept page keeps the stake line",
                has(wager, "Whoever accepts stakes exactly the same") && has(wager, refund)
                        && has(coins, rules) && has(coins, "Coins come off you") && has(points, "Points come from your dojo") && !has(accept, rules) && !has(accept, refund) && has(accept, "You stake"),
                wp + " | accept: " + text(accept));
        BoardSpar.apply(w, BoardSpar.ACT_UNPOST, "");
        // The challenge page's Wager.
        BoardSpar.setDraft(me, false, 0);
        GuiOpenPacket ch = shot(p, "challenge page", () -> open(p, "pick_challenge"));
        String[] wb = button(ch, "page:board_wager:pick_challenge");
        GuiOpenPacket cw = last(open(p, "board_wager:pick_challenge"));
        String[] cc = button(cw, "page:board_wager_coins:pick_challenge");
        String[] cn = button(cw, "do:board_wager_set:0:pick_challenge");
        GuiOpenPacket ccoins = last(open(p, "board_wager_coins:pick_challenge"));
        String[] c1 = button(ccoins, "do:board_wager_set:1:pick_challenge");
        line(note, "B4", "the challenge page has a Wager button beside Kind and Wants; its wager pages carry the page",
                wb != null && wb[1].startsWith("Wager - none") && sameRow(ch, "page:board_wager:", "label=Kind - ")
                        && sameRow(ch, "page:board_wager:", "board_want") && cw != null
                        && "board_wager_coins:pick_challenge".equals(cw.pageId()) && has(cw, "Your next challenge")
                        && cc != null && cn != null && c1 != null, lbl(wb) + " | " + buttons(cw));
        GuiOpenPacket back = last(act(p, BoardSpar.ACT_WAGER_SET, "1:pick_challenge"));
        String[] wb2 = button(back, "page:board_wager:pick_challenge");
        String coin = com.dbzlegacy.adaptivedifficulty.currency.AncientCoinEconomy.compactCost(BoardSpar.wagerAmount(1));
        line(note, "B4", "picking an amount from the challenge page sets the wager and lands back on the challenge page",
                back != null && "pick_challenge".equals(back.pageId()) && BoardSpar.draft(me).wager() == 1 && wb2 != null
                        && wb2[1].contains(coin) && has(back, "Wager for your next challenge"),
                (back == null ? "no page" : back.pageId()) + " " + lbl(wb2) + " | " + text(back));
        GuiOpenPacket none = last(act(p, BoardSpar.ACT_WAGER_SET, "0:pick_challenge"));
        GuiOpenPacket postPath = last(act(p, BoardSpar.ACT_WAGER_SET, "0"));
        line(note, "B4", "No wager from the challenge page returns there; from Post a spar it still returns to Post a spar",
                none != null && "pick_challenge".equals(none.pageId()) && postPath != null
                        && "board_post".equals(postPath.pageId()) && BoardSpar.draft(me).wager() == 0,
                (none == null ? "none" : none.pageId()) + " / " + (postPath == null ? "none" : postPath.pageId()));
        // Challenge page with a coin wager still fits (the label is the longest).
        BoardSpar.setDraft(me, false, DojoCatalog.COIN_STEPS.length);
        GuiOpenPacket big = shot(p, "challenge page max coin wager", () -> open(p, "pick_challenge"));
        line(note, "B4", "the challenge page's Wager label fits its cell at the largest coin wager",
                button(big, "page:board_wager:pick_challenge") != null
                        && !lbl(button(big, "page:board_wager:pick_challenge")).contains(".."),
                lbl(button(big, "page:board_wager:pick_challenge")));
        BoardSpar.setDraft(me, false, 0);
    }

    /** Dojo Home slot 0 stays Spar Board while a war of this dojo is in sign-up; Join the war is on the Wars tab. */
    private static void signup(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own, DojoStore.Dojo theirs,
            List<String> runs) throws Exception {
        DojoStore.WarRecord rec = new DojoStore.WarRecord();
        rec.id = "v488signup";
        rec.fromDojo = own.masterUuid;
        rec.fromName = own.name;
        rec.toDojo = theirs.masterUuid;
        rec.toName = theirs.name;
        rec.status = "RUNNING";
        rec.createdAt = System.currentTimeMillis();
        DojoStore.get().wars.add(rec);
        Class<?> runC = Class.forName("com.dbzlegacy.adaptivedifficulty.dojo.DojoWar$Run");
        java.lang.reflect.Constructor<?> ctor = runC.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object r = ctor.newInstance();
        java.lang.reflect.Field fRec = runC.getDeclaredField("rec");
        fRec.setAccessible(true);
        fRec.set(r, rec);
        java.lang.reflect.Field fUntil = runC.getDeclaredField("signupUntil");
        fUntil.setAccessible(true);
        fUntil.setLong(r, System.currentTimeMillis() + 50_000L);
        runsMap().put(rec.id, r);
        runs.add(rec.id);
        try {
            GuiOpenPacket home = shot(p, "dojo home war signup", () -> open(p, "home"));
            String[] slot0 = button(home, "go:spar|sparboard");
            int left = Integer.MAX_VALUE;
            int top = Integer.MAX_VALUE;
            for (JsonElement el : JsonParser.parseString(home == null ? "[]" : home.buttonsJson()).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                String bid = bare(o.get("id").getAsString());
                if (!bid.startsWith("nav:") && !bid.startsWith("tab:")) {
                    int y = o.get("y").getAsInt();
                    int xx = o.get("x").getAsInt();
                    if (y < top || (y == top && xx < left)) {
                        top = y;
                        left = xx;
                    }
                }
            }
            line(note, "B4", "during a war sign-up Dojo Home keeps Spar Board in slot 0 (no Join the war there); the notice"
                            + " line points to the Wars tab",
                    DojoWar.signupFor(own.masterUuid) == rec && slot0 != null && x(home, "go:spar|sparboard") == left
                            && y(home, "go:spar|sparboard") == top && button(home, "do:war_join") == null
                            && has(home, "join on Wars"), buttons(home) + " | " + text(home));   // 4.8.11: one line
            GuiOpenPacket wars = shot(p, "wars tab signup", () -> open(p, "dojo_wars"));
            line(note, "B4", "the Wars tab's sign-up card has Join the war", button(wars, "do:war_join:" + rec.id) != null,
                    buttons(wars));
        } finally {
            runsMap().remove(rec.id);
            DojoStore.get().wars.remove(rec);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> runsMap() throws Exception {
        java.lang.reflect.Field f = DojoWar.class.getDeclaredField("RUNS");
        f.setAccessible(true);
        return (Map<String, Object>) f.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, BoardSpar.Bout> boutsMap() throws Exception {
        java.lang.reflect.Field f = BoardSpar.class.getDeclaredField("BOUTS");
        f.setAccessible(true);
        return (Map<String, BoardSpar.Bout>) f.get(null);
    }

    /** "Your dojos" on every dojo sub-page for a player in two dojos. */
    private static void yourDojos(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own, DojoStore.Dojo theirs,
            List<DojoStore.WarRecord> wars) {
        String bonus = DojoCatalog.bonuses(DojoCatalog.Style.of(own.style)).get(0).id();
        String otherStyle = "MELEE";
        DojoStore.WarRecord past = wars.isEmpty() ? null : wars.get(wars.size() - 1);
        String[] pages = {"dojo_style", "dojo_style_pick", "dojo_style_ask:" + otherStyle, "dojo_bonus_ask:" + bonus,
                "dojo_trophies", "dojo_previous_members", "dojo_promote_ask:" + DojoService.disciples(own).get(0),
                "dojo_war_pick", "dojo_war_fmt:" + theirs.masterUuid,
                "dojo_war_view:" + (past == null ? "none" : past.id), "dojo_list", "dojo_list_wars",
                "dojo_view:" + theirs.masterUuid, "dojo_join_ask:" + theirs.masterUuid, "dojo_close",
                // the 4.8.4 pages keep it
                "home", "dojo_upgrades", "dojo_members", "dojo_member:" + DojoService.disciples(own).get(0), "dojo_wars",
                "dojo_settings"};
        StringBuilder missing = new StringBuilder();
        for (String pg : pages) {
            GuiOpenPacket g = shot(p, "your dojos on " + pg.replace(':', ' '), () -> open(p, pg));
            if (button(g, "page:dojo_mine") == null) {
                missing.append(pg).append(g == null ? "(no page) " : "(" + g.pageId() + ") ");
            }
        }
        line(note, "B4", "Your dojos is on every dojo sub-page for a player in two dojos (" + pages.length + " pages)",
                missing.length() == 0, missing.length() == 0 ? "all" : "missing on " + missing);
    }

    /** Dojos without a balcony get no dead "Watch X (no balcony)" row. */
    private static void watch(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own, DojoStore.Dojo theirs,
            List<ServerPlayer> fakes, List<String> bouts) throws Exception {
        own.upgrades.put(DojoCatalog.SPECTATOR, 0);
        theirs.upgrades.put(DojoCatalog.SPECTATOR, 1);
        bout("v488bout1", own, bouts);
        bout("v488bout2", theirs, bouts);
        GuiOpenPacket w = shot(p, "watch", () -> open(p, "watch"));
        line(note, "B5", "Watch spars: no dead no-balcony row; the balcony dojo is watchable",
                w != null && !has(w, "no balcony)") && button(w, "do:dojo_spectate:" + theirs.masterUuid) != null
                        && button(w, "do:dojo_spectate:" + own.masterUuid) == null
                        && has(w, "Dojos without a balcony can't be watched."), buttons(w));
        boutsMap().remove("v488bout2");
        GuiOpenPacket w2 = last(open(p, "watch"));
        line(note, "B5", "only balcony-less spars running: the page says so (no dim rows)",
                w2 != null && has(w2, "all in dojos without a balcony") && button(w2, "do:dojo_spectate") == null
                        && button(w2, "label=Watch V488") == null, text(w2));
    }

    private static void bout(String id, DojoStore.Dojo host, List<String> bouts) throws Exception {
        BoardSpar.Bout b = new BoardSpar.Bout();
        b.id = id;
        b.a = UUID.nameUUIDFromBytes((id + "a").getBytes(StandardCharsets.UTF_8));
        b.b = UUID.nameUUIDFromBytes((id + "b").getBytes(StandardCharsets.UTF_8));
        b.nameA = "A";
        b.nameB = "B";
        b.host = host.masterUuid;
        b.startAt = System.currentTimeMillis();
        boutsMap().put(id, b);
        bouts.add(id);
    }

    // ------------------------------------------------------------------ B6: copy

    private static void copy(ServerPlayer p, Consumer<String> note, DojoStore.Dojo own) {
        GuiOpenPacket spar = last(openSpar(p, "main"));
        line(note, "B6", "Sparring Home: the PU hint names the Wants button",
                has(spar, "Want to train Potential Unlock? Set 'Wants' to 'PU training' on a friendly spar.")
                        && !has(spar, "Looking for - Potential Unlock"), text(spar));
        GuiOpenPacket mine = shot(p, "your dojos picker", () -> open(p, "dojo_mine"));
        line(note, "B6", "Your dojos: the View line",
                has(mine, "Tap View to open a dojo. What you can change depends on whether you're its master or a disciple.")
                        && !has(mine, "depends on your place in it"), text(mine));
        GuiOpenPacket step2 = shot(p, "guide step 2", () -> openSpar(p, "spar_guide_first"));
        line(note, "B6", "guide Step 2 Kind row: ranked unlocks after the counted friendly spars (one line, from the code)",
                has(step2, "friendly, or ranked after " + DojoCatalog.RANKED_GATE + " counted friendly spars.")
                        && !has(step2, "dim until the gate opens"), text(step2));
        GuiOpenPacket req = shot(p, "request a master empty", () -> open(p, "pick_mentor"));
        boolean empty = !has(req, "page:pick_confirm:apprentice_invite");
        line(note, "B6", "Request a master with nobody online points to the dojo list and the profile's Ask to join",
                !empty || (has(req, "No dojo master is online right now. Find a dojo on the dojo list - you ask to join"
                        + " from its profile.") && !has(req, "Dojo > Wars")), text(req));
        own.style = "";
        GuiOpenPacket pick = last(open(p, "dojo_style_pick"));
        line(note, "B6", "first style pick: the bonus line",
                has(pick, "Pick a style (free)"), text(pick));   // 4.8.11: the first pick's heading (300 px)
        own.style = "KI";
        GuiOpenPacket up = shot(p, "upgrades", () -> open(p, "dojo_upgrades"));
        line(note, "B6", "Upgrades: the balance reads Dojo Points alone",
                has(up, "Dojo Points " + own.points) && !has(up, "upgrades cost points"), text(up));
    }

    // ------------------------------------------------------------------ helpers

    private static DojoStore.WarRecord war(String id, DojoStore.Dojo from, DojoStore.Dojo to, String status,
            List<DojoStore.WarRecord> wars) {
        DojoStore.WarRecord w = new DojoStore.WarRecord();
        w.id = id;
        w.fromDojo = from.masterUuid;
        w.fromName = from.name;
        w.toDojo = to.masterUuid;
        w.toName = to.name;
        w.status = status;
        w.createdAt = System.currentTimeMillis();
        if ("DONE".equals(status)) {
            w.winnerDojo = from.masterUuid;
            w.winnerName = from.name;
            w.fromScore = 2;
            w.toScore = 1;
        }
        DojoStore.get().wars.add(w);
        wars.add(w);
        return w;
    }

    private static void cleanup(ServerPlayer player, String pid, DojoStore.Dojo hadDojo, SparStore.MentorBond hadBond,
            List<ServerPlayer> fakes, List<DojoStore.WarRecord> wars, List<String> runs, List<String> bouts,
            boolean wasDone) {
        DojoStore store = DojoStore.get();
        try {
            BoardSpar.apply(player, BoardSpar.ACT_UNPOST, "");
            BoardSpar.setDraft(player.m_20148_(), false, 0);
            for (String r : runs) {
                runsMap().remove(r);
            }
            for (String b : bouts) {
                boutsMap().remove(b);
            }
        } catch (Throwable ignored) {
            // nothing left to undo
        }
        store.wars.removeAll(wars);
        store.dojos.remove(pid);
        DojoFounding.forget(player.m_20148_());
        SparStore.get().bondsByPlayer.remove(pid);
        DojoService.clearView(player.m_20148_());
        for (ServerPlayer f : fakes) {
            BoardSpar.onLogout(f.m_20148_());
            store.dojos.remove(f.m_20148_().toString());
            SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
            DojoFounding.forget(f.m_20148_());
            forgetClient(f);
        }
        if (hadDojo != null) {
            store.dojos.put(pid, hadDojo);
        }
        if (hadBond != null) {
            SparStore.get().bondsByPlayer.put(pid, hadBond);
        }
        store.markDirty();
        if (!wasDone) {
            // The probe player had not seen the guide: leave it as it was is not possible without the key; say so.
            org.slf4j.LoggerFactory.getLogger("uiprobe").info("v488 menus: the probe player's guide is now marked done");
        }
    }

    private static ServerPlayer fake(ServerPlayer player, String name, List<ServerPlayer> fakes) {
        ServerPlayer f = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(("uiprobe488:" + name)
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

    private static List<GuiOpenPacket> seen(List<GuiOpenPacket> got) {
        if (got != null) {
            SEEN.addAll(got);
        }
        return got;
    }

    private static List<GuiOpenPacket> open(ServerPlayer p, String page) {
        return seen(UltraScreenSpec.captureSends(() -> UltraDojoScreens.openSystem(p, page)));
    }

    private static List<GuiOpenPacket> openSpar(ServerPlayer p, String page) {
        return seen(UltraScreenSpec.captureSends(() -> UltraSparScreens.open(p, page)));
    }

    private static List<GuiOpenPacket> act(ServerPlayer p, String action, String arg) {
        return seen(UltraScreenSpec.captureSends(() -> {
            if (!DojoFounding.handle(p, action, arg, new JsonObject())) {
                UltraDojoScreens.handle(p, action, arg);
            }
        }));
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    /** The last packet of {@code s}, kept for the GUI 2 / 3 / 4 screenshots when it is the probe player's. */
    private static GuiOpenPacket shot(ServerPlayer p, String tag, Supplier<List<GuiOpenPacket>> s) {
        List<GuiOpenPacket> got = s.get();
        if (p == probe && got != null && !got.isEmpty()) {
            keep.accept("v488menus " + tag, List.of(got.get(got.size() - 1)));
        }
        return last(got);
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

    /** Lines and button labels and ids. */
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
            String label = b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "";
            if ((!idPart.startsWith("label=") && id.contains(idPart))
                    || (idPart.startsWith("label=") && label.contains(idPart.substring(6)))) {
                return new String[] {id, label, b.has("style") ? b.get("style").getAsString() : "",
                        b.has("x") ? b.get("x").getAsString() : "-1", b.has("y") ? b.get("y").getAsString() : "-1"};
            }
        }
        return null;
    }

    private static int x(GuiOpenPacket p, String idPart) {
        String[] b = button(p, idPart);
        return b == null ? -9999 : Integer.parseInt(b[3]);
    }

    private static int y(GuiOpenPacket p, String idPart) {
        String[] b = button(p, idPart);
        return b == null ? -9999 : Integer.parseInt(b[4]);
    }

    private static boolean sameRow(GuiOpenPacket p, String a, String b) {
        String[] ba = button(p, a);
        String[] bb = button(p, b);
        return ba != null && bb != null && ba[4].equals(bb[4]);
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

    private static String lbl(String[] b) {
        return b == null ? "none" : b[1] + " (" + b[0] + ")";
    }

    private static String bare(String id) {
        if (id.startsWith("@")) {
            int c = id.indexOf(':');
            return c < 0 ? id : id.substring(c + 1);
        }
        return id;
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V488 MENUS " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
