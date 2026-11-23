package com.jerry.polymek.mixin.assemblicator;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeOptions;
import com.jerry.polymek.common.recipe.RecipeTarget;
import com.jerry.polymek.compat.assemblicator.FormulaRecipeSelection;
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
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Selects exact crafting recipes while leaving grid movement, consumption and output to Mekanism. */
@Mixin(TileEntityFormulaicAssemblicator.class)
public abstract class MixinFormulaicAssemblicator implements RecipeTarget {

    @Unique private static final String polymek$SELECTED_RECIPE_TAG = "polymek:selected_recipe";
    @Unique private @Nullable ResourceLocation polymek$selected;
    @Unique private List<ItemStack> polymek$selectedInput = List.of();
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
    private List<ItemStack> polymek$copyInput() {
        return craftingGridSlots.stream().map(slot -> slot.getStack().copy()).toList();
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
        inputs.addAll(polymek$copyInput());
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
        return polymek$selected == null && cachedRecipe != null ? cachedRecipe.getId() : polymek$selected;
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
        polymek$selected = id;
        polymek$selectedInput = polymek$copyInput();
        polymek$lastRejected = null;
        cachedRecipe = recipe;
        operatingTicks = 0;
        if (inventory != null) {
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
            if (cachedRecipe == null) {
                if (RecipeSnapshot.inputsMatch(polymek$selectedInput, polymek$copyInput())) {
                    polymek$stop(polymek$selected, callback);
                } else {
                    polymek$selected = null;
                    polymek$selectedInput = List.of();
                    polymek$lastRejected = null;
                }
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

    @Redirect(method = "loadFormula", at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/NonNullList;)Lmekanism/common/content/assemblicator/RecipeFormula;"), remap = false)
    private RecipeFormula polymek$loadEncodedRecipe(Level level, NonNullList<ItemStack> inventory) {
        RecipeFormula loaded = new RecipeFormula(level, inventory);
        ResourceLocation encoded = FormulaRecipeSelection.get(formulaSlot.getStack());
        if (encoded != null) {
            loaded.recipe = polymek$exact(level, polymek$template(inventory), encoded);
        }
        return loaded;
    }

    @Redirect(method = "encodeFormula", at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/Level;Ljava/util/List;)Lmekanism/common/content/assemblicator/RecipeFormula;"), remap = false)
    private RecipeFormula polymek$encodeRecipe(Level level, List<IInventorySlot> slots) {
        RecipeFormula encoded = new RecipeFormula(level, slots);
        if (polymek$selected != null) {
            encoded.recipe = polymek$exact(level, polymek$template(null), polymek$selected);
        }
        if (encoded.recipe != null) {
            FormulaRecipeSelection.set(formulaSlot.getStack(), encoded.recipe.getId());
        }
        return encoded;
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void polymek$readSelection(CompoundTag tag, CallbackInfo callback) {
        polymek$selected = tag.contains(polymek$SELECTED_RECIPE_TAG) ? new ResourceLocation(tag.getString(polymek$SELECTED_RECIPE_TAG)) : null;
        polymek$selectedInput = polymek$selected == null ? List.of() : polymek$copyInput();
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void polymek$writeSelection(CompoundTag tag, CallbackInfo callback) {
        if (polymek$selected != null) {
            tag.putString(polymek$SELECTED_RECIPE_TAG, polymek$selected.toString());
        }
    }
}
