package com.dbzlegacy.ltpatprobe;

import com.dbzlegacy.legacytextures.nb.catalog.Catalog;
import com.dbzlegacy.legacytextures.nb.catalog.CatalogEntry;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Test-only client probe for the Legacy Textures 0.3.0 NB armor patterns. Phase from -Dltpat.phase:
 *   A  (Legacy Textures 0.2.9): new flat creative world "ltpat"; NB armor in the inventory and a chest; snapshot.
 *   B  (0.3.0): reopen "ltpat"; the armor is unchanged; craft blank Z and Super at a crafting table; make set
 *      patterns at DragonMineZ's Pattern Station; sew pieces at powered Kikono Stations (pattern and template
 *      consumed, the template's enchantments copied); JEI lists the LT recipes in both station categories;
 *      creative tabs put each pattern right before its set's first piece, with its name.
 *   C  (0.3.0, no DragonMineZ): new world; pattern items exist, no station recipe loads, nothing crashes.
 * Writes ltpat-results.txt in the game dir and quits the game.
 */
@Mod("ltpatprobe")
public final class LtPatternProbe {
    static final Logger LOG = LoggerFactory.getLogger("LtPatternProbe");
    private static final String PHASE = System.getProperty("ltpat.phase", "B");
    private final List<String> out = new ArrayList<>();
    private int fails;
    private int step;
    private int ticks;
    private int wait;
    private CompletableFuture<?> pending;
    private final List<BlockPos> stations = new ArrayList<>();
    private final Map<BlockPos, String> stationPiece = new LinkedHashMap<>();

