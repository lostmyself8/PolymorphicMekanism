package com.jerry.polymek.mixin.assemblicator;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeOptions;
import com.jerry.polymek.common.recipe.RecipeTarget;
import com.jerry.polymek.compat.assemblicator.FormulaRecipeSelection;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.content.assemblicator.RecipeFormula;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.item.ItemCraftingFormula;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Selects exact crafting recipes while leaving grid movement, consumption and output to Mekanism. */
@Mixin(TileEntityFormulaicAssemblicator.class)
public abstract class MixinFormulaicAssemblicator implements RecipeTarget {

    @Unique private static final String polymek$SELECTED_RECIPE_TAG = "polymek:selected_recipe";
    @Unique private static final String polymek$SELECTED_INPUT_TAG = "polymek:selected_input";
    @Unique private @Nullable ResourceLocation polymek$selected;
    @Unique private NonNullList<ItemStack> polymek$selectedInput = NonNullList.create();
    @Unique private @Nullable ResourceLocation polymek$lastRejected;

    @Shadow(remap = false) private List<IInventorySlot> craftingGridSlots;
    @Shadow(remap = false) private CraftingRecipe cachedRecipe;
    @Shadow(remap = false) private ItemStack lastOutputStack;
    @Shadow(remap = false) NonNullList<ItemStack> lastRemainingItems;
    @Shadow(remap = false) private boolean isRecipe;
    @Shadow(remap = false) private int operatingTicks;
    @Shadow(remap = false) public RecipeFormula formula;
    @Shadow(remap = false) BasicInventorySlot formulaSlot;
    @Shadow(remap = false) protected abstract void recalculateRecipe();
    @Shadow(remap = false) protected abstract void checkFormula();

    @Unique
    private TileEntityFormulaicAssemblicator polymek$tile() {
        return (TileEntityFormulaicAssemblicator) (Object) this;
    }

    @Unique
    private void polymek$rememberInput() {
        polymek$selectedInput = NonNullList.createWithCapacity(craftingGridSlots.size());
        for (IInventorySlot slot : craftingGridSlots) {
            polymek$selectedInput.add(slot.getStack().copyWithCount(1));
        }
    }

