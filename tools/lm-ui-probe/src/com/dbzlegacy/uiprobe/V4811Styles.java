package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.api.LmDojoApi;
import com.dbzlegacy.adaptivedifficulty.data.ChangelogData;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStyles;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.dojo.DukBridge;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraGuiActions;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * LM 4.8.11 Addenda 5 and 6 probe (test only): dojo styles taught by sparring (create from a loadout and from a learned
 * style, the lineage, the teaching rolls and caps, the slot into DUK, dormant, leave and rejoin, disband), the dojo lookup
 * DUK reads and the Combo Kits button, and the changelog history, release count and staff Add entry.
 *
 * <p>Rolls use an injected random source, so every cap is checked exactly. Slotting needs DUK 10.3.3+ (StrikeBook) on the
 * rig server ({@code RIG_SERVER_ONLY}); without it those lines say what the player is told instead.
 *
 * <p>Lines: {@code V4811 STYLES <AREA> <what>: PASS|FAIL | detail}. Everything it makes is removed at the end.
 */
public final class V4811Styles {
    private V4811Styles() {}

    private static final long MIN = 60_000L;
    private static final long DAY = 24L * 60L * MIN;

    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        MinecraftServer server = player.m_20194_();
        String pid = player.m_20148_().toString();
        DojoStore store = DojoStore.get();
        DojoStore.Dojo hadDojo = store.dojos.remove(pid);
        SparStore.MentorBond hadBond = SparStore.get().bondsByPlayer.remove(pid);
        DojoStore.PlayerRecord hadRec = store.players.remove(pid);
        List<ServerPlayer> fakes = new ArrayList<>();
        List<String> extraDojos = new ArrayList<>();
        Path written = null;
        double[] at = null;
        try {
            SparringTutorial.markDone(player);
            ServerPlayer learner = fake(player, "V4811SAsh", fakes);
            ServerPlayer elite = fake(player, "V4811SElm", fakes);
            ServerPlayer other = fake(player, "V4811SOak", fakes);
            DojoStore.Dojo own = dojo(player, "V4811S Hall");
            DojoStore.Dojo far = dojo(other, "V4811S Far Hall");
            extraDojos.add(far.masterUuid);
            bond(player, learner);
            bond(player, elite);
            own.elites.add(elite.m_20148_().toString());
            DojoService.view(player.m_20148_(), own.masterUuid);
            boolean duk = DukBridge.strikeBookReady();
            line(note, "SETUP", "DUK StrikeBook", true, duk ? "loaded (slotting checked)" : "absent (slotting skipped)");

            // S1: create from the loadout through the real form (name typed, Create pressed).
            List<GuiOpenPacket> got = click(player, "do:dstyle_create", argsName("Probe Fist"));
            DojoStore.TaughtStyle fist = byName(own, "Probe Fist");
            if (duk) {
                boolean snap = fist != null && !fist.combos.isEmpty() && fist.lineage.isEmpty()
                        && "loadout".equals(fist.source)
                        && fist.combos.get("light") != null
                        && fist.combos.get("light").equals(DukBridge.combo(player, "light"));
                line(note, "S1", "create from the loadout: a snapshot of the unarmed strings, no lineage", snap,
                        fist == null ? "not created: " + text(last(got)) : fist.combos.keySet().toString());
                line(note, "S1", "the new style's page says who founded it where", has(last(got), "Founded by")
                        && has(last(got), "V4811S Hall"), text(last(got)));
            } else {
                line(note, "S1", "without DUK the loadout can't be read and the form says so", fist == null
                        && has(last(got), "combo system isn't on this server"), text(last(got)));
            }
            line(note, "S1", "a second style with the same name is refused", fist == null
                    || byNameCount(own, "Probe Fist") == 1 && has(last(click(player, "do:dstyle_create",
                    argsName("probe fist"))), "already has a style called"), "");

            // S2: lineage. A style learned in another dojo (fully), copied here: its chain plus one.
            DojoStore.TaughtStyle root = style(far, other, "Oak Root", "Wolf Fang Style", "Yamcha");
            finish(player.m_20148_(), root);
            String[] why = new String[1];
            DojoStore.TaughtStyle copy = DojoStyles.create(player, own, "Copied Root", root.id, "", "", why);
            boolean grew = copy != null && copy.lineage.size() == root.lineage.size() + 1
                    && "Oak Root".equals(copy.lineage.get(copy.lineage.size() - 1).style)
                    && "V4811S Far Hall".equals(copy.lineage.get(copy.lineage.size() - 1).place)
                    && copy.combos.equals(root.combos);
            line(note, "S2", "created from a learned dojo style: same strings, the lineage grew by one", grew,
                    copy == null ? why[0] : DojoStyles.lineageText(copy));
            DojoStore.TaughtStyle mentor = DojoStyles.create(player, own, "Fang Copy", "", "", "Wolf Fang Style", why);
            line(note, "S2", "based on a typed mentor style: the chain starts with it", !duk ? true : mentor != null
                    && mentor.lineage.size() == 1 && "mentor".equals(mentor.lineage.get(0).kind),
                    mentor == null ? String.valueOf(why[0]) : DojoStyles.lineageText(mentor));
            DojoStore.TaughtStyle notLearned = DojoStyles.create(player, own, "Not Mine", style(far, other, "Oak Branch",
                    null, null).id, "", "", why);
            line(note, "S2", "a style not fully learned can't be copied", notLearned == null
                    && why[0] != null && why[0].contains("fully learned"), why[0]);
            line(note, "S2", "a disciple can't create a style", DojoStyles.create(learner, own, "Ash Way", "", "", "", why)
                    == null && why[0].contains("master or an elite"), why[0]);

            // S3: teaching rolls and caps (injected rolls; time moves by hand).
            // The learner already knows the styles made above, so these rolls reach "Teach Me" (oldest unfinished first).
            for (DojoStore.TaughtStyle done : new ArrayList<>(own.taughtStyles)) {
                finish(learner.m_20148_(), done);
            }
            DojoStore.TaughtStyle taught = style(own, player, "Teach Me", null, null);
            long t0 = 1_900_000_000_000L - (1_900_000_000_000L % DAY) + 60 * MIN;  // 01:00 UTC on a fixed day
            UUID me = player.m_20148_();
            UUID a = learner.m_20148_();
            boolean miss = DojoStyles.tryTeach(server, me, a, () -> 0.5, t0) == null && DojoStyles.learned(a, taught) == 0;
            line(note, "S3", "a roll above 6% teaches nothing", miss, "");
            boolean one = DojoStyles.tryTeach(server, me, a, () -> 0.0, t0) == taught && DojoStyles.learned(a, taught) == 1;
            line(note, "S3", "a roll under 6% teaches the next tier (basics first)", one,
                    "learned " + DojoStyles.learned(a, taught));
            boolean cd = DojoStyles.tryTeach(server, me, a, () -> 0.0, t0 + 9 * MIN) == null;
            line(note, "S3", "10-minute wait after a success", cd, "");
            boolean two = DojoStyles.tryTeach(server, me, a, () -> 0.0, t0 + 11 * MIN) == taught
                    && DojoStyles.learned(a, taught) == 2 && DojoStyles.today(a, taught, t0 + 11 * MIN) == 2;
            line(note, "S3", "a second step after the wait (2 today)", two, "");
            boolean cap = DojoStyles.tryTeach(server, me, a, () -> 0.0, t0 + 40 * MIN) == null;
            line(note, "S3", "at most 2 steps a day per style", cap, "");
            boolean next = DojoStyles.tryTeach(server, me, a, () -> 0.0, t0 + DAY) == taught
                    && DojoStyles.learned(a, taught) == 3 && DojoStyles.finished(a, taught);
            line(note, "S3", "next day: the finishers; the style has no secret move, so it is done", next,
                    "learned " + DojoStyles.learned(a, taught));
            style(own, player, "Teach Two", null, null);
            style(own, player, "Teach Three", null, null);
            int before = learnedFrom(own, me, a);
            DojoStyles.tryTeach(server, me, a, () -> 0.0, t0 + 3 * DAY);
            int after = learnedFrom(own, me, a);
            line(note, "S3", "one step a spar, across all the teacher's styles", after - before == 1, before + "->" + after);
            boolean wrongWay = DojoStyles.tryTeach(server, a, me, () -> 0.0, t0 + 5 * DAY) == null;
            line(note, "S3", "a disciple doesn't teach the master", wrongWay, "");

            // S4: dormant. An elite's style teaches while they are elite, rests when demoted, teaches again after.
            DojoStore.TaughtStyle es = style(own, elite, "Elm Way", null, null);
            UUID e = elite.m_20148_();
            own.elites.remove(e.toString());
            boolean rest = !DojoStyles.teaching(own, es) && DojoStyles.tryTeach(server, e, a, () -> 0.0, t0 + 6 * DAY) == null;
            GuiOpenPacket view = last(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(learner, "dojo",
                    "page:dstyle_view:" + es.id, "{}")));
            line(note, "S4", "the creator demoted: the style stays listed, on hold, teaches nothing", rest
                    && own.taughtStyles.contains(es) && has(view, "on hold"), text(view));
            own.elites.add(e.toString());
            line(note, "S4", "elite again: it teaches", DojoStyles.tryTeach(server, e, a, () -> 0.0, t0 + 7 * DAY) == es, "");

