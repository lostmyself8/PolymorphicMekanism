package com.jerry.polymek.common.network;

import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.assemblicator.AssemblicatorIntegration;
import java.util.List;
import java.util.Optional;
import mekanism.common.item.ItemCraftingFormula;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** An authoritative response scoped to the exact open menu and independent recipe target. */
public record RecipeSnapshot(int containerId, RecipeTargetKey target, List<ItemStack> inputs, List<RecipeOption> options,
                             Optional<ResourceLocation> selected, boolean editable) {

    public RecipeSnapshot {
        inputs = inputs.stream().map(ItemStack::copy).toList();
        options = List.copyOf(options);
    }

    /** Returns input copies so consumers cannot mutate the server input identity retained by this response. */
    @Override
    public List<ItemStack> inputs() {
        return inputs.stream().map(ItemStack::copy).toList();
    }

    /** Rejects responses for another menu, target, slot layout, material, NBT, or ingredient count. */
    public boolean matchesContext(int containerId, RecipeTargetKey target, List<ItemStack> inputs) {
        return this.containerId == containerId && this.target.equals(target) && inputsMatch(this.inputs, inputs);
    }

    /** Compares all raw slots, including counts, tags and Forge capabilities. */
    public static boolean inputsMatch(List<ItemStack> first, List<ItemStack> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int slot = 0; slot < first.size(); slot++) {
            if (!ItemStack.matches(first.get(slot), second.get(slot))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Keeps the last confirmed picker while its recipe source is unchanged. An encoded assemblicator formula
     * supplies the entire template. Other contexts depend on every material, tag and occupied slot.
     * New replies always require {@link #matchesContext(int, RecipeTargetKey, List)} against all exact inputs.
     */
    public boolean matchesPresentationContext(int containerId, RecipeTargetKey target, List<ItemStack> inputs) {
        if (this.containerId != containerId || !this.target.equals(target) || this.inputs.size() != inputs.size()) {
            return false;
        }
        if (inputs.size() == 10 && target.index() == 0 && target.kind().equals(AssemblicatorIntegration.KIND)) {
            ItemStack card = this.inputs.get(0);
            if (card.getItem() instanceof ItemCraftingFormula formula && formula.hasInventory(card)) {
                // Compare the whole card, including the selected recipe, without decoding its nine stored stacks.
                return ItemStack.matches(card, inputs.get(0));
            }
        }
        for (int slot = 0; slot < this.inputs.size(); slot++) {
            ItemStack previous = this.inputs.get(slot);
            ItemStack current = inputs.get(slot);
            if (previous.isEmpty() != current.isEmpty()
                    || !previous.isEmpty() && !ItemStack.isSameItemSameTags(previous, current)) {
                return false;
            }
        }
        return true;
    }

    /** Keeps an unavailable selection visible for recovery only within the inputs represented by this snapshot. */
    public boolean hasMissingSelection() {
        return selected.isPresent() && options.stream().noneMatch(option -> option.id().equals(selected.get()));
    }

    /** Offers a picker for genuine conflicts or a missing explicit choice, never for an ordinary unique recipe. */
    public boolean requiresChoice() {
        return options.size() > 1 || hasMissingSelection();
    }
}
