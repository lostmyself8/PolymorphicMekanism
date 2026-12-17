package com.jerry.polymek.mixin.client.jei;

import com.illusivesoulworks.polymorph.client.recipe.RecipesWidget;
import com.jerry.polymek.client.recipe.ContextualRecipesWidget;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.transfer.IRecipeTransferManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Delivers the chosen recipe after JEI 15 has dispatched a successful transfer to the destination menu. */
@Pseudo
@Mixin(targets = "mezz.jei.common.transfer.RecipeTransferUtil", remap = false)
public abstract class MixinRecipeTransferUtil {

    @Inject(method = "transferRecipe(Lmezz/jei/api/recipe/transfer/IRecipeTransferManager;"
            + "Lnet/minecraft/world/inventory/AbstractContainerMenu;Lmezz/jei/api/gui/IRecipeLayoutDrawable;"
            + "Lnet/minecraft/world/entity/player/Player;Z)Z", at = @At("RETURN"))
    private static void polymek$selectTransferredRecipe(IRecipeTransferManager recipeTransferManager, AbstractContainerMenu container,
                                                        IRecipeLayoutDrawable<?> recipeLayout, Player player, boolean maxTransfer, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && player.containerMenu == container && recipeLayout.getRecipe() instanceof Recipe<?> recipe
                && RecipesWidget.get().orElse(null) instanceof ContextualRecipesWidget widget) {
            widget.selectTransferredRecipe(container, recipe.getId());
        }
    }
}
