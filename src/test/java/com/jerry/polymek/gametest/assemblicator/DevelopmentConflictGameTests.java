package com.jerry.polymek.gametest.assemblicator;

import com.jerry.polymek.common.recipe.RecipeTarget;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Verifies the same two development recipes offered for manual testing through real native machine crafts. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class DevelopmentConflictGameTests {
    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void dirtConflictSwitchesActualOutputAndConsumesIngredients(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, MekanismBlocks.FORMULAIC_ASSEMBLICATOR.getBlock());
        TileEntityFormulaicAssemblicator tile = (TileEntityFormulaicAssemblicator) helper.getBlockEntity(position);
        IInventorySlot input = tile.getInventorySlots(null).stream().filter(slot -> {
            var nativeSlot = slot.createContainerSlot();
            return nativeSlot != null && nativeSlot.x == 26 && nativeSlot.y == 17;
        }).findFirst().orElseThrow(() -> new IllegalStateException("Missing native crafting input slot"));
        input.setStack(new ItemStack(Items.DIRT, 2));
        RecipeTarget target = (RecipeTarget) tile;
        ResourceLocation diamond = new ResourceLocation("polymek", "dev_conflict_diamond");
        ResourceLocation emerald = new ResourceLocation("polymek", "dev_conflict_emerald");
        var options = target.polymek$options();
        helper.assertTrue(options.size() == 2 && options.stream().anyMatch(option -> option.id().equals(diamond))
                && options.stream().anyMatch(option -> option.id().equals(emerald)), "Both development recipes match the same dirt input");

        target.polymek$selectRecipe(diamond);
        helper.assertTrue(tile.craftSingle(), "The native machine crafts the diamond choice");
        helper.assertTrue(input.getCount() == 1 && outputCount(tile, Items.DIAMOND) == 1 && outputCount(tile, Items.EMERALD) == 0,
                "The first craft consumes exactly one dirt and produces exactly one diamond");

        target.polymek$selectRecipe(emerald);
        helper.assertTrue(tile.craftSingle(), "The native machine crafts the emerald choice after switching");
        helper.assertTrue(input.isEmpty() && outputCount(tile, Items.DIAMOND) == 1 && outputCount(tile, Items.EMERALD) == 1,
                "The switched craft consumes the remaining dirt and produces exactly one emerald");
        helper.succeed();
    }

    private static int outputCount(TileEntityFormulaicAssemblicator tile, Item item) {
        return tile.getInventorySlots(null).stream().filter(slot -> slot instanceof OutputInventorySlot).map(IInventorySlot::getStack)
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }
}