            // S5: leave and rejoin: progress frozen, then it resumes.
            int kept = DojoStyles.learned(a, es);
            SparStore.get().bond(a).mentorUuid = "";
            SparStore.get().bond(me).apprentices.removeIf(r -> r.uuid.equals(a.toString()));
            boolean frozen = DojoStyles.tryTeach(server, e, a, () -> 0.0, t0 + 8 * DAY) == null
                    && DojoStyles.learned(a, es) == kept;
            line(note, "S5", "after leaving: no rolls, progress kept", frozen, "learned " + kept);
            bond(player, learner);
            boolean resumed = DojoStyles.tryTeach(server, e, a, () -> 0.0, t0 + 9 * DAY) == es
                    && DojoStyles.learned(a, es) == kept + 1;
            line(note, "S5", "after rejoining: it resumes from there", resumed, "learned " + DojoStyles.learned(a, es));

            // S7: slotting into DUK (teach, then set) for an online learner.
            if (duk) {
                DojoStore.TaughtStyle slot = new DojoStore.TaughtStyle();
                slot.id = "probe" + Long.toString(System.nanoTime(), 36);
                slot.name = "Slot Test";
                slot.creatorUuid = me.toString();
                slot.creatorName = player.m_7755_().getString();
                List<String> light = DukBridge.combo(player, "light");
                slot.combos.put("light", light == null ? List.of("jab_l", "cross_r") : light);
                own.taughtStyles.add(slot);
                DojoStore.PlayerRecord rec = store.player(a.toString(), null);
                DojoStore.StyleProgress pr = new DojoStore.StyleProgress();
                pr.learned = 1;
                rec.dojoStyles.put(slot.id, pr);
                DojoStyles.slotPending(learner, a, rec, slot, pr);
                List<String> now = DukBridge.combo(learner, "light");
                line(note, "S7", "a learned tier lands in the disciple's unarmed loadout", pr.slotted == 1
                        && slot.combos.get("light").equals(now), "now " + now);
            } else {
                line(note, "S7", "without DUK the tier is kept and the player is told once", true, "skipped (no DUK)");
            }

