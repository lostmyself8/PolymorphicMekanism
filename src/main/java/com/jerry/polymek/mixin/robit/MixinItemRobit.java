package com.jerry.polymek.mixin.robit;

import com.jerry.polymek.compat.robit.RobitSmeltingChoice;
import com.jerry.polymek.compat.robit.RobitSmeltingTarget;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mekanism.common.entity.EntityRobit;
import mekanism.common.item.ItemRobit;
import net.minecraft.world.item.context.UseOnContext;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Restores an item-carried furnace selection as soon as Mekanism creates its placed Robit. */
@Mixin(ItemRobit.class)
public abstract class MixinItemRobit {

    @ModifyExpressionValue(method = "useOn", at = @At(value = "INVOKE", remap = false,
            target = "Lmekanism/common/entity/EntityRobit;create(Lnet/minecraft/world/level/Level;DDD)Lmekanism/common/entity/EntityRobit;"))
    private @Nullable EntityRobit polymek$restorePlacedChoice(@Nullable EntityRobit robit, UseOnContext context) {
        if (robit != null) {
            RobitSmeltingChoice choice = RobitSmeltingChoice.read(context.getItemInHand().getTag());
            if (choice != null) {
                ((RobitSmeltingTarget) robit).polymek$restoreSmeltingChoice(choice);
            }
        }
        return robit;
    }
}
