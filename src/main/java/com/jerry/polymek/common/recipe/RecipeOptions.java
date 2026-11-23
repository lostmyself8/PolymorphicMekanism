package com.jerry.polymek.common.recipe;

import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Produces authoritative previews by assembling recipes against actual stacks, including their NBT. */
public final class RecipeOptions {

    private RecipeOptions() {
    }

    /** Enumerates the complete currently matching set; empty outputs cannot be selected or crafted. */
    public static <I extends Container, R extends Recipe<I>> List<RecipeOption> matching(Level level, RecipeType<R> type, I input) {
        return level.getRecipeManager().getRecipesFor(type, input, level).stream()
                .filter(recipe -> recipe.isSpecial() || !recipe.isIncomplete()).map(recipe -> {
            ItemStack output = recipe.assemble(input, level.registryAccess());
            return output.isEmpty() ? null : new RecipeOption(recipe.getId(), output);
        }).filter(java.util.Objects::nonNull).toList();
    }
}