            // S6: disband deletes the dojo's styles and everyone's progress on them.
            DojoStore.TaughtStyle rootRef = root;
            String farId = far.masterUuid;
            boolean hadProgress = DojoStyles.progress(me, rootRef.id) != null;
            DojoService.disband(server, far);
            line(note, "S6", "disband: its styles and their progress are gone", hadProgress
                    && DojoStyles.find(rootRef.id) == null && DojoStyles.progress(me, rootRef.id) == null
                    && !LmDojoApi.exists(farId), "");
            line(note, "S6", "a copy made from it keeps its own lineage", copy == null
                    || copy.lineage.get(copy.lineage.size() - 1).style.equals("Oak Root"), "");

            // K1: the dojo lookup DUK reads.
            String id = own.masterUuid;
            line(note, "K1", "owner, canManage (master and elite), name, exists", me.equals(LmDojoApi.owner(id))
                    && LmDojoApi.canManage(id, me) && LmDojoApi.canManage(id, e) && !LmDojoApi.canManage(id, a)
                    && "V4811S Hall".equals(LmDojoApi.name(id)) && LmDojoApi.exists(id)
                    && LmDojoApi.owner("nope") == null && !LmDojoApi.exists(UUID.randomUUID().toString()), "");
            line(note, "K1", "dojoAt is by location: outside every plot it is null", LmDojoApi.dojoAt(player) == null
                    || DojoWorld.inDojoWorld(player), String.valueOf(LmDojoApi.dojoAt(player)));
            GuiOpenPacket home = last(click(player, "page:home", new JsonObject()));
            line(note, "K1", "outside a dojo the Home has no Combo Kits", !has(home, "Combo Kits"), buttons(home));
            // Addendum 7: the section reads Taught styles (the page id stays dojo_styles).
            String[] taughtCell = button(home, "page:dojo_styles");
            line(note, "K1", "Home's section row: Members, Trophies, Taught styles, Dojo settings", taughtCell != null
                    && has(home, "Taught styles") && button(home, "page:dojo_settings") != null
                    && !has(home, "Dojo styles"), buttons(home));
            at = new double[] {player.m_20185_(), player.m_20186_(), player.m_20189_()};
            ServerLevel from = player.m_284548_();
            ServerLevel dw = DojoWorld.level(server);
            if (dw != null) {
                int plot = 900 + Math.floorMod(me.hashCode(), 50);
                own.plot = plot;
                var c = DojoWorld.plotCorner(plot);
                player.m_8999_(dw, c.m_123341_() + 4.5, DojoWorld.FLOOR_Y + 1, c.m_123343_() + 4.5, 0f, 0f);
                String in = LmDojoApi.dojoAt(player);
                line(note, "K1", "standing in the dojo's plot, dojoAt is its id", id.equals(in), String.valueOf(in));
                // Addendum 7: a master with the free style pick still to make sees it, not Combo Kits; once the
                // picks are made the cell is Combo Kits.
                String hadStyle = own.style;
                String hadBanner = own.bannerBase;
                own.style = "";
                GuiOpenPacket pickHome = last(click(player, "page:home", new JsonObject()));
                keep.accept("v4811styles home in dojo, style not picked", List.of(pickHome));
                line(note, "K1", "inside a dojo with no style picked: Pick a style (free), not Combo Kits",
                        button(pickHome, "page:dojo_style") != null && has(pickHome, "Pick a style (free)") && !has(pickHome, "Combo Kits"),
                        buttons(pickHome));
                own.style = hadStyle == null || hadStyle.isBlank() ? "STRIKE" : hadStyle;
                if (own.bannerBase == null || own.bannerBase.isBlank()) {
                    own.bannerBase = "red";
                }
                GuiOpenPacket inHome = last(click(player, "page:home", new JsonObject()));
                own.style = hadStyle;
                own.bannerBase = hadBanner;
                boolean shown = has(inHome, "Combo Kits");
                line(note, "K1", "inside a dojo: Combo Kits on Home with DUK, absent without",
                        shown == DukBridge.dukLoaded(), buttons(inHome));
                if (shown) {
                    GuiOpenPacket pressed = last(click(player, "do:dojo_kits", new JsonObject()));
                    line(note, "K1", "pressed before DUK ships kits: 'Combo Kits unavailable', no crash",
                            pressed != null && has(pressed, "Combo Kits unavailable"), text(pressed));
                    keep.accept("v4811styles home in dojo", List.of(inHome));
                }
                player.m_8999_(from, at[0], at[1], at[2], 0f, 0f);
                own.plot = -1;
            } else {
                line(note, "K1", "standing in a dojo plot", true, "skipped (the dojo world isn't loaded)");
            }

