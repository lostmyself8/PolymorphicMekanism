package com.jerry.polymek.mixin.qio;

import com.jerry.polymek.compat.qio.QIOCraftingTarget;
import com.jerry.polymek.compat.qio.QIOSelectionStorage;
import mekanism.common.inventory.ItemStackMekanismInventory;
import mekanism.common.inventory.PortableQIODashboardInventory;
import mekanism.common.content.qio.QIOCraftingWindow;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps portable dashboard choices on the actual dashboard stack across menu recreation and world saves.
 */
@Mixin(value = PortableQIODashboardInventory.class, remap = false)
public abstract class MixinPortableQIODashboard extends ItemStackMekanismInventory implements QIOSelectionStorage {

    @Shadow
    private QIOCraftingWindow[] craftingWindows;

    protected MixinPortableQIODashboard(ItemStack stack) {
        super(stack);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void polymek$restoreChoices(ItemStack stack, Inventory inventory, CallbackInfo callback) {
        CompoundTag choices = stack.getTagElement(CHOICES_TAG);
        if (choices == null) {
            return;
        }
        for (int index = 0; index < craftingWindows.length; index++) {
            String key = Integer.toString(index);
            if (choices.contains(key, Tag.TAG_STRING)) {
                ((QIOCraftingTarget) craftingWindows[index]).polymek$restoreRecipe(new ResourceLocation(choices.getString(key)));
                craftingWindows[index].invalidateRecipe();
            }
        }
    }

    @Override
    public void polymek$storeRecipe(int index, @Nullable ResourceLocation recipeId) {
        if (recipeId == null) {
            CompoundTag choices = stack.getTagElement(CHOICES_TAG);
            if (choices != null) {
                choices.remove(Integer.toString(index));
                if (choices.isEmpty()) {
                    stack.removeTagKey(CHOICES_TAG);
                }
            }
        } else {
            stack.getOrCreateTagElement(CHOICES_TAG).putString(Integer.toString(index), recipeId.toString());
        }
    }
}
