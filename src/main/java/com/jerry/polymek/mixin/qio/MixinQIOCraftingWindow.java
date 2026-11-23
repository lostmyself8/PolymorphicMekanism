package com.jerry.polymek.mixin.qio;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeOptions;
import com.jerry.polymek.compat.qio.QIOCraftingTarget;
import com.jerry.polymek.compat.qio.QIOSelectionStorage;

import java.util.List;
import java.util.stream.IntStream;

import mekanism.common.content.qio.IQIOCraftingWindowHolder;
import mekanism.common.content.qio.QIOCraftingWindow;
import mekanism.common.inventory.slot.CraftingWindowOutputInventorySlot;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces only recipe resolution; Mekanism retains crafting, replacement, remainder and shift-click logic.
 */
@Mixin(value = QIOCraftingWindow.class, remap = false)
public abstract class MixinQIOCraftingWindow implements QIOCraftingTarget {

    @Shadow
    @Final
    private IQIOCraftingWindowHolder holder;
    @Shadow
    @Final
    private byte windowIndex;
    @Shadow
    @Final
    private CraftingWindowOutputInventorySlot outputSlot;
    @Shadow
    @Nullable
    private CraftingRecipe lastRecipe;
    @Shadow
    private boolean isCrafting;
    @Unique
    @Nullable
    private ResourceLocation polymek$selectedRecipe;
    @Unique
    private boolean polymek$invalidReported;
    @Unique
    private boolean polymek$selectionValidated;
    @Invoker("assembleRecipe")
    protected abstract ItemStack polymek$assemble(CraftingRecipe recipe, RegistryAccess registries);

    @Unique
    private CraftingContainer polymek$craftingInput() {
        CraftingContainer input = MekanismUtils.getDummyCraftingInv();
        QIOCraftingWindow window = (QIOCraftingWindow) (Object) this;
        for (int slot = 0; slot < input.getContainerSize(); slot++) {
            input.setItem(slot, window.getInputSlot(slot).getStack().copy());
        }
        return input;
    }

    @Shadow
    public abstract void invalidateRecipe();

    @Override
    public List<ItemStack> polymek$inputStacks() {
        QIOCraftingWindow window = (QIOCraftingWindow) (Object) this;
        return IntStream.range(0, 9).mapToObj(index -> window.getInputSlot(index).getStack().copy()).toList();
    }

    @Override
    public List<RecipeOption> polymek$options() {
        Level level = holder.getHolderWorld();
        return level == null ? List.of() : RecipeOptions.matching(level, RecipeType.CRAFTING, polymek$craftingInput());
    }

    @Override
    public @Nullable ResourceLocation polymek$selectedRecipe() {
        return polymek$selectedRecipe;
    }

    @Override
    public boolean polymek$canSelect() {
        return !isCrafting && holder.getHolderWorld() != null;
    }

    @Override
    public void polymek$selectRecipe(ResourceLocation id) {
        if (!polymek$canSelect()) {
            throw new IllegalStateException("Cannot change a QIO recipe during crafting");
        }
        polymek$restoreRecipe(id);
        ((QIOSelectionStorage) holder).polymek$storeRecipe(windowIndex, id);
        invalidateRecipe();
    }

    @Override
    public void polymek$restoreRecipe(@Nullable ResourceLocation id) {
        polymek$selectedRecipe = id;
        polymek$invalidReported = false;
        polymek$selectionValidated = false;
        lastRecipe = null;
    }

    @Inject(method = "onContentsChanged", at = @At("HEAD"))
    private void polymek$releaseChoiceForEditedMaterials(CallbackInfo callback) {
        if (polymek$selectedRecipe == null || !polymek$selectionValidated || isCrafting) {
            return;
        }
        Level level = holder.getHolderWorld();
        if (level == null || level.isClientSide()) {
            return;
        }
        CraftingContainer input = polymek$craftingInput();
        Recipe<?> resolved = level.getRecipeManager().byKey(polymek$selectedRecipe).orElse(null);
        // A missing/reloaded recipe remains visibly locked; only an actual material edit releases a known recipe.
        if (!input.isEmpty() && resolved instanceof CraftingRecipe recipe && !recipe.matches(input, level)) {
            polymek$restoreRecipe(null);
            ((QIOSelectionStorage) holder).polymek$storeRecipe(windowIndex, null);
        }
    }

    @Inject(method = "updateOutputSlot", at = @At("HEAD"), cancellable = true)
    private void polymek$resolveSelectedRecipe(Level world, CallbackInfo callback) {
        ResourceLocation selected = polymek$selectedRecipe;
        if (selected == null) {
            return;
        }
        callback.cancel();
        CraftingContainer input = polymek$craftingInput();
        if (input.isEmpty()) {
            lastRecipe = null;
            outputSlot.setEmpty();
            return;
        }
        Recipe<?> resolved = world.getRecipeManager().byKey(selected).orElse(null);
        if (resolved instanceof CraftingRecipe recipe && recipe.matches(input, world)) {
            lastRecipe = recipe;
            outputSlot.setStack(polymek$assemble(recipe, world.registryAccess()));
            polymek$invalidReported = false;
            polymek$selectionValidated = true;
        } else {
            lastRecipe = null;
            outputSlot.setEmpty();
            if (!polymek$invalidReported) {
                PolymorphicMekanism.LOGGER.warn("QIO workbench {} cannot craft selected recipe {}; choose a recipe matching its current inputs", windowIndex, selected);
                polymek$invalidReported = true;
            }
        }
    }
}