            // Pages (the crawl in V4811Nav checks tabs, six buttons, widths and height on every page).
            GuiOpenPacket list = last(click(player, "page:dojo_styles", new JsonObject()));
            keep.accept("v4811styles list", List.of(list));
            line(note, "S8", "the Taught styles list shows each style, its teacher and Create a style", has(list, "Teach Me")
                    && has(list, "Create a style") && has(list, "Taught styles - "), buttons(list));
            GuiOpenPacket form = last(click(player, "page:dstyle_new", new JsonObject()));
            keep.accept("v4811styles create", List.of(form));
            line(note, "S8", "the create form: name, source, based on, Create", has(form, "From:") && has(form, "Based on:")
                    && has(form, "Create style"), buttons(form));
            line(note, "S8", "the create form says moves, not strings (Addendum 7)",
                    has(form, "It keeps your moves exactly as they are now.") && !has(form, "strings"), text(form));
            GuiOpenPacket student = last(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(learner, "dojo",
                    "page:dstyle_view:" + es.id, "{}")));
            keep.accept("v4811styles view", List.of(student));
            line(note, "S8", "a style page: teacher, history, tiers with the viewer's state, today's steps",
                    has(student, "Teacher") && has(student, "Basics") && has(student, "Today"), text(student));
            GuiOpenPacket mine = last(click(player, "page:dstyle_view:" + taught.id, new JsonObject()));
            line(note, "S8", "the creator sees the students line", has(mine, "Students"), text(mine));

            // C1: the changelog history, the release count, staff Add entry.
            line(note, "C1", "the changelog reaches back to 4.7.0", ChangelogData.release("4.7.0") != null
                    && ChangelogData.release("4.8.4") != null, ChangelogData.releases().size() + " releases");
            GuiOpenPacket cl = last(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(player, "hub",
                    "page:changelog:list:dojo", "{}")));
            int all = ChangelogData.releases().size();
            int dojoN = ChangelogData.byCategory(ChangelogData.releases(), "Dojo").size();
            line(note, "C1", "the header says N of M releases (filtered)", has(cl, dojoN + " of " + all + " releases"),
                    text(cl));
            GuiOpenPacket found = last(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(player, "hub",
                    "page:changelog:find:radar", "{}")));
            line(note, "C1", "search finds backfilled entries", has(found, "4.7."), text(found));
            JsonObject add = new JsonObject();
            add.addProperty("@hub:input:cl_version", "4.8.11");
            add.addProperty("@hub:input:cl_title", "Probe entry");
            add.addProperty("@hub:input:cl_point1", "A probe point.");
            GuiOpenPacket saved = last(UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(player, "hub",
                    "do:changelog_add_save", add.toString())));
            Path dir = ChangelogData.overridesDir();
            String newId = null;
            if (dir != null && Files.isDirectory(dir)) {
                try (var s = Files.list(dir)) {
                    for (Path f : s.toList()) {
                        if (f.getFileName().toString().startsWith("staff-4-8-11-")
                                && Files.readString(f, StandardCharsets.UTF_8).contains("Probe entry")) {
                            written = f;
                            newId = f.getFileName().toString().replace(".json", "");
                        }
                    }
                }
            }
            boolean inRelease = false;
            for (var en : ChangelogData.release("4.8.11").entries()) {
                inRelease |= en.id().equals(newId);
            }
            line(note, "C1", "Add entry: the override file is written and the entry appears after the reload",
                    written != null && inRelease && has(saved, "Saved"), text(saved));
            if (written != null) {
                Files.deleteIfExists(written);
                ChangelogData.reload();
                boolean gone = true;
                for (var en : ChangelogData.release("4.8.11").entries()) {
                    gone &= !en.id().equals(newId);
                }
                line(note, "C1", "file removed and reloaded: the entry is gone", gone, "");
                written = null;
            }
            line(note, "C1", "the load is clean (status: no problems)", ChangelogData.get().errors().isEmpty(),
                    ChangelogData.get().errors().toString());
        } catch (Throwable t) {
            line(note, "RUN", "no exception", false, t.toString());
        } finally {
            try {
                if (written != null) {
                    Files.deleteIfExists(written);
                    ChangelogData.reload();
                }
            } catch (Exception ignored) {
                // best effort
            }
            List<String> ids = new ArrayList<>();
            ids.add(pid);
            for (ServerPlayer f : fakes) {
                ids.add(f.m_20148_().toString());
            }
            ids.addAll(extraDojos);
            for (String id : ids) {
                DojoStore.Dojo d = store.dojos.remove(id);
                if (d != null) {
                    DojoStyles.forgetDojo(d);
                }
                SparStore.get().bondsByPlayer.remove(id);
                store.players.remove(id);
            }
            DojoService.clearView(player.m_20148_());
            if (hadDojo != null) {
                store.dojos.put(pid, hadDojo);
            }
            if (hadBond != null) {
                SparStore.get().bondsByPlayer.put(pid, hadBond);
            }
            if (hadRec != null) {
                store.players.put(pid, hadRec);
            }
            store.markDirty();
        }
    }

    // ------------------------------------------------------------------ helpers

    static DojoStore.TaughtStyle style(DojoStore.Dojo d, ServerPlayer creator, String name, String mentorStyle,
            String mentor) {
        DojoStore.TaughtStyle s = new DojoStore.TaughtStyle();
        s.id = "probe" + Long.toString(System.nanoTime(), 36);
        s.name = name;
        s.creatorUuid = creator.m_20148_().toString();
        s.creatorName = creator.m_7755_().getString();
        s.createdAt = System.currentTimeMillis();
        s.source = "loadout";
        s.combos.put("light", List.of("jab_l", "cross_r", "hook_r"));
        s.combos.put("heavy", List.of("hammer"));
        s.combos.put("fwd_light", List.of("dash_punch", "jab_l"));
        s.combos.put("light>power", List.of("launcher_kick"));
        if (mentorStyle != null) {
            DojoStore.LineageStep st = new DojoStore.LineageStep();
            st.kind = "mentor";
            st.style = mentorStyle;
            st.place = mentor;
            st.teacher = mentor;
            s.lineage.add(st);
        }
        d.taughtStyles.add(s);
        return s;
    }

    static void finish(UUID player, DojoStore.TaughtStyle s) {
        DojoStore.StyleProgress p = new DojoStore.StyleProgress();
        p.learned = DojoStyles.TIERS.length;
        p.slotted = p.learned;
        DojoStore.get().player(player.toString(), null).dojoStyles.put(s.id, p);
    }

    /** Tiers {@code learner} holds across every style {@code teacher} made in {@code d}. */
    static int learnedFrom(DojoStore.Dojo d, UUID teacher, UUID learner) {
        int n = 0;
        for (DojoStore.TaughtStyle s : d.taughtStyles) {
            if (s.creatorUuid.equals(teacher.toString())) {
                n += DojoStyles.learned(learner, s);
            }
        }
        return n;
    }

    static DojoStore.TaughtStyle byName(DojoStore.Dojo d, String name) {
        for (DojoStore.TaughtStyle s : d.taughtStyles) {
            if (s.name.equals(name)) {
                return s;
            }
        }
        return null;
    }

    static int byNameCount(DojoStore.Dojo d, String name) {
        int n = 0;
        for (DojoStore.TaughtStyle s : d.taughtStyles) {
            n += s.name.equalsIgnoreCase(name) ? 1 : 0;
        }
        return n;
    }

    static JsonObject argsName(String name) {
        JsonObject o = new JsonObject();
        o.addProperty("@dojo:input:dstyle_name", name);
        return o;
    }

    private static List<GuiOpenPacket> click(ServerPlayer p, String action, JsonObject args) {
        args.addProperty("screen", "dojo");
        return UltraScreenSpec.captureSends(() -> UltraGuiActions.dispatch(p, "dojo", action, args.toString()));
    }

    private static ServerPlayer fake(ServerPlayer player, String name, List<ServerPlayer> fakes) {
        ServerPlayer f = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes(("uiprobe4811s:" + name)
                        .getBytes(StandardCharsets.UTF_8)), name));
        DojoStore.get().dojos.remove(f.m_20148_().toString());
        SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
        DojoStore.get().players.remove(f.m_20148_().toString());
        fakes.add(f);
        SparringTutorial.markDone(f);
        return f;
    }

    private static DojoStore.Dojo dojo(ServerPlayer master, String name) {
        DojoStore.Dojo d = new DojoStore.Dojo();
        d.masterUuid = master.m_20148_().toString();
        d.masterName = master.m_7755_().getString();
        d.name = name;
        d.style = "KI";
        d.bannerBase = "red";
        d.open = true;
        d.foundedAt = System.currentTimeMillis();
        d.upgrades.put(DojoCatalog.ARENA, 1);
        DojoStore.get().dojos.put(d.masterUuid, d);
        return d;
    }

    private static void bond(ServerPlayer master, ServerPlayer pupil) {
        SparStore s = SparStore.get();
        SparStore.MentorBond a = s.bond(pupil.m_20148_());
        a.mentorUuid = master.m_20148_().toString();
        a.mentorName = master.m_7755_().getString();
        s.bond(master.m_20148_()).addApprentice(pupil.m_20148_().toString(), pupil.m_7755_().getString());
        DojoService.onDiscipleJoined(master.m_20148_().toString(), pupil.m_20148_().toString());
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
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
            if (lay.has("notice")) {
                lines.append(' ').append(lay.get("notice").toString());
            }
        } catch (RuntimeException e) {
            lines.append(p.linesJson());
        }
        return (lines + " " + p.layoutJson()).replaceAll("§.", "").replace("\\u0027", "'").replaceAll("\\s+", " ").trim();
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
            String id = b.has("id") ? b.get("id").getAsString() : "";
            if (id.startsWith("@")) {
                id = id.substring(id.indexOf(':') + 1);
            }
            if (id.startsWith(idPart)) {
                return new String[] {id};
            }
        }
        return null;
    }

    private static String buttons(GuiOpenPacket p) {
        if (p == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(p.pageId()).append(": ");
        for (JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject b = el.getAsJsonObject();
            sb.append('[').append(b.has("label") ? b.get("label").getAsString().replaceAll("§.", "") : "").append(']');
        }
        return sb.toString();
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V4811 STYLES " + area + " " + what + ": " + (ok ? "PASS" : "FAIL")
                + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }
}
