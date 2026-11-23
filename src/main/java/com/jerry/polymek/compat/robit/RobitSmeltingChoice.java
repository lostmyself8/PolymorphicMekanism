package com.jerry.polymek.compat.robit;

import com.jerry.polymek.PolymorphicMekanism;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Stores the Robit's chosen recipe and one fully tagged copy of the material it belongs to. */
public record RobitSmeltingChoice(ResourceLocation recipe, ItemStack input) {

    private static final String KEY = "polymek_smelting_choice";

    public RobitSmeltingChoice {
        Objects.requireNonNull(recipe, "A Robit smelting choice requires a recipe ID");
        if (input.isEmpty()) {
            throw new IllegalArgumentException("A Robit smelting choice requires a material");
        }
        input = input.copyWithCount(1);
    }

    public void write(CompoundTag parent) {
        CompoundTag choice = new CompoundTag();
        choice.putString("recipe", recipe.toString());
        choice.put("input", input.save(new CompoundTag()));
        parent.put(KEY, choice);
    }

    public static @Nullable RobitSmeltingChoice read(@Nullable CompoundTag parent) {
        if (parent == null || !parent.contains(KEY)) {
            return null;
        }
        if (parent.contains(KEY, Tag.TAG_COMPOUND)) {
            CompoundTag choice = parent.getCompound(KEY);
            String id = choice.getString("recipe");
            ResourceLocation recipe = ResourceLocation.tryParse(id);
            ItemStack input = ItemStack.of(choice.getCompound("input"));
            if (!id.isBlank() && recipe != null && !input.isEmpty()) {
                return new RobitSmeltingChoice(recipe, input);
            }
        }
        PolymorphicMekanism.LOGGER.warn("Ignoring unreadable Robit smelting selection in saved NBT: {}", parent.get(KEY));
        return null;
    }

    @Override
    public ItemStack input() {
        return input.copy();
    }

    /** Counts change as the furnace runs. Item identity, tags and compatible capabilities identify the material. */
    public boolean matchesMaterial(ItemStack stack) {
        return ItemStack.isSameItemSameTags(input, stack);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RobitSmeltingChoice choice && recipe.equals(choice.recipe) && matchesMaterial(choice.input);
    }

    @Override
    public int hashCode() {
        return Objects.hash(recipe, input.getItem(), input.getTag());
    }
}
