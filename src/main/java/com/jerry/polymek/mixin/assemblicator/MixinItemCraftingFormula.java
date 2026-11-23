package com.jerry.polymek.mixin.assemblicator;

import com.jerry.polymek.common.PolymekLang;
import com.jerry.polymek.compat.assemblicator.FormulaRecipeSelection;
import java.util.List;
import mekanism.api.NBTConstants;
import mekanism.api.text.EnumColor;
import mekanism.common.item.ItemCraftingFormula;
import mekanism.common.util.ItemDataUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps formula identity and its tooltip in step with Mekanism's native formula clearing. */
@Mixin(ItemCraftingFormula.class)
public abstract class MixinItemCraftingFormula {

    @Inject(method = "setInvalid", at = @At("TAIL"), remap = false)
    private void polymek$clearSelection(ItemStack stack, boolean invalid, CallbackInfo callback) {
        if (!invalid && !((ItemCraftingFormula) (Object) this).hasInventory(stack)) {
            FormulaRecipeSelection.clear(stack);
            ItemDataUtils.removeData(stack, NBTConstants.INVALID);
        }
    }

    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void polymek$describeSelection(ItemStack itemStack, Level world, List<Component> tooltip, TooltipFlag flag, CallbackInfo callback) {
        ResourceLocation selected = FormulaRecipeSelection.get(itemStack);
        if (selected != null) {
            tooltip.add(PolymekLang.RECIPE_SOURCE.translateColored(EnumColor.GRAY));
            tooltip.add(PolymekLang.RECIPE_ENCODED.translateColored(EnumColor.GRAY, selected.toString()));
        }
    }
}