    /** Mekanism consumes and refills one slot at a time. Missing stacks can be transient, differing stacks cannot. */
    @Unique
    private boolean polymek$matchesInput(boolean allowMissing) {
        for (int i = 0; i < craftingGridSlots.size(); i++) {
            ItemStack current = craftingGridSlots.get(i).getStack();
            if (allowMissing && current.isEmpty()) {
                continue;
            }
            if (!ItemStack.isSameItemSameTags(current, polymek$selectedInput.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private @Nullable NonNullList<ItemStack> polymek$formulaInventory() {
        ItemStack stack = formulaSlot.getStack();
        return stack.getItem() instanceof ItemCraftingFormula item ? item.getInventory(stack) : null;
    }

    @Unique
    private CraftingContainer polymek$template(@Nullable NonNullList<ItemStack> encoded) {
        CraftingContainer inventory = MekanismUtils.getDummyCraftingInv();
        for (int i = 0; i < craftingGridSlots.size(); i++) {
            ItemStack stack = encoded == null ? craftingGridSlots.get(i).getStack() : encoded.get(i);
            inventory.setItem(i, stack.copyWithCount(1));
        }
        return inventory;
    }

    @Unique
    private @Nullable CraftingRecipe polymek$exact(Level level, CraftingContainer input, ResourceLocation selected) {
        if (level.getRecipeManager().byKey(selected).orElse(null) instanceof CraftingRecipe recipe
                && (recipe.isSpecial() || !recipe.isIncomplete()) && recipe.matches(input, level)) {
            return recipe;
        }
        return null;
    }

    @Override
    public List<ItemStack> polymek$inputStacks() {
        List<ItemStack> inputs = new ArrayList<>(10);
        inputs.add(formulaSlot.getStack().copy());
        for (IInventorySlot slot : craftingGridSlots) {
            inputs.add(slot.getStack().copy());
        }
        return List.copyOf(inputs);
    }

    @Override
    public List<RecipeOption> polymek$options() {
        Level level = polymek$tile().getLevel();
        return level == null ? List.of() : RecipeOptions.matching(level, RecipeType.CRAFTING, polymek$template(polymek$formulaInventory()));
    }

    @Override
    public @Nullable ResourceLocation polymek$selectedRecipe() {
        if (polymek$formulaInventory() != null) {
            ResourceLocation encoded = FormulaRecipeSelection.get(formulaSlot.getStack());
            return encoded == null && formula != null && formula.recipe != null ? formula.recipe.getId() : encoded;
        }
        if (craftingGridSlots.stream().allMatch(IInventorySlot::isEmpty)) {
            return null;
        }
        if (polymek$selected != null && polymek$matchesInput(false)) {
            return polymek$selected;
        }
        return cachedRecipe == null ? null : cachedRecipe.getId();
    }

    @Override
    public boolean polymek$canSelect() {
        return !polymek$tile().getAutoMode();
    }

    @Override
    public void polymek$selectRecipe(ResourceLocation id) {
        Level level = polymek$tile().getLevel();
        NonNullList<ItemStack> inventory = polymek$formulaInventory();
        CraftingRecipe recipe = level == null ? null : polymek$exact(level, polymek$template(inventory), id);
        if (!polymek$canSelect() || recipe == null) {
            throw new IllegalArgumentException("Assemblicator recipe is locked or no longer matches: " + id);
        }
        polymek$lastRejected = null;
        operatingTicks = 0;
        if (inventory == null) {
            polymek$selected = id;
            polymek$rememberInput();
            cachedRecipe = recipe;
        } else {
            ItemStack updated = formulaSlot.getStack().copy();
            FormulaRecipeSelection.set(updated, id);
            ((ItemCraftingFormula) updated.getItem()).setInvalid(updated, false);
            formulaSlot.setStack(updated);
        }
        recalculateRecipe();
        polymek$tile().markForSave();
    }

    @Inject(method = "recalculateRecipe", at = @At("HEAD"), cancellable = true, remap = false)
    private void polymek$validateSelection(CallbackInfo callback) {
        Level level = polymek$tile().getLevel();
        if (level == null || level.isClientSide || formulaSlot == null || craftingGridSlots == null) {
            return;
        }
        checkFormula();
        ItemStack stack = formulaSlot.getStack();
        ResourceLocation encoded = FormulaRecipeSelection.get(stack);
        NonNullList<ItemStack> inventory = polymek$formulaInventory();
        if (inventory != null && encoded != null) {
            CraftingRecipe current = polymek$exact(level, polymek$template(inventory), encoded);
            if (current == null || ((ItemCraftingFormula) stack.getItem()).isInvalid(stack)) {
                formula = null;
                polymek$stop(encoded, callback);
            } else if (formula == null || formula.recipe != current) {
                formula = new RecipeFormula(level, inventory);
                formula.recipe = current;
            }
        } else if (inventory == null && polymek$selected != null) {
            cachedRecipe = polymek$exact(level, polymek$template(null), polymek$selected);
            if (cachedRecipe != null) {
                // The recipe itself accepts alternate layouts and ingredients. Remember the last valid one.
                if (!polymek$matchesInput(false)) {
                    polymek$rememberInput();
                }
                polymek$lastRejected = null;
            } else if (polymek$matchesInput(false)) {
                polymek$stop(polymek$selected, callback);
            } else if (!polymek$matchesInput(true)) {
                polymek$selected = null;
                polymek$selectedInput.clear();
                polymek$lastRejected = null;
            }
        }
    }

    @Unique
    private void polymek$stop(ResourceLocation recipe, CallbackInfo callback) {
        cachedRecipe = null;
        isRecipe = false;
        lastOutputStack = ItemStack.EMPTY;
        lastRemainingItems = NonNullList.create();
        operatingTicks = 0;
        if (!recipe.equals(polymek$lastRejected)) {
            PolymorphicMekanism.LOGGER.warn("Assemblicator {} stopped: selected recipe {} no longer matches",
                    polymek$tile().getBlockPos(), recipe);
            polymek$lastRejected = recipe;
        }
        callback.cancel();
    }

    @ModifyExpressionValue(method = "loadFormula", remap = false, at = @At(value = "NEW",
            target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/NonNullList;)Lmekanism/common/content/assemblicator/RecipeFormula;"))
    private RecipeFormula polymek$loadEncodedRecipe(RecipeFormula loaded) {
        ResourceLocation encoded = FormulaRecipeSelection.get(formulaSlot.getStack());
        if (encoded != null) {
            loaded.recipe = polymek$exact(polymek$tile().getLevel(), polymek$template(loaded.input), encoded);
        }
        return loaded;
    }

    @ModifyExpressionValue(method = "encodeFormula", remap = false, at = @At(value = "NEW",
            target = "(Lnet/minecraft/world/level/Level;Ljava/util/List;)Lmekanism/common/content/assemblicator/RecipeFormula;"))
    private RecipeFormula polymek$encodeRecipe(RecipeFormula encoded) {
        if (polymek$selected != null && polymek$matchesInput(false)) {
            encoded.recipe = polymek$exact(polymek$tile().getLevel(), polymek$template(encoded.input), polymek$selected);
        }
        if (encoded.recipe != null) {
            FormulaRecipeSelection.set(formulaSlot.getStack(), encoded.recipe.getId());
        }
        return encoded;
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void polymek$readSelection(CompoundTag tag, CallbackInfo callback) {
        polymek$selected = tag.contains(polymek$SELECTED_RECIPE_TAG) ? new ResourceLocation(tag.getString(polymek$SELECTED_RECIPE_TAG)) : null;
        polymek$lastRejected = null;
        if (polymek$selected == null) {
            polymek$selectedInput.clear();
        } else if (tag.contains(polymek$SELECTED_INPUT_TAG)) {
            polymek$selectedInput = NonNullList.withSize(craftingGridSlots.size(), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag.getCompound(polymek$SELECTED_INPUT_TAG), polymek$selectedInput);
        } else {
            polymek$rememberInput();
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void polymek$writeSelection(CompoundTag tag, CallbackInfo callback) {
        if (polymek$selected != null) {
            tag.putString(polymek$SELECTED_RECIPE_TAG, polymek$selected.toString());
            // A complete grid already saves the material identity. Only store a separate template while it differs.
            if (!polymek$matchesInput(false)) {
                tag.put(polymek$SELECTED_INPUT_TAG, ContainerHelper.saveAllItems(new CompoundTag(), polymek$selectedInput));
            }
        }
    }
}
