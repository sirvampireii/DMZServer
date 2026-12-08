package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.data.LmPlayerStore;
import com.dbzlegacy.adaptivedifficulty.dojo.BoardSpar;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.PageRegistry;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGui;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.6 probe (test only), part E: the Sparring &amp; Dojo guide shows once per account. Lines read
 * {@code V486 GUIDE <AREA> <what>: PASS|FAIL | detail}. Every page is opened and clicked the way the menus do it
 * ({@link UltraGui#open}, {@link UltraGuiActions#dispatch}). The probe player's guide record, dojo and bond are put
 * back at the end. The four steps and the Homes are kept for screenshots (GUI scale 2, 3 and 4).
 */
public final class V486Guide {
    private V486Guide() {}

    private static final String KEY = SparringTutorial.KEY;
    /** Every guide step and Home this probe opened (the 300 px height budget check). */
    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        String pid = player.m_20148_().toString();
        CompoundTag root = LmPlayerStore.root(player);
        CompoundTag hadKey = root.m_128441_(KEY) ? root.m_128469_(KEY).m_6426_() : null;
        DojoStore store = DojoStore.get();
        DojoStore.Dojo hadDojo = store.dojos.remove(pid);
        SparStore.MentorBond hadBond = SparStore.get().bondsByPlayer.remove(pid);
        List<ServerPlayer> fakes = new ArrayList<>();
        SEEN.clear();
        try {
            fresh(player, note, keep);
            walk(player, note, keep);
            board(player, note);
            skip(player, note);
            doneChecks(player, note, keep);
            replay(player, note);
            account(player, note);
            homes(player, note, keep, fakes);
            List<String> over = UltraScreenSelfTest.overBudgetPages(SEEN);
            line(note, "FIT", "every guide step and Home opened here fits the 300 px height budget", over.isEmpty(),
                    SEEN.size() + " pages" + (over.isEmpty() ? "" : " " + over));
        } catch (Throwable t) {
            note.accept("V486 GUIDE ERROR: FAIL | " + t);
        } finally {
            CompoundTag r = LmPlayerStore.root(player);
            if (hadKey != null) {
                r.m_128365_(KEY, hadKey);
            } else {
                r.m_128473_(KEY);
            }
            LmPlayerStore.flush(player.m_20148_());
            store.dojos.remove(pid);
            SparStore.get().bondsByPlayer.remove(pid);
            for (ServerPlayer f : fakes) {
                store.dojos.remove(f.m_20148_().toString());
                SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
            }
            if (hadDojo != null) {
                store.dojos.put(pid, hadDojo);
            }
            if (hadBond != null) {
                SparStore.get().bondsByPlayer.put(pid, hadBond);
            }
            DojoService.clearView(player.m_20148_());
            store.markDirty();
        }
    }

    // ------------------------------------------------------------------ checks

    /** A fresh account (no record key) opening Sparring or Dojo gets Step 1. */
    private static void fresh(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        reset(p);
        GuiOpenPacket a = shot(p, keep, "step1", () -> open(p, "spar", "main"));
        line(note, "FRESH", "a fresh account opening Sparring sees Step 1 (header, dots, Next, Back to main menu, Skip, once line)",
                !SparringTutorial.done(p) && isStep(a, 1) && has(a, "Step 1 of 4 - What is sparring")
                        && has(a, "Progress [x] [ ] [ ] [ ]") && action(a, "page:spar_guide_first", "Next: Your first spar")
                        && action(a, "nav:hub", "Back to main menu") && action(a, "do:spar_guide_done", "Skip guide")
                        && has(a, "You only see this guide once. Replay it any time from Sparring Home or")
                        && homeTab(a) && tabs(a, "tab:leaderboard", "tab:sparboard"),
                page(a) + " " + buttons(a));
        GuiOpenPacket b = last(open(p, "dojo", "main"));
        GuiOpenPacket c = last(open(p, "dojo", "home"));
        GuiOpenPacket d = last(open(p, "spar", "home"));
        line(note, "FRESH", "a fresh account opening Dojo (main and home) or Sparring home sees Step 1",
                isStep(b, 1) && isStep(c, 1) && isStep(d, 1) && !SparringTutorial.done(p),
                page(b) + " " + page(c) + " " + page(d));
    }

    /** Next walks Steps 1 to 4 (Step 3's Next lands on the Dojo screen); Back walks them back; nothing marks done. */
    private static void walk(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        reset(p);
        GuiOpenPacket s2 = shot(p, keep, "step2", () -> click(p, "spar", "spar_guide", "page:spar_guide_first"));
        line(note, "WALK", "Step 1 Next opens Step 2 with Next, Open the Spar Board beside it, Back to Step 1, Skip",
                isStep(s2, 2) && has(s2, "Step 2 of 4 - Your first spar") && has(s2, "Progress [x] [x] [ ] [ ]")
                        && action(s2, "page:spar_guide_ring", "Next: In the ring")
                        && action(s2, "page:sparboard", "Open the Spar Board") && sameRow(s2, "page:spar_guide_ring",
                        "page:sparboard") && action(s2, "page:spar_guide", "Back to Step 1")
                        && action(s2, "do:spar_guide_done", "Skip guide"),
                buttons(s2));
        GuiOpenPacket s3 = shot(p, keep, "step3", () -> click(p, "spar", "spar_guide_first", "page:spar_guide_ring"));
        line(note, "WALK", "Step 2 Next opens Step 3 (Sparring screen); its Next goes to the Dojo system",
                isStep(s3, 3) && has(s3, "Step 3 of 4 - In the ring") && has(s3, "Progress [x] [x] [x] [ ]")
                        && action(s3, "go:dojo|dojo_guide", "Next: Your dojo")
                        && action(s3, "page:spar_guide_first", "Back to Step 2") && action(s3, "do:spar_guide_done", "Skip guide")
                        && "spar".equals(s3.screenId()),
                buttons(s3));
        GuiOpenPacket s4 = shot(p, keep, "step4", () -> click(p, "spar", "spar_guide_ring", "go:dojo|dojo_guide"));
        line(note, "WALK", "Step 3 Next lands on Step 4 in the Dojo system (tabs Home, Upgrades, Wars; Got it, Back to Step 3, Skip)",
                isStep(s4, 4) && "dojo".equals(s4.screenId()) && has(s4, "Step 4 of 4 - Your dojo")
                        && has(s4, "Progress [x] [x] [x] [x]") && tabs(s4, "tab:dojo_upgrades", "tab:dojo_wars")
                        && homeTab(s4)
                        && action(s4, "do:spar_guide_done", "Got it - take me to Dojo Home")
                        && action(s4, "go:spar|spar_guide_ring", "Back to Step 3") && action(s4, "do:spar_guide_done", "Skip guide"),
                page(s4) + " " + buttons(s4));
        GuiOpenPacket b3 = last(click(p, "dojo", "dojo_guide", "go:spar|spar_guide_ring"));
        GuiOpenPacket b2 = last(click(p, "spar", "spar_guide_ring", "page:spar_guide_first"));
        GuiOpenPacket b1 = last(click(p, "spar", "spar_guide_first", "page:spar_guide"));
        line(note, "WALK", "Back walks Step 4 -> 3 -> 2 -> 1, and walking the guide never marks it done",
                isStep(b3, 3) && "spar".equals(b3.screenId()) && isStep(b2, 2) && isStep(b1, 1) && !SparringTutorial.done(p),
                page(b3) + " " + page(b2) + " " + page(b1));
        GuiOpenPacket ob = last(click(p, "spar", "spar_guide_first", "page:sparboard"));
        line(note, "WALK", "Open the Spar Board on Step 2 opens the real board and does not mark the guide done",
                ob != null && "spar".equals(ob.screenId()) && "sparboard".equals(ob.pageId()) && !has(ob, "Skip guide")
                        && !SparringTutorial.done(p),
                page(ob));
        // Each label row on one line, exactly as the copy reads; no wrapped rows.
        boolean rows = true;
        String miss = "";
        GuiOpenPacket[] steps = {last(open(p, "spar", "spar_guide")), s2, s3, s4};
        for (int n = 1; n <= 4; n++) {
            List<String> lines = lines(steps[n - 1]);
            for (String r : SparringTutorial.plainRows(n)) {
                if (!lines.contains(r)) {
                    rows = false;
                    miss += " step" + n + ":" + r;
                }
            }
        }
        line(note, "FIT", "every step's header and label rows are one line each (no wrapped rows)", rows, miss);
    }

    /** While the guide is not done, the board, the challenge page, posting, toasts and every Dojo page open as they are. */
    private static void board(ServerPlayer p, Consumer<String> note) {
        reset(p);
        String[][] pages = {{"spar", "sparboard"}, {"spar", "pick_challenge"}, {"spar", "board_post"},
                {"spar", "leaderboard"}, {"spar", "result"}, {"dojo", "dojo_upgrades"}, {"dojo", "dojo_wars"},
                {"dojo", "dojo_list"}, {"dojo", "dojo_mine"}};
        boolean ok = true;
        String got = "";
        for (String[] sp : pages) {
            GuiOpenPacket g = last(open(p, sp[0], sp[1]));
            boolean guide = g == null || isGuide(g);
            ok &= !guide;
            got += " " + sp[0] + "|" + sp[1] + "->" + page(g);
        }
        line(note, "BOARD", "not done: the Spar Board, challenge, post, leaderboard, result and Dojo pages are never the guide",
                ok && !SparringTutorial.done(p), got);
        GuiOpenPacket toast = last(click(p, "hub", "main", BoardSpar.BOARD_ACTION));
        line(note, "BOARD", "not done: a challenge toast link (" + BoardSpar.BOARD_ACTION + ") opens the board, never the guide",
                toast != null && "sparboard".equals(toast.pageId()) && !isGuide(toast), page(toast));
    }

    /** Skip on every step marks done and lands on that system's Home (Sparring for 1 to 3, Dojo for 4). */
    private static void skip(ServerPlayer p, Consumer<String> note) {
        String[][] at = {{"spar", "spar_guide"}, {"spar", "spar_guide_first"}, {"spar", "spar_guide_ring"},
                {"dojo", "dojo_guide"}};
        for (int n = 1; n <= 4; n++) {
            reset(p);
            GuiOpenPacket g = last(click(p, at[n - 1][0], at[n - 1][1], "do:spar_guide_done"));
            boolean home = n < 4 ? sparHome(g) : dojoHome(g);
            line(note, "SKIP", "Skip guide on Step " + n + " marks done and lands on " + (n < 4 ? "Sparring" : "Dojo")
                    + " Home", SparringTutorial.done(p) && home, page(g));
        }
        reset(p);
        GuiOpenPacket s4 = last(open(p, "dojo", "dojo_guide"));
        GuiOpenPacket g = last(click(p, "dojo", "dojo_guide", "do:spar_guide_done"));
        line(note, "GOT IT", "Got it on Step 4 marks done and lands on Dojo Home",
                action(s4, "do:spar_guide_done", "Got it - take me to Dojo Home") && SparringTutorial.done(p) && dojoHome(g),
                page(g));
        CompoundTag t = LmPlayerStore.root(p).m_128469_(KEY);
        line(note, "DONE", "the record is lm_sparring_tutorial {done, at} like the Difficulty guide's",
                t.m_128471_("done") && t.m_128454_("at") > 0L, t.toString());
    }

    /** A done account opens Sparring Home and Dojo Home straight away, never the guide. */
    private static void doneChecks(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        SparringTutorial.markDone(p);
        GuiOpenPacket a = shot(p, keep, "spar home", () -> open(p, "spar", "main"));
        GuiOpenPacket b = shot(p, keep, "dojo home no dojo", () -> open(p, "dojo", "main"));
        GuiOpenPacket c = last(open(p, "dojo", "home"));
        GuiOpenPacket d = last(open(p, "spar", "home"));
        line(note, "DONE", "a done account opens Sparring Home (main, home) and Dojo Home (main, home), never the guide",
                sparHome(a) && dojoHome(b) && dojoHome(c) && sparHome(d), page(a) + " " + page(b) + " " + page(c) + " " + page(d));
        line(note, "DONE", "Sparring Home has How sparring works beside Open the Spar Board",
                action(a, "page:spar_guide", "How sparring works") && sameRow(a, "page:spar_guide", "page:sparboard"),
                buttons(a));
        // 4.8.8 (B3): one label, "How sparring works"; on Dojo Home the last row's middle cell.
        line(note, "DONE", "Dojo Home (no dojo) has How sparring works in the last row, between Browse dojos and Masters"
                        + " & Disciples",
                action(b, "page:spar_guide", "How sparring works") && sameRow(b, "page:spar_guide", "page:dojo_list")
                        && sameRow(b, "page:spar_guide", "page:mentor"), buttons(b));
    }

    /** Replay from either Home opens Step 1 and never clears the mark; the guide ids replay every step. */
    private static void replay(ServerPlayer p, Consumer<String> note) {
        SparringTutorial.markDone(p);
        GuiOpenPacket a = last(click(p, "spar", "main", "page:spar_guide"));
        GuiOpenPacket a2 = last(open(p, "spar", "main"));
        line(note, "REPLAY", "How sparring works opens Step 1, still done; Sparring Home stays Home after",
                isStep(a, 1) && SparringTutorial.done(p) && sparHome(a2), page(a) + " " + page(a2));
        GuiOpenPacket b = last(click(p, "dojo", "home", "page:spar_guide"));
        GuiOpenPacket b2 = last(open(p, "dojo", "main"));
        line(note, "REPLAY", "How sparring works (Dojo Home) opens Step 1, still done; Dojo Home stays Home after",
                isStep(b, 1) && SparringTutorial.done(p) && dojoHome(b2), page(b) + " " + page(b2));
        GuiOpenPacket s2 = last(open(p, "spar", "spar_guide_first"));
        GuiOpenPacket s3 = last(open(p, "spar", "spar_guide_ring"));
        GuiOpenPacket s4 = last(open(p, "dojo", "dojo_guide"));
        GuiOpenPacket s4s = last(open(p, "spar", "dojo_guide"));
        GuiOpenPacket s1d = last(open(p, "dojo", "spar_guide"));
        line(note, "REPLAY", "a done account still gets every step by its id (either screen), and the mark stays",
                isStep(s2, 2) && isStep(s3, 3) && isStep(s4, 4) && isStep(s4s, 4) && isStep(s1d, 1)
                        && SparringTutorial.done(p),
                page(s2) + " " + page(s3) + " " + page(s4) + " " + page(s4s) + " " + page(s1d));
        boolean found = false;
        for (PageRegistry.Hit h : PageRegistry.searchAll("how sparring works", false)) {
            found |= "spar".equals(h.page().screen()) && "spar_guide".equals(h.page().pattern());
        }
        boolean tut = false;
        for (PageRegistry.Hit h : PageRegistry.searchAll("tutorial", false)) {
            tut |= "spar".equals(h.page().screen()) && "spar_guide".equals(h.page().pattern());
        }
        line(note, "REPLAY", "the hub search finds the guide for 'how sparring works' and 'tutorial'", found && tut, "");
    }

    /** Per account: a second character slot and a relog keep the mark. */
    private static void account(ServerPlayer p, Consumer<String> note) {
        SparringTutorial.markDone(p);
        boolean switched = false;
        try {
            java.lang.reflect.Method sw = com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeCharacter.class
                    .getDeclaredMethod("switchedIn", ServerPlayer.class, java.util.UUID.class, java.util.UUID.class,
                            int.class, boolean.class);
            sw.setAccessible(true);
            java.util.UUID me = com.dbzlegacy.adaptivedifficulty.progression.shop.PrestigeCharacter.id(p);
            sw.invoke(null, p, me, me, 0, false);
            switched = true;
        } catch (ReflectiveOperationException e) {
            note.accept("V486 GUIDE SLOT switch hook not reachable: FAIL | " + e);
        }
        GuiOpenPacket a = last(open(p, "spar", "main"));
        line(note, "SLOT", "a character slot switch keeps the guide done (per account): Sparring opens Home",
                switched && SparringTutorial.done(p) && sparHome(a), page(a));
        LmPlayerStore.unload(p.m_20148_());
        line(note, "SLOT", "the mark survives a record reload (relog) and lives in the account file",
                SparringTutorial.done(p) && SparringTutorial.done(p.m_20148_()), "");
    }

    /** Dojo Home with a dojo, and with two dojos (Your dojos keeps its place; the guide takes the free middle-row cell). */
    private static void homes(ServerPlayer p, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        SparringTutorial.markDone(p);
        dojo(p, "Guide Probe Dojo");
        DojoService.clearView(p.m_20148_());
        GuiOpenPacket a = shot(p, keep, "dojo home one dojo", () -> open(p, "dojo", "home"));
        // 4.8.11: Home's last action row is Browse dojos | How sparring works | the free pick (Trophies is a section)
        line(note, "DONE", "Dojo Home (own dojo) has How sparring works in the last action row, beside Browse dojos",
                dojoHome(a) && action(a, "page:spar_guide", "How sparring works")
                        && sameRow(a, "page:spar_guide", "page:dojo_list"),
                buttons(a));
        ServerPlayer f = fake(p, "GuideMaster", fakes);
        dojo(f, "Guide Master Dojo");
        bond(f, p);
        int aff = DojoService.affiliations(p.m_20148_()).size();
        // The master's free banner pick holds the third cell of the middle row until it is made; pick one first.
        DojoStore.Dojo mineD = DojoStore.get().dojos.get(p.m_20148_().toString());
        GuiOpenPacket pick = last(open(p, "dojo", "home"));
        // 4.8.8 (B3): the guide replay keeps the last action row's middle cell in every state. 4.8.11: Your dojos is
        // in the footer's left slot on Home.
        line(note, "DONE", "Dojo Home in two dojos, free banner pick still open: Pick a banner keeps its cell, Your dojos"
                        + " its place, the guide the last action row's middle cell",
                aff > 1 && dojoHomeAny(pick) && action(pick, "page:dojo_mine", "Your dojos")
                        && action(pick, "page:dojo_banner", "Pick a banner")
                        && sameRow(pick, "page:spar_guide", "page:dojo_banner")
                        && sameRow(pick, "page:dojo_mine", "nav:hub"),
                buttons(pick));
        if (mineD != null) {
            mineD.bannerBase = "minecraft:white_banner";
        }
        GuiOpenPacket b = shot(p, keep, "dojo home two dojos", () -> open(p, "dojo", "home"));
        JsonObject replay = find(b, "page:spar_guide", "How");
        line(note, "DONE", "Dojo Home in two dojos: Browse dojos | How sparring works in the last action row, Your dojos"
                        + " beside Back to main menu (no extra row)",
                aff > 1 && dojoHomeAny(b) && action(b, "page:dojo_mine", "Your dojos") && replay != null
                        && sameRow(b, "page:spar_guide", "page:dojo_list")
                        && sameRow(b, "page:dojo_mine", "nav:hub"),
                "affiliations=" + aff + " " + buttons(b));
    }

    // ------------------------------------------------------------------ helpers

    private static void reset(ServerPlayer p) {
        LmPlayerStore.root(p).m_128473_(KEY);
    }

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V486 GUIDE " + area + " " + what + ": " + pf(ok)
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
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

    /** A button as the menu sends it: {@code actionId} pressed on {@code screen|page}. */
    private static List<GuiOpenPacket> click(ServerPlayer p, String screen, String page, String actionId) {
        JsonObject args = new JsonObject();
        args.addProperty("screen", screen);
        args.addProperty("page", page);
        return seen(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(p, screen, actionId, args.toString())));
    }

    private static GuiOpenPacket shot(ServerPlayer p, BiConsumer<String, List<GuiOpenPacket>> keep, String tag,
            java.util.function.Supplier<List<GuiOpenPacket>> s) {
        List<GuiOpenPacket> got = s.get();
        if (got != null && !got.isEmpty()) {
            keep.accept("v486guide " + tag, List.of(got.get(got.size() - 1)));
        }
        return last(got);
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    private static String page(GuiOpenPacket p) {
        return p == null ? "none" : p.screenId() + "|" + p.pageId();
    }

    private static final String[] STEP_PAGES = {SparringTutorial.PAGE_STEP1, SparringTutorial.PAGE_STEP2,
            SparringTutorial.PAGE_STEP3, SparringTutorial.PAGE_STEP4};

    private static boolean isStep(GuiOpenPacket p, int n) {
        return p != null && STEP_PAGES[n - 1].equals(p.pageId()) && (n == 4 ? "dojo" : "spar").equals(p.screenId())
                && has(p, "Step " + n + " of 4 - ");
    }

    private static boolean isGuide(GuiOpenPacket p) {
        for (String s : STEP_PAGES) {
            if (s.equals(p.pageId())) {
                return true;
            }
        }
        return has(p, "Skip guide");
    }

    private static boolean sparHome(GuiOpenPacket p) {
        return p != null && "spar".equals(p.screenId()) && "main".equals(p.pageId()) && has(p, "How sparring works")
                && has(p, "Open the Spar Board") && !has(p, "Skip guide");
    }

    private static boolean dojoHome(GuiOpenPacket p) {
        return p != null && "dojo".equals(p.screenId()) && "home".equals(p.pageId())
                && has(p, "How sparring works") && !has(p, "Skip guide");
    }

    /** Dojo Home without the replay-label requirement (the 2+ dojo layout shortens or omits it). */
    private static boolean dojoHomeAny(GuiOpenPacket p) {
        return p != null && "dojo".equals(p.screenId()) && "home".equals(p.pageId()) && !has(p, "Skip guide");
    }

    /** Body lines as plain text. */
    private static List<String> lines(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        for (JsonElement el : JsonParser.parseString(p.linesJson()).getAsJsonArray()) {
            out.add(el.isJsonPrimitive() ? el.getAsString().replaceAll("§.", "").trim() : "");
        }
        return out;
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

    /** The tab row (tab buttons by action) is there. */
    private static boolean tabs(GuiOpenPacket p, String... actions) {
        for (String a : actions) {
            if (find(p, a, null) == null) {
                return false;
            }
        }
        return true;
    }

    /** The Home tab is the active one: drawn normal while the other tabs are dim. */
    private static boolean homeTab(GuiOpenPacket p) {
        JsonObject h = find(p, "tab:home", "Home");
        return h != null && !"dim".equals(h.has("style") ? h.get("style").getAsString() : "");
    }

    /** A button with this action (the id without its {@code @screen:} prefix) and a label containing {@code label}. */
    private static boolean action(GuiOpenPacket p, String actionId, String label) {
        return find(p, actionId, label) != null;
    }

    private static JsonObject find(GuiOpenPacket p, String actionId, String label) {
        if (p == null) {
            return null;
        }
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            String id = bare(b.has("id") ? b.get("id").getAsString() : "");
            String l = b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "";
            if (id.equals(actionId) && (label == null || l.contains(label))) {
                return b;
            }
        }
        return null;
    }

    /** Both buttons on one row (same y). */
    private static boolean sameRow(GuiOpenPacket p, String a, String b) {
        JsonObject x = find(p, a, null);
        JsonObject y = find(p, b, null);
        return x != null && y != null && x.has("y") && y.has("y") && x.get("y").getAsInt() == y.get("y").getAsInt();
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
            return c < 0 ? id : id.substring(c + 1);
        }
        return id;
    }

    private static ServerPlayer fake(ServerPlayer player, String name, List<ServerPlayer> fakes) {
        ServerPlayer f = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("uiprobe486:" + name)
                        .getBytes(StandardCharsets.UTF_8)), name));
        DojoStore.get().dojos.remove(f.m_20148_().toString());
        SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
        fakes.add(f);
        return f;
    }

    private static DojoStore.Dojo dojo(ServerPlayer master, String name) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = master.m_20148_().toString();
        d.masterName = master.m_7755_().getString();
        d.name = name;
        d.style = "KI";
        d.open = true;
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        DojoStore.get().dojos.put(d.masterUuid, d);
        return d;
    }

    /** Make {@code pupil} a disciple of {@code master}'s dojo the way a bond does. */
    private static void bond(ServerPlayer master, ServerPlayer pupil) {
        SparStore s = SparStore.get();
        SparStore.MentorBond a = s.bond(pupil.m_20148_());
        a.mentorUuid = master.m_20148_().toString();
        a.mentorName = master.m_7755_().getString();
        s.bond(master.m_20148_()).addApprentice(pupil.m_20148_().toString(), pupil.m_7755_().getString());
        DojoService.onDiscipleJoined(master.m_20148_().toString(), pupil.m_20148_().toString());
    }
}
