package com.jerry.polymek.mixin.robit;

import com.jerry.polymek.compat.robit.RobitSmeltingChoice;
import com.jerry.polymek.compat.robit.RobitSmeltingTarget;
import mekanism.common.entity.EntityRobit;
import mekanism.common.item.ItemRobit;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Restores an item-carried furnace selection as soon as Mekanism creates its placed Robit. */
@Mixin(ItemRobit.class)
public abstract class MixinItemRobit {

    @Redirect(method = "useOn", at = @At(value = "INVOKE", remap = false,
            target = "Lmekanism/common/entity/EntityRobit;create(Lnet/minecraft/world/level/Level;DDD)Lmekanism/common/entity/EntityRobit;"))
    private EntityRobit polymek$restorePlacedChoice(Level world, double x, double y, double z, UseOnContext context) {
        EntityRobit robit = EntityRobit.create(world, x, y, z);
        if (robit != null) {
            RobitSmeltingChoice choice = RobitSmeltingChoice.read(context.getItemInHand().getTag());
            if (choice != null) {
                ((RobitSmeltingTarget) robit).polymek$restoreSmeltingChoice(choice);
            }
        }
        return robit;
    }
}
