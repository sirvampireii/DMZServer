package com.dbzlegacy.ltpatprobe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

/** Test only: reads JEI's runtime to see which recipes DragonMineZ's station categories list. */
@JeiPlugin
public final class LtPatternJei implements IModPlugin {
    static volatile IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation("ltpatprobe", "jei");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime r) {
        runtime = r;
    }

    /** category uid -> {nbarmors recipes, all recipes}, for every dragonminez category. */
    static Map<String, int[]> countNbRecipes() {
        Map<String, int[]> out = new LinkedHashMap<>();
        List<IRecipeCategory<?>> cats = runtime.getRecipeManager().createRecipeCategoryLookup().includeHidden().get().toList();
        for (IRecipeCategory<?> c : cats) {
            ResourceLocation uid = c.getRecipeType().getUid();
            if (!uid.m_135827_().equals("dragonminez")) {
                continue;
            }
            int[] n = new int[2];
            runtime.getRecipeManager().createRecipeLookup(c.getRecipeType()).get().forEach(r -> {
                n[1]++;
                if (r instanceof Recipe<?> rec && rec.m_6423_().m_135827_().equals("nbarmors")) {
                    n[0]++;
                }
            });
            out.put(uid.toString(), n);
        }
        return out;
    }

    static int[] byType(Map<String, int[]> found, String word) {
        return found.entrySet().stream().filter(e -> e.getKey().contains(word)).map(Map.Entry::getValue).findFirst().orElse(null);
    }

    static String describe(Map<String, int[]> found) {
        StringBuilder b = new StringBuilder();
        found.forEach((k, v) -> b.append(k).append(' ').append(v[0]).append('/').append(v[1]).append("; "));
        return b.toString();
    }
}