    public LtPatternProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::onTick);
    }

    // ------------------------------------------------------------------------------------------ plumbing

    private void check(String name, boolean ok) {
        line((ok ? "PASS " : "FAIL ") + name);
        if (!ok) {
            fails++;
        }
    }

    private void line(String s) {
        out.add(s);
        LOG.info("[ltpat] {}", s);
    }

    private static Path game() {
        return FMLPaths.GAMEDIR.get();
    }

    private void finish(Minecraft mc) {
        line(fails == 0 ? "PROBE OK (phase " + PHASE + ")" : "PROBE FAILED " + fails + " (phase " + PHASE + ")");
        try {
            Files.write(game().resolve("ltpat-results.txt"), out, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("write results", e);
        }
        step = 1000;
    }

    /** Run on the integrated server thread and remember the future; the client tick waits for it. */
    private void server(Minecraft mc, Runnable r) {
        MinecraftServer s = mc.m_91092_();
        pending = CompletableFuture.runAsync(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                check("server step threw " + t, false);
                LOG.error("server step", t);
            }
        }, s);
    }

    private static ServerPlayer sp(Minecraft mc) {
        return mc.m_91092_().m_6846_().m_11314_().get(0);
    }

    private static Item item(String id) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
    }

    private static String id(ItemStack s) {
        return String.valueOf(ForgeRegistries.ITEMS.getKey(s.m_41720_()));
    }

    private static String snap(ItemStack s) {
        return id(s) + " x" + s.m_41613_() + " " + (s.m_41783_() == null ? "{}" : s.m_41783_().toString());
    }

    private static ItemStack stack(String id, int n) {
        return new ItemStack(item(id), n);
    }

    private static BlockPos at(ServerPlayer p, int dx, int dz) {
        return p.m_20183_().m_7918_(dx, 0, dz);
    }

    // ------------------------------------------------------------------------------------------ tick

    private void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || step >= 1000) {
            if (step == 1000 && e.phase == TickEvent.Phase.END) {
                quit(Minecraft.m_91087_());
            }
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        if (wait > 0) {
            wait--;
            return;
        }
        if (pending != null) {
            if (!pending.isDone()) {
                return;
            }
            pending = null;
        }
        try {
            Screen scr = mc.f_91080_;
            if (++ticks > 20 * 600 && step < 1000) {
                check("phase " + PHASE + " finished within ten minutes (stuck at step " + step + ", screen "
                        + (scr == null ? "none" : scr.getClass().getName()) + ")", false);
                finish(mc);
                return;
            }
            if (step == 0 && scr != null && scr.getClass().getSimpleName().contains("Onboarding")) {
                mc.m_91152_(new TitleScreen());
                return;
            }
            if (scr instanceof ConfirmScreen cs && step > 0 && step < 5) {
                line("confirm screen " + scr.getClass().getName() + ": proceeding");
                Field f = ConfirmScreen.class.getDeclaredField("f_95649_");
                f.setAccessible(true);
                ((it.unimi.dsi.fastutil.booleans.BooleanConsumer) f.get(cs)).accept(true);
                return;
            }
            if (scr != null && scr.getClass().getName().startsWith("com.dragonminez.") && mc.f_91074_ != null) {
                mc.m_91152_(null);
            }
            switch (PHASE) {
                case "A" -> phaseA(mc);
                case "C" -> phaseC(mc);
                case "D", "E" -> phaseJoin(mc);
                default -> phaseB(mc);
            }
        } catch (Throwable t) {
            check("step " + step + " threw " + t, false);
            LOG.error("probe step {}", step, t);
            finish(mc);
        }
    }

    private boolean atTitle(Minecraft mc) {
        return mc.f_91080_ instanceof TitleScreen;
    }

    private void createWorld(Minecraft mc, String name) {
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.f_244649_);
        WorldOptions options = new WorldOptions(20261213L, false, false);
        mc.m_231466_().m_233157_(name, settings, options,
                ra -> ra.m_175515_(Registries.f_256729_).m_246971_(WorldPresets.f_226438_).m_203334_().m_247748_());
    }

    private boolean inWorld(Minecraft mc) {
        return mc.f_91073_ != null && mc.f_91074_ != null && mc.m_91092_() != null
                && !mc.m_91092_().m_6846_().m_11314_().isEmpty();
    }

    private int quitStep;

    private void quit(Minecraft mc) {
        if (quitStep == 0 && mc.f_91073_ != null) {
            mc.f_91073_.m_7462_();
            mc.m_91320_(new GenericDirtMessageScreen(Component.m_237113_("Saving")));
            quitStep = 1;
            return;
        }
        if (quitStep < 40) {
            quitStep++;
            return;
        }
        if (quitStep == 40) {
            quitStep = 41;
            mc.m_91395_();
        }
    }

    // ------------------------------------------------------------------------------------------ phase A

    private void phaseA(Minecraft mc) throws Exception {
        switch (step) {
            case 0 -> {
                if (atTitle(mc)) {
                    createWorld(mc, "ltpat");
                    step = 1;
                }
            }
            case 1, 2, 3, 4 -> {
                if (inWorld(mc)) {
                    step = 5;
                    wait = 60;
                }
            }
            case 5 -> {
                server(mc, () -> {
                    ServerPlayer p = sp(mc);
                    List<String> snap = new ArrayList<>();
                    ItemStack a = stack("nbarmors:aeos_chest", 1);
                    ItemStack b = stack("nbarmors:angel1_chest", 1);
                    b.m_41663_(ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft:protection")), 2);
                    b.m_41714_(Component.m_237113_("Named Angel"));
                    ItemStack c = stack("nbarmors:aeoshead", 1);
                    p.m_150109_().m_6211_();
                    p.m_150109_().m_6836_(0, a);
                    p.m_150109_().m_6836_(1, b);
                    p.m_150109_().m_6836_(2, c);
                    BlockPos cp = at(p, 3, 0);
                    p.m_9236_().m_46597_(cp, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft:chest")).m_49966_());
                    ChestBlockEntity chest = (ChestBlockEntity) p.m_9236_().m_7702_(cp);
                    ItemStack d = stack("nbarmors:aeos_boots", 1);
                    d.m_41663_(ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft:unbreaking")), 3);
                    chest.m_6836_(0, stack("nbarmors:aeos_legs", 1));
                    chest.m_6836_(1, d);
                    chest.m_6836_(2, stack("nbarmors:angel1_legs", 1));
                    for (int i = 0; i < 3; i++) {
                        snap.add("inv" + i + " " + snap(p.m_150109_().m_8020_(i)));
                    }
                    for (int i = 0; i < 3; i++) {
                        snap.add("chest" + i + " " + snap(chest.m_8020_(i)));
                    }
                    snap.add("chestpos " + cp.m_123341_() + " " + cp.m_123342_() + " " + cp.m_123343_());
                    ArmorItem ai = (ArmorItem) item("nbarmors:aeos_chest");
                    snap.add("aeos_chest defense " + ai.m_40404_() + " toughness " + ai.m_40405_());
                    try {
                        Files.write(game().resolve("ltpat-phaseA.txt"), snap, StandardCharsets.UTF_8);
                    } catch (IOException ex) {
                        throw new RuntimeException(ex);
                    }
                    snap.forEach(this::line);
                    check("phase A: NB armor in the inventory and a chest (" + snap.size() + " lines saved)",
                            !p.m_150109_().m_8020_(1).m_41619_() && !chest.m_8020_(1).m_41619_());
                    mc.m_91092_().m_195514_(true, true, true);
                });
                step = 6;
            }
            case 6 -> finish(mc);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------------------------------ phase C

    private void phaseC(Minecraft mc) throws Exception {
        switch (step) {
            case 0 -> {
                if (atTitle(mc)) {
                    check("Legacy Textures loads without DragonMineZ (dragonminez absent: "
                            + !ModList.get().isLoaded("dragonminez") + ")", !ModList.get().isLoaded("dragonminez"));
                    createWorld(mc, "ltpatc");
                    step = 1;
                }
            }
            case 1, 2, 3, 4 -> {
                if (inWorld(mc)) {
                    step = 5;
                    wait = 40;
                }
            }
            case 5 -> {
                server(mc, () -> {
                    long patterns = ForgeRegistries.ITEMS.getKeys().stream()
                            .filter(k -> k.m_135827_().equals("nbarmors") && k.m_135815_().startsWith("pattern_")).count();
                    check("without DragonMineZ the 316 pattern items still exist (" + patterns + ")", patterns == 316);
                    long nbRecipes = mc.m_91092_().m_129894_().m_44051_().stream()
                            .filter(r -> r.m_6423_().m_135827_().equals("nbarmors")).count();
                    check("without DragonMineZ no nbarmors recipe loads (" + nbRecipes + "; skipped by their mod_loaded condition)",
                            nbRecipes == 0);
                    check("the world runs (player present)", !mc.m_91092_().m_6846_().m_11314_().isEmpty());
                });
                step = 6;
            }
            case 6 -> finish(mc);
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------------------------------ phases D, E

    private int joinTicks;

    /** D: this client (Legacy Textures 0.2.9) must be turned away by a 0.3.0 server. E: a 0.3.0 client gets in. */
    private void phaseJoin(Minecraft mc) {
        joinTicks++;
        boolean old = PHASE.equals("D");
        String ver = ModList.get().getModContainerById("legacytextures").map(c -> c.getModInfo().getVersion().toString()).orElse("?");
        if (mc.f_91073_ != null && mc.f_91074_ != null && mc.m_91092_() == null) {
            check(old ? "a Legacy Textures " + ver + " client is refused by the 0.3.0 server" : "a Legacy Textures " + ver
                    + " client joins the 0.3.0 server", !old);
            finish(mc);
            return;
        }
        Screen scr = mc.f_91080_;
        if (scr != null && scr.getClass().getName().toLowerCase().contains("disconnect")) {
            StringBuilder why = new StringBuilder(scr.m_96636_().getString());
            for (Class<?> c = scr.getClass(); c != null && c != Screen.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Component.class.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            Object v = f.get(scr);
                            if (v != null) {
                                why.append(" | ").append(((Component) v).getString());
                            }
                        } catch (Exception ignored) {
                            // best effort: the reason text is only for the report
                        }
                    }
                }
            }
            line("disconnect screen " + scr.getClass().getSimpleName() + ": " + why);
            String w = why.toString().toLowerCase();
            boolean versionReason = w.contains("mod") || w.contains("version") || w.contains("channel")
                    || w.contains("incompatible") || w.contains("mismatch");
            check(old ? "a Legacy Textures " + ver + " client is refused by the 0.3.0 server for a mod/version mismatch"
                    + " (not a timeout)" : "a Legacy Textures " + ver + " client joins the 0.3.0 server", old && versionReason);
            finish(mc);
            return;
        }
        if (joinTicks > 20 * 120) {
            check("join result within two minutes", false);
            finish(mc);
        }
    }

    // ------------------------------------------------------------------------------------------ phase B

    private String zSet;
    private String superSet;
    private String helmetSet;
    private String exvaniSet;
    private final List<CatalogEntry> toSew = new ArrayList<>();

    private void pickSets() {
        Map<String, List<CatalogEntry>> sets = new LinkedHashMap<>();
        for (CatalogEntry e : Catalog.all()) {
            if (e.isArmor()) {
                sets.computeIfAbsent(e.texturePrefix, k -> new ArrayList<>()).add(e);
            }
        }
        for (Map.Entry<String, List<CatalogEntry>> s : sets.entrySet()) {
            List<String> slots = s.getValue().stream().map(e -> e.slot).sorted().toList();
            String tab = s.getValue().get(0).tab;
            boolean three = slots.equals(List.of("boots", "chest", "legs"));
            boolean sup = List.of("dbs", "angels", "supkai", "hakais").contains(tab);
            if (zSet == null && three && !sup) {
                zSet = s.getKey();
            } else if (superSet == null && three && sup) {
                superSet = s.getKey();
            } else if (helmetSet == null && slots.size() == 4) {
                helmetSet = s.getKey();
            } else if (exvaniSet == null && tab.equals("exvani") && slots.size() == 1) {
                exvaniSet = s.getKey();
            }
        }
        for (String set : List.of(zSet, superSet, helmetSet, exvaniSet)) {
            toSew.addAll(sets.get(set));
        }
        line("sets: Z " + zSet + ", Super " + superSet + ", helmet " + helmetSet + ", exvani " + exvaniSet
                + " -> " + toSew.size() + " pieces to sew");
    }

    private static boolean isSuper(CatalogEntry e) {
        return List.of("dbs", "angels", "supkai", "hakais").contains(e.tab);
    }

    private void phaseB(Minecraft mc) throws Exception {
        switch (step) {
            case 0 -> {
                if (atTitle(mc)) {
                    mc.m_231466_().m_233133_(mc.f_91080_, "ltpat");
                    step = 1;
                }
            }
            case 1, 2, 3, 4 -> {
                if (inWorld(mc)) {
                    step = 5;
                    wait = 60;
                }
            }
            case 5 -> {
                server(mc, () -> persisted(mc));
                step = 6;
            }
            case 6 -> {
                server(mc, () -> registryAndRecipes(mc));
                step = 7;
            }
            case 7 -> {
                pickSets();
                server(mc, () -> craftBlanks(mc));
                step = 8;
            }
            case 8 -> {
                server(mc, () -> patternStation(mc));
                step = 9;
            }
            case 9 -> {
                server(mc, () -> loadKikono(mc));
                step = 10;
                wait = 20 * 14;
            }
            case 10 -> {
                server(mc, () -> checkKikono(mc));
                step = 11;
            }
            case 11 -> {
                creativeTabs(mc);
                step = 12;
            }
            case 12 -> {
                if (LtPatternJei.runtime == null && wait == 0 && jeiWaits++ < 30) {
                    wait = 20;
                    return;
                }
                jei();
                step = 13;
            }
            case 13 -> finish(mc);
            default -> {
            }
        }
    }

    private int jeiWaits;

    private void persisted(Minecraft mc) {
        ServerPlayer p = sp(mc);
        List<String> before;
        try {
            before = Files.readAllLines(game().resolve("ltpat-phaseA.txt"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            check("phase A snapshot readable", false);
            return;
        }
        Map<String, String> want = new LinkedHashMap<>();
        for (String l : before) {
            int sp = l.indexOf(' ');
            want.put(l.substring(0, sp), l.substring(sp + 1));
        }
        String[] pos = want.get("chestpos").split(" ");
        BlockPos cp = new BlockPos(Integer.parseInt(pos[0]), Integer.parseInt(pos[1]), Integer.parseInt(pos[2]));
        BlockEntity be = p.m_9236_().m_7702_(cp);
        boolean same = be instanceof ChestBlockEntity;
        StringBuilder diff = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            String inv = snap(p.m_150109_().m_8020_(i));
            if (!inv.equals(want.get("inv" + i))) {
                same = false;
                diff.append(" inv").append(i).append(": ").append(inv);
            }
            if (be instanceof ChestBlockEntity c) {
                String ch = snap(c.m_8020_(i));
                if (!ch.equals(want.get("chest" + i))) {
                    same = false;
                    diff.append(" chest").append(i).append(": ").append(ch);
                }
            }
        }
        ArmorItem ai = (ArmorItem) item("nbarmors:aeos_chest");
        String stats = "defense " + ai.m_40404_() + " toughness " + ai.m_40405_();
        check("NB armor saved under 0.2.9 (inventory and chest, enchantments and names) is unchanged under 0.3.0" + diff,
                same);
        check("NB armor stats unchanged (aeos_chest " + stats + ")", stats.equals(want.get("aeos_chest")));
        p.m_150109_().m_6211_();
    }

    private void registryAndRecipes(Minecraft mc) {
        List<ResourceLocation> pats = ForgeRegistries.ITEMS.getKeys().stream()
                .filter(k -> k.m_135827_().equals("nbarmors") && k.m_135815_().startsWith("pattern_")).toList();
        boolean stack64 = pats.stream().allMatch(k -> ForgeRegistries.ITEMS.getValue(k).m_41459_() == 64);
        check("316 pattern items registered, each a plain stack-of-64 item (" + pats.size() + ")", pats.size() == 316 && stack64);
        Map<String, Integer> byType = new LinkedHashMap<>();
        for (Recipe<?> r : mc.m_91092_().m_129894_().m_44051_()) {
            if (r.m_6423_().m_135827_().equals("nbarmors")) {
                byType.merge(String.valueOf(ForgeRegistries.RECIPE_TYPES.getKey(r.m_6671_())), 1, Integer::sum);
            }
        }
        check("server loaded 316 Pattern Station + 878 Kikono Station recipes from Legacy Textures " + byType,
                Integer.valueOf(316).equals(byType.get("dragonminez:pattern_crafting"))
                        && Integer.valueOf(878).equals(byType.get("dragonminez:kikono_crafting")) && byType.size() == 2);
    }

    private ItemStack craftAtTable(ServerPlayer p, BlockPos table, String[] grid, Map<Character, Supplier<ItemStack>> key) {
        CraftingMenu menu = new CraftingMenu(1, p.m_150109_(), ContainerLevelAccess.m_39289_(p.m_9236_(), table));
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                char ch = grid[r].charAt(c);
                if (ch != ' ') {
                    menu.m_38853_(1 + r * 3 + c).m_5852_(key.get(ch).get());
                }
            }
        }
        ItemStack result = menu.m_38853_(0).m_7993_().m_41777_();
        menu.m_7648_(p, 0);
        boolean emptied = true;
        for (int i = 1; i <= 9; i++) {
            emptied &= menu.m_38853_(i).m_7993_().m_41619_();
        }
        if (!emptied) {
            check("crafting grid emptied after taking " + id(result), false);
        }
        return result;
    }

    private ItemStack takeOne(ServerPlayer p, String id) {
        for (int i = 0; i < p.m_150109_().m_6643_(); i++) {
            ItemStack s = p.m_150109_().m_8020_(i);
            if (!s.m_41619_() && id(s).equals(id)) {
                return s.m_41620_(1);
            }
        }
        return ItemStack.f_41583_;
    }

    private int count(ServerPlayer p, String id) {
        int n = 0;
        for (int i = 0; i < p.m_150109_().m_6643_(); i++) {
            ItemStack s = p.m_150109_().m_8020_(i);
            if (!s.m_41619_() && id(s).equals(id)) {
                n += s.m_41613_();
            }
        }
        return n;
    }

    private void craftBlanks(Minecraft mc) {
        ServerPlayer p = sp(mc);
        BlockPos table = at(p, -3, 0);
        p.m_9236_().m_46597_(table, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft:crafting_table")).m_49966_());
        long nSuper = toSew.stream().filter(LtPatternProbe::isSuper).count();
        long nZ = toSew.size() - nSuper;
        int zCrafts = (int) (nZ + 2 * nSuper);
        boolean zOk = true;
        for (int i = 0; i < zCrafts; i++) {
            ItemStack r = craftAtTable(p, table, new String[] {"RRR", "PWP", "RRR"},
                    Map.of('R', () -> stack("minecraft:red_wool", 1), 'P', () -> stack("minecraft:paper", 1),
                            'W', () -> stack("minecraft:white_wool", 1)));
            zOk &= id(r).equals("dragonminez:blank_pattern_z");
        }
        check("crafting table: 6 red wool, 2 paper, 1 white wool make a blank pattern Z (" + zCrafts + " crafted, "
                + count(p, "dragonminez:blank_pattern_z") + " in inventory)", zOk && count(p, "dragonminez:blank_pattern_z") == zCrafts);
        boolean sOk = true;
        for (int i = 0; i < nSuper; i++) {
            ItemStack r = craftAtTable(p, table, new String[] {"CBC", "PWP", "CBC"},
                    Map.of('C', () -> stack("minecraft:cyan_wool", 1), 'P', () -> stack("minecraft:paper", 1),
                            'W', () -> stack("minecraft:white_wool", 1), 'B', () -> takeOne(p, "dragonminez:blank_pattern_z")));
            sOk &= id(r).equals("dragonminez:blank_pattern_super");
        }
        check("crafting table: blank Z upgrades to blank pattern Super with cyan wool (" + nSuper + " crafted)",
                sOk && count(p, "dragonminez:blank_pattern_super") == nSuper && count(p, "dragonminez:blank_pattern_z") == nZ);
    }

    private static int staticInt(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(null);
    }

    private void patternStation(Minecraft mc) {
        try {
            ServerPlayer p = sp(mc);
            ServerLevel lvl = (ServerLevel) p.m_9236_();
            BlockPos st = at(p, -3, 3);
            lvl.m_46597_(st, ForgeRegistries.BLOCKS.getValue(new ResourceLocation("dragonminez:pattern_station")).m_49966_());
            Class<?> menuC = Class.forName("com.dragonminez.common.init.menu.menutypes.PatternStationMenu");
            int result = staticInt(menuC, "RESULT_SLOT");
            int start = staticInt(menuC, "CRAFT_SLOT_START");
            int size = staticInt(menuC, "GRID_SIZE");
            AbstractContainerMenu menu = (AbstractContainerMenu) menuC
                    .getConstructor(int.class, net.minecraft.world.entity.player.Inventory.class, ContainerLevelAccess.class)
                    .newInstance(2, p.m_150109_(), ContainerLevelAccess.m_39289_(lvl, st));
            Map<String, Integer> made = new LinkedHashMap<>();
            boolean allOk = true;
            boolean mirrorOk = false;
            for (CatalogEntry piece : toSew) {
                String set = piece.texturePrefix;
                Recipe<?> r = mc.m_91092_().m_129894_().m_44043_(new ResourceLocation("nbarmors", "pattern_" + set)).orElse(null);
                if (r == null) {
                    check("pattern recipe nbarmors:pattern_" + set + " loaded", false);
                    allOk = false;
                    continue;
                }
                int w = (int) r.getClass().getMethod("getWidth").invoke(r);
                int h = (int) r.getClass().getMethod("getHeight").invoke(r);
                NonNullList<Ingredient> ing = r.m_7527_();
                String blank = isSuper(piece) ? "dragonminez:blank_pattern_super" : "dragonminez:blank_pattern_z";
                boolean mirror = set.equals(zSet) && !made.containsKey(set);
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        Ingredient in = ing.get(y * w + x);
                        if (in.m_43947_()) {
                            continue;
                        }
                        ItemStack want = in.m_43908_()[0];
                        ItemStack put = id(want).equals(blank) ? takeOne(p, blank) : want.m_41777_();
                        int gx = mirror ? (w - 1 - x) : x;
                        menu.m_38853_(start + y * size + gx).m_5852_(put);
                    }
                }
                ItemStack res = menu.m_38853_(result).m_7993_().m_41777_();
                int before = count(p, "nbarmors:pattern_" + set);
                menu.m_7648_(p, result);
                boolean emptied = true;
                for (int i = 0; i < size * size; i++) {
                    emptied &= menu.m_38853_(start + i).m_7993_().m_41619_();
                }
                boolean ok = id(res).equals("nbarmors:pattern_" + set) && count(p, "nbarmors:pattern_" + set) == before + 1 && emptied;
                if (mirror) {
                    mirrorOk = ok;
                }
                allOk &= ok;
                made.merge(set, 1, Integer::sum);
            }
            check("Pattern Station makes each set's pattern from its dye grid and blank (blank and dyes used up): " + made, allOk);
            check("the mirrored grid makes the same pattern (" + zSet + ")", mirrorOk);
            check("blank Super set (" + superSet + ") and blank Z sets all patterned",
                    made.containsKey(superSet) && made.containsKey(zSet) && made.containsKey(helmetSet) && made.containsKey(exvaniSet));
        } catch (Exception e) {
            check("Pattern Station step threw " + e, false);
            LOG.error("pattern station", e);
        }
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private void loadKikono(Minecraft mc) {
        try {
            ServerPlayer p = sp(mc);
            ServerLevel lvl = (ServerLevel) p.m_9236_();
            var block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("dragonminez:kikono_station"));
            int i = 0;
            for (CatalogEntry piece : toSew) {
                BlockPos pos = at(p, 2 + (i % 6) * 2, 2 + (i / 6) * 2);
                i++;
                lvl.m_46597_(pos, block.m_49966_());
                BlockEntity be = lvl.m_7702_(pos);
                Object handler = field(be, "itemHandler");
                Method set = handler.getClass().getMethod("setStackInSlot", int.class, ItemStack.class);
                Recipe<?> r = mc.m_91092_().m_129894_().m_44043_(new ResourceLocation("nbarmors", piece.id)).orElseThrow();
                NonNullList<Ingredient> grid = (NonNullList<Ingredient>) r.getClass().getMethod("getInputs").invoke(r);
                for (int s = 0; s < grid.size() && s < 9; s++) {
                    if (!grid.get(s).m_43947_()) {
                        set.invoke(handler, s, grid.get(s).m_43908_()[0].m_41777_());
                    }
                }
                set.invoke(handler, 9, takeOne(p, "nbarmors:pattern_" + piece.texturePrefix));
                ItemStack template = ((Ingredient) r.getClass().getMethod("getTemplate").invoke(r)).m_43908_()[0].m_41777_();
                template.m_41663_(ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft:protection")), 4);
                set.invoke(handler, 10, template);
                Object energy = field(be, "energyStorage");
                energy.getClass().getMethod("setEnergy", int.class).invoke(energy, 2000);
                stationPiece.put(pos, piece.id);
            }
            line("loaded " + stationPiece.size() + " Kikono Stations (2000 FE each, enchanted iron templates)");
        } catch (Exception e) {
            check("Kikono load step threw " + e, false);
            LOG.error("kikono load", e);
        }
    }

    private void checkKikono(Minecraft mc) {
        try {
            ServerPlayer p = sp(mc);
            ServerLevel lvl = (ServerLevel) p.m_9236_();
            int ok = 0;
            List<String> bad = new ArrayList<>();
            boolean consumed = true;
            boolean enchanted = true;
            for (Map.Entry<BlockPos, String> st : stationPiece.entrySet()) {
                BlockEntity be = lvl.m_7702_(st.getKey());
                Object handler = field(be, "itemHandler");
                Method get = handler.getClass().getMethod("getStackInSlot", int.class);
                ItemStack outp = (ItemStack) get.invoke(handler, 11);
                boolean empty = true;
                for (int s = 0; s <= 10; s++) {
                    empty &= ((ItemStack) get.invoke(handler, s)).m_41619_();
                }
                int prot = EnchantmentHelper.m_44843_(
                        ForgeRegistries.ENCHANTMENTS.getValue(new ResourceLocation("minecraft:protection")), outp);
                if (id(outp).equals("nbarmors:" + st.getValue()) && outp.m_41613_() == 1 && empty && prot == 4) {
                    ok++;
                } else {
                    bad.add(st.getValue() + " -> " + snap(outp) + " inputsEmpty=" + empty);
                }
                consumed &= empty;
                enchanted &= prot == 4;
            }
            check("Kikono Station sewed every piece (" + ok + "/" + stationPiece.size() + ": full Z set " + zSet
                    + ", Super set " + superSet + ", helmet set " + helmetSet + ", exvani " + exvaniSet + ")"
                    + (bad.isEmpty() ? "" : " " + bad), ok == stationPiece.size() && ok == toSew.size());
            check("pattern, template and cloth/string are used up by each craft", consumed);
            check("the iron template's enchantment (Protection IV) is on every sewn piece", enchanted);
        } catch (Exception e) {
            check("Kikono check step threw " + e, false);
            LOG.error("kikono check", e);
        }
    }

    private void creativeTabs(Minecraft mc) {
        CreativeModeTabs.m_269226_(mc.f_91074_.f_108617_.m_247016_(), true, mc.f_91073_.m_9598_());
        int placed = 0;
        List<String> bad = new ArrayList<>();
        List<String> badName = new ArrayList<>();
        for (var tab : com.dbzlegacy.legacytextures.nb.registry.NbCreativeTabs.BY_ID.entrySet()) {
            Collection<ItemStack> shown = tab.getValue().get().m_260957_();
            List<String> ids = shown.stream().map(LtPatternProbe::id).toList();
            for (int i = 0; i < ids.size(); i++) {
                String s = ids.get(i);
                if (!s.startsWith("nbarmors:pattern_")) {
                    continue;
                }
                String set = s.substring("nbarmors:pattern_".length());
                final int at = i;
                String next = i + 1 < ids.size() ? ids.get(i + 1) : "";
                boolean ok = ids.stream().filter(s::equals).count() == 1 && next.startsWith("nbarmors:")
                        && Catalog.all().stream().anyMatch(e -> ("nbarmors:" + e.id).equals(next) && set.equals(e.texturePrefix))
                        && Catalog.all().stream().filter(e -> e.isArmor() && set.equals(e.texturePrefix))
                                .noneMatch(e -> ids.indexOf("nbarmors:" + e.id) < at);
                if (ok) {
                    placed++;
                } else if (bad.size() < 5) {
                    bad.add(tab.getKey() + ":" + set + " next=" + next);
                }
                String name = new ArrayList<>(shown).get(i).m_41786_().getString();
                if (!name.endsWith(" Pattern") || name.startsWith("item.") || !name.equals(I18n.m_118938_("item.nbarmors.pattern_" + set))) {
                    badName.add(set + "=" + name);
                }
            }
        }
        check("creative tabs: all 316 patterns shown, each once, right before its set's first piece (" + placed + ")"
                + (bad.isEmpty() ? "" : " " + bad), placed == 316);
        check("pattern names are readable in game (e.g. " + I18n.m_118938_("item.nbarmors.pattern_" + zSet) + ", "
                + I18n.m_118938_("item.nbarmors.pattern_" + superSet) + ")" + (badName.isEmpty() ? "" : " " + badName.subList(0, Math.min(5, badName.size()))),
                badName.isEmpty());
    }

    private void jei() {
        if (LtPatternJei.runtime == null) {
            check("JEI runtime available", false);
            return;
        }
        Map<String, int[]> found = LtPatternJei.countNbRecipes();
        line("JEI categories (nbarmors recipes / all): " + LtPatternJei.describe(found));
        int[] pat = found.get("dragonminez:pattern_station");
        int[] kik = found.get("dragonminez:kikono_station");
        if (pat == null || kik == null) {
            pat = LtPatternJei.byType(found, "pattern");
            kik = LtPatternJei.byType(found, "kikono");
        }
        check("JEI shows the 316 LT patterns in DragonMineZ's Pattern Station category (" + (pat == null ? "none" : pat[0]) + ")",
                pat != null && pat[0] == 316);
        check("JEI shows the 878 LT pieces in DragonMineZ's Kikono Station category (" + (kik == null ? "none" : kik[0]) + ")",
                kik != null && kik[0] == 878);
    }
}
