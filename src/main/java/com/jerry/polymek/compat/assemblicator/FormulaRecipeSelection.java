package com.jerry.polymek.compat.assemblicator;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The exact crafting recipe stored on a portable Mekanism crafting formula. */
public final class FormulaRecipeSelection {

    private static final String RECIPE = "polymek:formula_recipe";

    private FormulaRecipeSelection() {
    }

    /** Blank and ordinary Mekanism formulas have no explicit recipe ID. */
    public static @Nullable ResourceLocation get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(RECIPE, Tag.TAG_STRING) ? new ResourceLocation(tag.getString(RECIPE)) : null;
    }

    public static void set(ItemStack stack, ResourceLocation recipe) {
        stack.getOrCreateTag().putString(RECIPE, recipe.toString());
    }

    public static void clear(ItemStack stack) {
        stack.removeTagKey(RECIPE);
    }
}
