package com.dbzlegacy.legacytextures.patterns;

import com.dbzlegacy.legacytextures.nb.catalog.Catalog;
import com.dbzlegacy.legacytextures.nb.catalog.CatalogEntry;
import com.dbzlegacy.legacytextures.nb.catalog.CreativeOrder;
import com.dbzlegacy.legacytextures.nb.registry.NbCreativeTabs;
import com.dbzlegacy.legacytextures.nb.registry.NbItems;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 0.3.0: one outfit pattern per NB armor set ({@code nbarmors:pattern_<texturePrefix>}), the DragonMineZ way.
 * A blank pattern becomes a set's pattern at DragonMineZ's Pattern Station, and the Kikono Station sews each
 * piece from the pattern, an iron piece and kikono cloth. The recipes are generated datapack files
 * ({@code import/generate_patterns.py}); this class only registers the items and lists them in the creative tabs.
 *
 * <p>Patterns are not catalog entries: the set list is derived from the armor entries' texture prefixes, so
 * nothing that walks {@link Catalog#all()} for wearable pieces sees them. Vanity items get no pattern.
 */
public final class NbPatterns {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "nbarmors");
    private static final Map<String, RegistryObject<Item>> BY_SET = new LinkedHashMap<>();

    private NbPatterns() {
    }

    /** texturePrefix of every armor set, in catalog order. */
    public static List<String> sets() {
        Set<String> seen = new java.util.LinkedHashSet<>();
        for (CatalogEntry e : Catalog.all()) {
            if (e.isArmor()) {
                seen.add(e.texturePrefix);
            }
        }
        return List.copyOf(seen);
    }

    public static String itemId(String set) {
        return "pattern_" + set;
    }

    public static Map<String, RegistryObject<Item>> all() {
        return Collections.unmodifiableMap(BY_SET);
    }

    /** Called from the nbarmors mod constructor with its mod bus. */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(NbPatterns::fillTabs);
    }

    /** Each pattern goes into its set's catalog tab, directly before the set's first piece. */
    private static void fillTabs(BuildCreativeModeTabContentsEvent event) {
        for (Map.Entry<String, RegistryObject<CreativeModeTab>> tab : NbCreativeTabs.BY_ID.entrySet()) {
            if (!event.getTabKey().equals(tab.getValue().getKey())) {
                continue;
            }
            Set<String> placed = new HashSet<>();
            for (CatalogEntry e : CreativeOrder.byTab().get(tab.getKey())) {
                if (!e.isArmor() || !placed.add(e.texturePrefix)) {
                    continue;
                }
                RegistryObject<Item> pattern = BY_SET.get(e.texturePrefix);
                ItemStack first = new ItemStack(NbItems.all().get(e.id).get());
                ItemStack stack = new ItemStack(pattern.get());
                if (event.getEntries().contains(first)) {
                    event.getEntries().putBefore(first, stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
                } else {
                    event.getEntries().put(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
                }
            }
        }
    }

    static {
        for (String set : sets()) {
            BY_SET.put(set, ITEMS.register(itemId(set), () -> new Item(new Item.Properties())));
        }
    }
}
