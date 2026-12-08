package com.dbzlegacy.uiprobe;

import com.dbzlegacy.adaptivedifficulty.dojo.DojoCatalog;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoPlacer;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoService;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoState;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoStore;
import com.dbzlegacy.adaptivedifficulty.dojo.DojoWorld;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.DojoBannerEditor;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.DojoFounding;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens;
import com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSpec;
import com.dbzlegacy.adaptivedifficulty.net.gui.GuiOpenPacket;
import com.dbzlegacy.adaptivedifficulty.net.gui.LmNativeNetwork;
import com.dbzlegacy.adaptivedifficulty.sparring.SparStore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * LM 4.8.4 probe (test only), parts H, I and J: the maxed upgrade page shows the room alone (picture clients), a
 * disciple's name on Members asks to make them an elite (View opens their page), and a banner needs no item (the
 * editor from the pick page and from founding step 3). Lines read {@code V484 <AREA> <what>: PASS|FAIL | detail}.
 * The probe player's own pages are kept for screenshots; every dojo, bond and draft it makes is removed at the end.
 */
public final class V484Menus {
    private V484Menus() {}

    /** Every H, I and J check. {@code keep} gets the probe player's pages (screenshots, packet file). */
    public static void run(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep) {
        String pid = player.m_20148_().toString();
        DojoStore store = DojoStore.get();
        DojoStore.Dojo hadDojo = store.dojos.remove(pid);
        SparStore.MentorBond hadBond = SparStore.get().bondsByPlayer.remove(pid);
        List<ServerPlayer> fakes = new ArrayList<>();
        SEEN.clear();
        try {
            if (DojoService.dojoOf(player) != null) {
                note.accept("V484 MENUS the probe player is free to run a test dojo: FAIL | in another dojo");
                return;
            }
            founding(player, note, keep, fakes);
            maxedPage(player, note, keep, fakes);
            promote(player, note, keep, fakes);
            pickPage(player, note, keep, fakes);
            crowded(player, note, fakes);
            navigation(player, note, keep, fakes);
            // Every page here is a menu this part edits (Home: the N1/N2 button cells).
            List<String> over = com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraScreenSelfTest.overBudgetPages(SEEN);
            line(note, "FIT", "every edited page these checks opened fits the 300 px height budget", over.isEmpty(),
                    SEEN.size() + " pages" + (over.isEmpty() ? "" : " " + over));
        } catch (Throwable t) {
            note.accept("V484 MENUS ERROR: FAIL | " + t);
        } finally {
            DojoPlacer.finishNow();
            store.dojos.remove(pid);
            DojoFounding.forget(player.m_20148_());
            SparStore.get().bondsByPlayer.remove(pid);
            for (ServerPlayer f : fakes) {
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
        }
    }

    // ------------------------------------------------------------------ helpers

    private static ServerPlayer fake(ServerPlayer player, String name, List<ServerPlayer> fakes) {
        ServerPlayer f = net.minecraftforge.common.util.FakePlayerFactory.get(player.m_284548_(),
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("uiprobe484:" + name)
                        .getBytes(StandardCharsets.UTF_8)), name));
        DojoStore.get().dojos.remove(f.m_20148_().toString());
        SparStore.get().bondsByPlayer.remove(f.m_20148_().toString());
        DojoFounding.forget(f.m_20148_());
        if (!name.contains("Text")) {
            likeClient(player, f);                          // the LM client every player has (pictures, navigation)
        }
        fakes.add(f);
        // 4.8.6: stand-ins have seen the Sparring & Dojo guide, so Sparring and Dojo Home open as before.
        com.dbzlegacy.adaptivedifficulty.gui.ultra.SparringTutorial.markDone(f);
        return f;
    }

    /** Give {@code fake} the probe player's LM client features (removed again with {@link #forgetClient}). */
    @SuppressWarnings("unchecked")
    private static void likeClient(ServerPlayer real, ServerPlayer fake) {
        try {
            java.lang.reflect.Field f = LmNativeNetwork.class.getDeclaredField("FEATURES");
            f.setAccessible(true);
            java.util.Map<java.util.UUID, java.util.Set<String>> m = (java.util.Map<java.util.UUID, java.util.Set<String>>) f.get(null);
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
            ((java.util.Map<java.util.UUID, java.util.Set<String>>) f.get(null)).remove(fake.m_20148_());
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

    /** Make {@code pupil} a disciple of {@code master}'s dojo the way a bond does, joined {@code joinedAt}. */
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

    /** Every page this probe opened (the 300 px height budget check at the end). */
    private static final List<GuiOpenPacket> SEEN = new ArrayList<>();

    private static List<GuiOpenPacket> seen(List<GuiOpenPacket> got) {
        if (got != null) {
            SEEN.addAll(got);
        }
        return got;
    }

    private static List<GuiOpenPacket> open(ServerPlayer p, String page) {
        return seen(UltraScreenSpec.captureSends(() -> UltraDojoScreens.openSystem(p, page)));
    }

    /** A dojo / founding / editor action as the button sends it. */
    private static List<GuiOpenPacket> act(ServerPlayer p, String action, String arg) {
        return seen(UltraScreenSpec.captureSends(() -> {
            if (!DojoFounding.handle(p, action, arg, new JsonObject())) {
                UltraDojoScreens.handle(p, action, arg);
            }
        }));
    }

    private static List<GuiOpenPacket> typed(ServerPlayer p, String action, String value) {
        JsonObject args = new JsonObject();
        args.addProperty("value", value);
        return seen(UltraScreenSpec.captureSends(() -> DojoFounding.handle(p, action, "", args)));
    }

    private static GuiOpenPacket last(List<GuiOpenPacket> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    /** The last packet of {@code s}, kept for a screenshot when {@code p} is the probe player. */
    private static GuiOpenPacket shot(ServerPlayer p, ServerPlayer player, BiConsumer<String, List<GuiOpenPacket>> keep,
            String tag, Supplier<List<GuiOpenPacket>> s) {
        List<GuiOpenPacket> got = s.get();
        if (p == player && got != null && !got.isEmpty()) {
            keep.accept("v484menus " + tag, List.of(got.get(got.size() - 1)));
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
        } catch (RuntimeException e) {
            lines.append(p.linesJson());
        }
        return (p.buttonsJson() + lines).replaceAll("§.", "").replace("\\u0027", "'");
    }

    private static boolean has(GuiOpenPacket p, String t) {
        return text(p).contains(t);
    }

    /** The first button whose id contains {@code idPart} (or label, with {@code label=}): {id, label, style}, or null. */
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
                return new String[] {id, label, b.has("style") ? b.get("style").getAsString() : ""};
            }
        }
        return null;
    }

    /** Every button as "id=label". */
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

    /** The pictures of a page: per item, its first layer's texture ("dojo/cu_..."); empty without pictures. */
    private static List<String> pictures(GuiOpenPacket p) {
        List<String> out = new ArrayList<>();
        if (p == null) {
            return out;
        }
        try {
            JsonObject lay = JsonParser.parseString(p.layoutJson()).getAsJsonObject();
            if (!lay.has("pictures")) {
                return out;
            }
            for (JsonElement el : lay.getAsJsonObject("pictures").getAsJsonArray("items")) {
                JsonObject it = el.getAsJsonObject();
                JsonArray l = it.has("l") ? it.getAsJsonArray("l") : new JsonArray();
                out.add(l.size() == 0 ? (it.has("b") ? "banner" : "?") : l.get(0).getAsJsonArray().get(0).getAsString());
            }
        } catch (RuntimeException ignored) {
            return out;
        }
        return out;
    }

    private static boolean emptyInventory(ServerPlayer p) {
        for (int i = 0; i < p.m_150109_().m_6643_(); i++) {
            ItemStack s = p.m_150109_().m_8020_(i);
            if (s != null && !s.m_41619_()) {
                return false;
            }
        }
        return true;
    }

    private static String pf(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }

    private static void line(Consumer<String> note, String area, String what, boolean ok, String detail) {
        note.accept("V484 " + area + " " + what + ": " + pf(ok) + (detail == null || detail.isEmpty() ? "" : " | " + detail));
    }

    /** Every placed banner in the hall flies {@code base} with exactly {@code layers}; at least one spot. */
    private static boolean hallFlies(ServerPlayer p, DojoStore.Dojo d, String base, List<String> layers) {
        ServerLevel lvl = DojoWorld.level(p.m_20194_());
        if (lvl == null) {
            return false;
        }
        DojoPlacer.finishNow();
        List<DojoWorld.BannerSpot> placed = DojoWorld.bannersOn(lvl, d.plot);
        if (placed.isEmpty() || placed.size() != DojoWorld.bannerSpots(d).size()) {
            return false;
        }
        for (DojoWorld.BannerSpot b : placed) {
            if (!b.base().equals(base) || !b.patterns().equals(layers)) {
                return false;
            }
        }
        return true;
    }

    private static int hallBanners(ServerPlayer p, DojoStore.Dojo d) {
        ServerLevel lvl = DojoWorld.level(p.m_20194_());
        return lvl == null ? -1 : DojoWorld.bannersOn(lvl, d.plot).size();
    }

    /** Six layers, every one a different pattern and colour. */
    static final List<String> SIX = List.of("bs:15", "cr:0", "mc:14", "bo:11", "ts:4", "flo:1");

    /** Base {@code base} and the {@link #SIX} layers through the editor's own buttons. */
    private static void design(ServerPlayer p, String base) {
        act(p, "dojo_bedit_base", base);
        for (String l : SIX) {
            act(p, "dojo_bedit_add", l);
        }
    }

    // ------------------------------------------------------------------ J: founding step 3, no banner item

    static void founding(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        // The probe player walks it for the screenshots (step 3 and the editor while founding), then forgets it.
        typed(player, "dojo_found_name", "Probe Shot Hall");
        act(player, "dojo_found_style", "KI");
        shot(player, player, keep, "founding step 3", () -> open(player, "found_banner"));
        act(player, "dojo_bedit_base", "red");
        act(player, "dojo_bedit_add", "cr:4");
        act(player, "dojo_bedit_add", "bo:15");
        shot(player, player, keep, "founding editor", () -> open(player, "dojo_banner_edit"));
        DojoFounding.forget(player.m_20148_());

        ServerPlayer f = fake(player, "V484Founder", fakes);
        f.m_150109_().m_6211_();
        typed(f, "dojo_found_name", "V484 Free Banner");
        GuiOpenPacket step3 = last(act(f, "dojo_found_style", "KI"));
        String[] ed = button(step3, "page:dojo_banner_edit");
        String[] def = button(step3, "do:dojo_found_banner:default");
        line(note, "BANNER", "founding step 3 with an empty inventory offers Design a banner here and the default",
                step3 != null && "found_banner".equals(step3.pageId()) && ed != null && ed[1].contains("Design a banner here")
                        && def != null && def[1].contains("Use a default banner for now") && has(step3, "No banner item needed"),
                step3 == null ? "no page" : step3.pageId() + " " + buttons(step3));
        line(note, "BANNER", "founding step 3 has no carry-a-banner copy and no Check again",
                step3 != null && !has(step3, "You carry no banner") && !has(step3, "Check again") && !has(step3, "Craft any banner")
                        && !has(step3, "6 wool"), "");
        GuiOpenPacket edit = last(open(f, "dojo_banner_edit"));
        String[] save = button(edit, "do:dojo_bedit_save");
        line(note, "BANNER", "the editor opens while founding (no dojo yet) with a free Use this banner",
                edit != null && "dojo_banner_edit".equals(edit.pageId()) && has(edit, "Banner editor") && save != null
                        && save[1].contains("Use this banner (free)"), edit == null ? "no page" : buttons(edit));
        design(f, "purple");
        line(note, "BANNER", "founding design: base + 6 layers, a 7th refused",
                "lmbanner:purple/bs:15,cr:0,mc:14,bo:11,ts:4,flo:1".equals(DojoBannerEditor.draftIcon(f)),
                DojoBannerEditor.draftIcon(f));
        act(f, "dojo_bedit_add", "gra:2");
        boolean seventh = DojoBannerEditor.draftIcon(f).split(",").length == 6;
        GuiOpenPacket conf = last(act(f, "dojo_bedit_save", ""));
        line(note, "BANNER", "Use this banner goes to the founding confirm with the design (no item read)",
                seventh && conf != null && "found_confirm".equals(conf.pageId()) && has(conf, "Purple")
                        && !has(conf, "banner item stays"), conf == null ? "no page" : conf.pageId());
        act(f, "dojo_found_confirm", "");
        DojoStore.Dojo d = DojoService.dojoOf(f);
        line(note, "BANNER", "founded dojo record carries the designed banner; nothing was ever held or taken",
                d != null && "purple".equals(d.bannerBase) && SIX.equals(d.bannerPatterns) && emptyInventory(f)
                        && d.identityChangedAt == 0L, d == null ? "no dojo" : d.bannerBase + " " + d.bannerPatterns);
        if (d != null) {
            line(note, "BANNER", "the founded hall flies the designed banner on every spot",
                    hallFlies(f, d, "purple", SIX), hallBanners(f, d) + " banners placed");
            GuiOpenPacket home = last(open(f, "home"));
            line(note, "BANNER", "Dojo Home shows the designed banner", has(home, "Purple"),
                    home == null ? "no page" : home.pageId());
        }
    }

    /** The tallest banner pages: four carried banners (the most listed) on founding step 3 and the pick page. */
    static void crowded(ServerPlayer player, Consumer<String> note, List<ServerPlayer> fakes) {
        ServerPlayer f = fake(player, "V484Crowd", fakes);
        f.m_150109_().m_6211_();
        for (String c : List.of("red", "blue", "green", "black", "white")) {
            f.m_150109_().m_36054_(new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                    new net.minecraft.resources.ResourceLocation("minecraft", c + "_banner"))));
        }
        typed(f, "dojo_found_name", "V484 Crowded Hall");
        GuiOpenPacket step3 = last(act(f, "dojo_found_style", "STRIKE"));
        int copies = 0;
        for (JsonElement el : step3 == null ? new JsonArray()
                : JsonParser.parseString(step3.buttonsJson()).getAsJsonArray()) {
            if (bare(el.getAsJsonObject().get("id").getAsString()).startsWith("do:dojo_found_banner:slot")
                    || bare(el.getAsJsonObject().get("id").getAsString()).startsWith("do:dojo_found_banner:hand")) {
                copies++;
            }
        }
        line(note, "BANNER", "founding step 3 lists at most 2 carried banners under the editor and the default",
                copies == 2 && button(step3, "page:dojo_banner_edit") != null, copies + " copies");
        act(f, "dojo_found_banner", "default");
        act(f, "dojo_found_confirm", "");
        open(f, "dojo_banner");
        f.m_150109_().m_6211_();
    }

    // ------------------------------------------------------------------ J: the pick page, no banner item

    static void pickPage(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        // The probe player's banner page (default banner) for the screenshot.
        DojoStore.Dojo mine = DojoService.dojoOf(player);
        if (mine != null) {
            mine.bannerBase = "";
            mine.bannerPatterns = new ArrayList<>();
            shot(player, player, keep, "banner pick page", () -> open(player, "dojo_banner"));
        }

        ServerPlayer f = fake(player, "V484Picker", fakes);
        f.m_150109_().m_6211_();
        typed(f, "dojo_found_name", "V484 Pick Hall");
        act(f, "dojo_found_style", "MELEE");
        act(f, "dojo_found_banner", "default");
        act(f, "dojo_found_confirm", "");
        DojoStore.Dojo d = DojoService.dojoOf(f);
        if (d == null) {
            line(note, "BANNER", "a default-banner dojo is founded for the pick page", false, "no dojo");
            return;
        }
        d.points = 50;
        GuiOpenPacket pick = last(open(f, "dojo_banner"));
        String[] ed = button(pick, "page:dojo_banner_edit");
        line(note, "BANNER", "pick page with an empty inventory: Design a banner here, no carry copy, no Check again",
                pick != null && "dojo_banner".equals(pick.pageId()) && ed != null && has(pick, "no item needed")
                        && !has(pick, "Check again") && !has(pick, "Craft any banner") && !has(pick, "6 wool")
                        && button(pick, "do:dojo_banner_set:") == null, pick == null ? "no page" : buttons(pick));
        act(f, "dojo_bedit_reset", "");
        design(f, "cyan");
        GuiOpenPacket after = last(act(f, "dojo_bedit_save", ""));
        line(note, "BANNER", "editor Save from the pick page writes base + 6 layers, first banner free",
                "cyan".equals(d.bannerBase) && SIX.equals(d.bannerPatterns) && d.points == 50 && d.identityChangedAt == 0L
                        && emptyInventory(f), d.bannerBase + " " + d.bannerPatterns + " points=" + d.points
                        + (after == null ? "" : " -> " + after.pageId()));
        line(note, "BANNER", "the hall flies the saved banner on every spot", hallFlies(f, d, "cyan", SIX),
                hallBanners(f, d) + " banners placed");
        line(note, "BANNER", "the dojo record's banner icon is the editor design",
                "lmbanner:cyan/bs:15,cr:0,mc:14,bo:11,ts:4,flo:1".equals(DojoFounding.bannerIcon(d)), DojoFounding.bannerIcon(d));
        // The copy list stays a convenience: with a carried banner it is listed under the editor, item kept.
        var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                new net.minecraft.resources.ResourceLocation("minecraft", "lime_banner"));
        f.m_150109_().m_36054_(new ItemStack(item));
        GuiOpenPacket carry = last(open(f, "dojo_banner"));
        line(note, "BANNER", "a carried banner is still offered as a copy below the editor",
                button(carry, "do:dojo_banner_set:") != null && button(carry, "page:dojo_banner_edit") != null
                        && has(carry, "You can also copy a banner you carry"), buttons(carry));
        f.m_150109_().m_6211_();
    }

    // ------------------------------------------------------------------ N: dojo navigation

    /**
     * "Your dojos" on its own row, the last one above the footer: every button after it is on one lower row (the
     * footer), and no other button shares its row. "x=<x>" when so, a reason otherwise, null when it is missing.
     */
    /** A button's x / y on {@code p} (-1 when it is not there). */
    private static int x(GuiOpenPacket p, String idPart) {
        return coord(p, idPart, "x");
    }

    private static int y(GuiOpenPacket p, String idPart) {
        return coord(p, idPart, "y");
    }

    private static int coord(GuiOpenPacket p, String idPart, String k) {
        if (p == null) {
            return -1;
        }
        for (com.google.gson.JsonElement el : JsonParser.parseString(p.buttonsJson()).getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            if (bare(o.get("id").getAsString()).startsWith(idPart)) {
                return o.get(k).getAsInt();
            }
        }
        return -1;
    }

    private static String switcherSpot(GuiOpenPacket p) {
        if (p == null) {
            return null;
        }
        JsonArray arr = JsonParser.parseString(p.buttonsJson()).getAsJsonArray();
        int at = -1;
        for (int i = 0; i < arr.size(); i++) {
            if (bare(arr.get(i).getAsJsonObject().get("id").getAsString()).equals("page:dojo_mine")) {
                at = i;
            }
        }
        if (at < 0) {
            return null;
        }
        JsonObject me = arr.get(at).getAsJsonObject();
        int y = me.get("y").getAsInt();
        Integer footerY = null;
        for (int i = 0; i < arr.size(); i++) {
            if (i == at) {
                continue;
            }
            int by = arr.get(i).getAsJsonObject().get("y").getAsInt();
            String bid = bare(arr.get(i).getAsJsonObject().get("id").getAsString());
            if (by == y) {
                return "shares its row";
            }
            // 4.8.11: the tab's section row sits between Your dojos and the footer (its cells are navigation)
            if (by > y && !com.dbzlegacy.adaptivedifficulty.gui.ultra.UltraDojoScreens.isSection(bid)) {
                if (footerY != null && footerY != by) {
                    return "more than the footer below it";
                }
                footerY = by;
            }
        }
        return "x=" + me.get("x").getAsInt();
    }

    static void navigation(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        DojoStore store = DojoStore.get();
        ServerPlayer m = fake(player, "V484NavMaster", fakes);
        ServerPlayer s = fake(player, "V484NavPupil", fakes);
        ServerPlayer t = fake(player, "V484NavJunior", fakes);
        DojoStore.Dojo dm = dojo(m, "V484 Nav Hall", "MELEE");
        bond(m, s, 0L);
        String su = s.m_20148_().toString();

        // N1: a disciple founds their own dojo; the bond stays.
        GuiOpenPacket home = last(open(s, "home"));
        String[] found = button(home, "page:found");
        line(note, "NAV", "a disciple's Home offers Found a dojo (free) (4.8.8 label)", found != null
                && found[1].contains("Found a dojo (free)"), buttons(home));
        int grant = DojoService.foundingGrant(store.players.get(su), store.dojos.containsKey(su));
        typed(s, "dojo_found_name", "V484 Pupil Hall");
        act(s, "dojo_found_style", "KI");
        act(s, "dojo_found_banner", "default");
        GuiOpenPacket landed = last(act(s, "dojo_found_confirm", ""));
        DojoStore.Dojo own = store.dojos.get(su);
        SparStore.MentorBond b = SparStore.get().bondsByPlayer.get(su);
        line(note, "NAV", "founding as a disciple works: 1 ring and the grant, the bond stays", own != null && own.open
                && DojoService.arenas(own) == 1 && own.points == grant && b != null
                && m.m_20148_().toString().equals(b.mentorUuid) && DojoService.disciples(dm).contains(su),
                own == null ? "no dojo" : "rings=" + DojoService.arenas(own) + " points=" + own.points + "/" + grant);
        line(note, "NAV", "after founding they land on their own dojo's Home", landed != null
                && "home".equals(landed.pageId()) && DojoService.viewedDojo(s) == own && has(landed, "V484 Pupil Hall"),
                landed == null ? "no page" : landed.pageId());
        GuiOpenPacket mine = last(open(s, "dojo_mine"));
        line(note, "NAV", "Your dojos lists both (Master and Disciple)", DojoService.affiliations(s.m_20148_()).size() == 2
                && has(mine, "V484 Pupil Hall") && has(mine, "V484 Nav Hall") && has(mine, "Master")
                && has(mine, "Disciple"), mine == null ? "no page" : mine.pageId());
        line(note, "NAV", "owning an open dojo still refuses a second founding",
                "You're already in a dojo.".equals(DojoService.foundProblem(s))
                        && "You're already in a dojo.".equals(DojoService.found(s, "V484 Second", "KI", "", List.of())),
                DojoService.foundProblem(s));
        DojoService.view(s.m_20148_(), dm.masterUuid);
        line(note, "NAV", "no Found your own dojo once they own one", button(last(open(s, "home")), "page:found") == null, "");

        // N2: the switcher in one place on every Dojo page; style and banner picks keep their own cell.
        own.style = "";
        bond(s, t, 0L);
        DojoService.view(s.m_20148_(), su);
        // 4.8.11: on Home, Your dojos is in the footer's left slot (Home's footer is a lone Back to main menu).
        String[] pages = {"dojo_upgrades", "dojo_up:" + DojoCatalog.ARENA, "dojo_members",
                "dojo_member:" + t.m_20148_(), "dojo_wars", "dojo_settings"};
        StringBuilder spots = new StringBuilder();
        boolean same = true;
        String first = null;
        for (String pg : pages) {
            GuiOpenPacket p = last(open(s, pg));
            String spot = switcherSpot(p);
            spots.append(pg).append('=').append(spot).append(' ');
            if (spot == null || !spot.startsWith("x=") || (first != null && !first.equals(spot))) {
                same = false;
            }
            first = first == null ? spot : first;
        }
        GuiOpenPacket h0 = last(open(s, "home"));
        line(note, "NAV", "Your dojos sits in the same place on Upgrades, an upgrade, Members, a member, Wars, Settings;"
                + " on Home in the footer's left slot", same && button(h0, "page:dojo_mine") != null
                && x(h0, "page:dojo_mine") < x(h0, "nav:hub") && y(h0, "page:dojo_mine") == y(h0, "nav:hub"),
                spots.toString());
        GuiOpenPacket trophyHome = last(open(s, "home"));
        GuiOpenPacket trophies = last(open(s, "dojo_trophies"));
        String[] tb = button(trophyHome, "page:dojo_trophies");
        line(note, "NAV", "Trophies is a Home section (one tap); the Trophies page lists all six",
                tb != null && tb[1].equals("Trophies") && trophies != null && "dojo_trophies".equals(trophies.pageId())
                        && has(trophies, "First Blood") && has(trophies, "Season Champion") && !has(trophyHome, "First Blood"),
                tb == null ? buttons(trophyHome) : tb[1]);
        GuiOpenPacket noStyle = last(open(s, "home"));
        line(note, "NAV", "a master with no style yet keeps Pick a style and still sees Your dojos",
                button(noStyle, "label=Pick a style (free)") != null && button(noStyle, "page:dojo_mine") != null,
                buttons(noStyle));
        act(s, "dojo_switch", dm.masterUuid);
        GuiOpenPacket theirs = last(open(s, "dojo_members"));
        line(note, "NAV", "View switches the dojo the pages show and act on", DojoService.viewedDojo(s) == dm
                && has(theirs, "master V484NavMaster") && button(theirs, "page:dojo_promote_ask:") == null
                && "Only the master names elites.".equals(DojoService.promote(s, t.m_20148_().toString()))
                && switcherSpot(theirs) != null, theirs == null ? "" : buttons(theirs));
        act(s, "dojo_switch", su);
        line(note, "NAV", "View back to their own dojo", DojoService.viewedDojo(s) == own, "");

        // N1: a closed own dojo goes through reopen, not a second founding.
        own.open = false;
        DojoService.view(s.m_20148_(), dm.masterUuid);
        GuiOpenPacket closed = last(open(s, "home"));
        line(note, "NAV", "a closed own dojo: founding refused with the reopen reason, Home offers reopen",
                DojoService.foundProblem(s) != null && DojoService.foundProblem(s).contains("Reopen")
                        && button(closed, "page:dojo_reopen_ask") != null && button(closed, "page:found") == null,
                buttons(closed));
        GuiOpenPacket ask = last(open(s, "dojo_reopen_ask"));
        line(note, "NAV", "the reopen page warns before the click", has(ask, "every upgrade drops one tier")
                && button(ask, "do:dojo_reopen") != null, ask == null ? "" : buttons(ask));
        act(s, "dojo_reopen", "");
        line(note, "NAV", "reopen opens it again and shows it", own.open && DojoService.viewedDojo(s) == own, "");

        // N3: Recruit disciples on Members (master) goes straight to the Recruit page.
        GuiOpenPacket mem = last(open(m, "dojo_members"));
        String[] rec = button(mem, "page:pick_apprentice");
        line(note, "NAV", "Members (master) has Recruit disciples", rec != null && rec[1].contains("Recruit disciples"),
                buttons(mem));
        GuiOpenPacket recruit = last(open(m, "pick_apprentice"));
        line(note, "NAV", "it opens the Recruit page with the unchanged invite flow", recruit != null
                && recruit.pageId().startsWith("pick_apprentice") && has(recruit, "Recruit disciples")
                && (button(recruit, "pick_confirm:mentor_invite") != null || has(recruit, "Nobody else is online")),
                recruit == null ? "no page" : recruit.pageId() + " " + buttons(recruit));
        DojoService.view(s.m_20148_(), dm.masterUuid);
        GuiOpenPacket notMaster = last(open(s, "dojo_members"));
        line(note, "NAV", "a disciple's Members has no Recruit disciples", button(notMaster, "page:pick_apprentice") == null,
                "");

        // N4: Masters & Disciples everywhere, the route unchanged.
        GuiOpenPacket mentor = last(open(m, "mentor"));
        GuiOpenPacket mh = last(open(m, "home"));
        // 4.8.11: Members keeps four names, Recruit disciples and Previous members; Masters & Disciples is on Home.
        line(note, "NAV", "Masters & Disciples on Home and its own page; page:mentor resolves", mentor != null
                && "mentor".equals(mentor.pageId()) && has(mentor, "Masters & Disciples") && !has(mentor, "Training bonds")
                && button(mh, "label=Masters & Disciples") != null && !has(mh, "Training bonds"),
                mentor == null ? "" : mentor.pageId());

        // Shots: the probe player as a disciple of the nav hall too (two dojos).
        bond(m, player, 0L);
        DojoService.view(player.m_20148_(), player.m_20148_().toString());
        shot(player, player, keep, "home two dojos", () -> open(player, "home"));
        shot(player, player, keep, "your dojos", () -> open(player, "dojo_mine"));
        shot(player, player, keep, "members recruit", () -> open(player, "dojo_members"));
        shot(player, player, keep, "masters and disciples", () -> open(player, "mentor"));
        shot(player, player, keep, "trophies page", () -> open(player, "dojo_trophies"));
        DojoService.view(player.m_20148_(), dm.masterUuid);
        DojoStore.Dojo mineNow = store.dojos.remove(player.m_20148_().toString());
        shot(player, player, keep, "disciple home found your own", () -> open(player, "home"));
        if (mineNow != null) {
            store.dojos.put(player.m_20148_().toString(), mineNow);
        }
        DojoService.clearView(player.m_20148_());
    }

    // ------------------------------------------------------------------ H: the maxed upgrade page

    static void maxedPage(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        DojoStore.Dojo d = dojo(player, "Probe Maxed Hall", "KI");
        d.upgrades.put(DojoCatalog.ARENA, DojoCatalog.MAX_ARENAS);
        d.upgrades.put(DojoCatalog.TROPHY, DojoCatalog.MAX_ROOM_TIER);
        d.upgrades.put(DojoCatalog.TRAINING, DojoCatalog.MAX_ROOM_TIER);
        d.upgrades.put(DojoCatalog.MEDITATION, 1);
        d.upgrades.put(DojoCatalog.CAPACITY, DojoCatalog.MAX_CAPACITY_LEVEL);
        d.points = 0;
        boolean pics = LmNativeNetwork.takesPictures(player);
        line(note, "MAXED", "the probe player's client takes pictures", pics, "");
        DojoState s = DojoState.of(d);

        GuiOpenPacket trophy = shot(player, player, keep, "maxed trophy hall",
                () -> open(player, "dojo_up:" + DojoCatalog.TROPHY));
        List<String> tp = pictures(trophy);
        line(note, "MAXED", "a maxed room shows its max-tier close-up alone, not the hall map",
                tp.equals(List.of("dojo/cu_trophy_hall_3_ki")) && !has(trophy, "Map: the starred")
                        && !has(trophy, "[Ring 1]") && has(trophy, "Fully built"), tp + " " + (trophy == null ? "no page" : trophy.pageId()));
        GuiOpenPacket arena = shot(player, player, keep, "maxed rings", () -> open(player, "dojo_up:" + DojoCatalog.ARENA));
        List<String> ap = pictures(arena);
        line(note, "MAXED", "six rings: the ring close-up in the hall's look, alone",
                ap.equals(List.of("dojo/cu_arena_" + s.tier + "_ki")) && !has(arena, "Map: the starred"), ap.toString());
        GuiOpenPacket med = shot(player, player, keep, "meditation tier 1 of 3",
                () -> open(player, "dojo_up:" + DojoCatalog.MEDITATION));
        List<String> mp = pictures(med);
        line(note, "MAXED", "a track with tiers left keeps Now / After / Where", mp.size() == 3
                && mp.get(0).equals("dojo/cu_meditation_1_ki") && mp.get(1).equals("dojo/cu_meditation_2_ki"), mp.toString());
        GuiOpenPacket cap = shot(player, player, keep, "maxed capacity", () -> open(player, "dojo_up:" + DojoCatalog.CAPACITY));
        line(note, "MAXED", "maxed capacity is unchanged: no picture, no map, Fully built",
                pictures(cap).isEmpty() && !has(cap, "Map: the starred") && has(cap, "Fully built. Nothing more to buy here.")
                        && has(cap, "Fully upgraded"), cap == null ? "no page" : buttons(cap));

        // A text client (no pictures) keeps the map on a maxed page.
        ServerPlayer t = fake(player, "V484TextMaster", fakes);
        DojoStore.Dojo dt = dojo(t, "V484 Text Hall", "KI");
        dt.upgrades.put(DojoCatalog.TROPHY, DojoCatalog.MAX_ROOM_TIER);
        GuiOpenPacket text = last(open(t, "dojo_up:" + DojoCatalog.TROPHY));
        line(note, "MAXED", "a text client keeps the map (its floor, no star) on the maxed page",
                !LmNativeNetwork.takesPictures(t) && pictures(text).isEmpty() && has(text, "Ground floor:")
                && !has(text, "Map: the starred") && has(text, "Fully built"),
                text == null ? "no page" : text.pageId());
    }

    // ------------------------------------------------------------------ I: tap a name to promote

    static void promote(ServerPlayer player, Consumer<String> note, BiConsumer<String, List<GuiOpenPacket>> keep,
            List<ServerPlayer> fakes) {
        DojoStore.Dojo d = DojoService.dojoOf(player);
        if (d == null) {
            d = dojo(player, "Probe Maxed Hall", "KI");
        }
        d.upgrades.put(DojoCatalog.CAPACITY, DojoCatalog.MAX_CAPACITY_LEVEL);
        ServerPlayer a = fake(player, "V484Alder", fakes);
        ServerPlayer b = fake(player, "V484Birch", fakes);
        ServerPlayer c = fake(player, "V484Cedar", fakes);
        ServerPlayer e = fake(player, "V484Elm", fakes);
        bond(player, a, 0L);
        bond(player, b, System.currentTimeMillis());          // joined now: the 3-day rule blocks
        bond(player, c, 0L);
        bond(player, e, 0L);
        String au = a.m_20148_().toString(), bu = b.m_20148_().toString(), cu = c.m_20148_().toString(),
                eu = e.m_20148_().toString();
        d.elites.clear();

        GuiOpenPacket members = shot(player, player, keep, "members", () -> open(player, "dojo_members"));
        // 4.8.8 (B1): a name opens the member page (no View button, no promote control on the list).
        String[] nameA = button(members, "page:dojo_member:" + au);
        line(note, "PROMOTE", "a disciple's name opens their page (4.8.8: no separate View button)",
                nameA != null && nameA[1].contains("V484Alder") && button(members, "label=View") == null,
                buttons(members));
        line(note, "PROMOTE", "no Make elite side button and no promote action on the list",
                button(members, "do:dojo_promote") == null && button(members, "label=Make elite") == null
                        && button(members, "page:dojo_promote_ask:") == null
                        && has(members, "Tap a name to open their page"), "");

        GuiOpenPacket blocked = shot(player, player, keep, "promote ask 3-day rule",
                () -> open(player, "dojo_promote_ask:" + bu));
        String[] lockB = button(blocked, "label=Make elite - not yet");
        line(note, "PROMOTE", "the 3-day rule shows on the page before the click, confirm dim",
                blocked != null && has(blocked, "can be an elite in") && lockB != null && "dim".equals(lockB[2])
                        && button(blocked, "do:dojo_promote_list") == null, blocked == null ? "no page" : buttons(blocked));
        GuiOpenPacket refused = last(act(player, "dojo_promote_list", bu));
        line(note, "PROMOTE", "a refused promote stays on the page with the reason inline", !d.elites.contains(bu)
                && refused != null && ("dojo_promote_ask:" + bu).equals(refused.pageId()) && has(refused, "can be an elite in"),
                refused == null ? "no page" : refused.pageId());

        GuiOpenPacket ask = shot(player, player, keep, "promote ask", () -> open(player, "dojo_promote_ask:" + au));
        String[] yes = button(ask, "do:dojo_promote_list:" + au);
        line(note, "PROMOTE", "the confirm page says what an elite can do and asks first",
                ask != null && has(ask, "Make V484Alder an elite?") && has(ask, "declare wars") && yes != null
                        && yes[1].contains("Make elite") && !d.elites.contains(au), ask == null ? "no page" : buttons(ask));
        GuiOpenPacket done = last(act(player, "dojo_promote_list", au));
        // 4.8.8 (B1): back where the tap happened, the member page (its Make elite opens the confirm).
        line(note, "PROMOTE", "confirming makes them an elite and returns to their member page with the result",
                d.elites.contains(au) && done != null && ("dojo_member:" + au).equals(done.pageId())
                        && has(done, "is now an elite"),
                done == null ? "no page" : done.pageId());
        act(player, "dojo_promote_list", cu);
        GuiOpenPacket two = shot(player, player, keep, "members with two elites", () -> open(player, "dojo_members"));
        // 4.8.8 (B1): Step down left the row; it stays on the member page.
        line(note, "PROMOTE", "an elite's row: name opens their page, no Step down on the row",
                button(two, "do:dojo_demote:" + au) == null && button(two, "page:dojo_member:" + au) != null
                        && button(two, "page:dojo_promote_ask:" + au) == null, buttons(two));
        GuiOpenPacket max = shot(player, player, keep, "promote ask two elites", () -> open(player, "dojo_promote_ask:" + eu));
        String[] lockE = button(max, "label=Make elite - 2 already");
        line(note, "PROMOTE", "with two elites the page says so and the confirm is dim", d.elites.size() == 2
                && has(max, "already has two elites") && lockE != null && "dim".equals(lockE[2]), max == null ? "" : buttons(max));
        act(player, "dojo_promote_list", eu);
        line(note, "PROMOTE", "a third elite is refused", !d.elites.contains(eu), d.elites.toString());

        // Non-master: the mentor-only gate.
        GuiOpenPacket outsider = last(open(a, "dojo_promote_ask:" + eu));
        String why = DojoService.promote(a, eu);
        line(note, "PROMOTE", "only the master promotes (page and action)", outsider != null
                && has(outsider, "Only the master manages members") && "Only the master names elites.".equals(why)
                && !d.elites.contains(eu), why);

        // View: the member page, with its own Make elite and war rights.
        GuiOpenPacket view = last(open(player, "dojo_member:" + eu));
        line(note, "PROMOTE", "the member page's Make elite opens the confirm (4.8.8)", view != null
                && ("dojo_member:" + eu).equals(view.pageId()) && button(view, "page:dojo_promote_ask:" + eu) != null
                && has(view, "War rights"), view == null ? "no page" : buttons(view));
        GuiOpenPacket elitePage = last(open(player, "dojo_member:" + au));
        line(note, "PROMOTE", "an elite's member page keeps war rights and Step down",
                button(elitePage, "do:dojo_warrights:" + au) != null && button(elitePage, "do:dojo_demote:" + au) != null,
                "");

        // Step down still works.
        act(player, "dojo_demote", au);
        line(note, "PROMOTE", "Step down still works", !d.elites.contains(au), d.elites.toString());

        // The tallest Members page: a full page of 6 rows and the pager (the FIT check reads it).
        for (String n : List.of("V484Fir", "V484Gum", "V484Hazel")) {
            bond(player, fake(player, n, fakes), 0L);
        }
        GuiOpenPacket full = last(open(player, "dojo_members"));
        line(note, "PROMOTE", "a full Members page (names two a row and the pager)", full != null
                && button(full, "label=Next") != null && button(full, "page:dojo_member:") != null, full == null ? "" : buttons(full));
    }
}
