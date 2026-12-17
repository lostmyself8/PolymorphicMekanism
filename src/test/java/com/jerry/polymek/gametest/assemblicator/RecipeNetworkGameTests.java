package com.jerry.polymek.gametest.assemblicator;

import com.jerry.polymek.common.network.RecipeNetwork;
import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.network.RecipeSelectPayload;
import com.jerry.polymek.common.recipe.RecipeTarget;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.assemblicator.AssemblicatorIntegration;
import com.jerry.polymek.compat.assemblicator.FormulaRecipeSelection;
import com.jerry.polymek.compat.qio.QIOIntegration;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import mekanism.common.inventory.container.tile.FormulaicAssemblicatorContainer;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Calls the real network validation path against an actual authorized Mekanism menu. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class RecipeNetworkGameTests {

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void encodedFormulaKeepsPresentationAcrossGridChangesOnly(GameTestHelper helper) {
        RecipeTargetKey key = new RecipeTargetKey(AssemblicatorIntegration.KIND, 0);
        NonNullList<ItemStack> template = NonNullList.withSize(9, ItemStack.EMPTY);
        template.set(0, new ItemStack(Items.PAPER));
        ItemStack formula = MekanismItems.CRAFTING_FORMULA.getItemStack();
        MekanismItems.CRAFTING_FORMULA.get().setInventory(formula, template);
        NonNullList<ItemStack> inputs = NonNullList.withSize(10, ItemStack.EMPTY);
        inputs.set(0, formula);
        RecipeSnapshot empty = new RecipeSnapshot(17, key, inputs, List.of(), Optional.empty(), true);
        inputs.set(1, new ItemStack(Items.DIRT));
        helper.assertTrue(empty.matchesPresentationContext(17, key, inputs) && !empty.matchesContext(17, key, inputs),
                "An encoded template survives loading the grid, but the old empty-grid reply must be rejected");
        RecipeSnapshot loaded = new RecipeSnapshot(17, key, inputs, List.of(), Optional.empty(), true);
        inputs.set(1, ItemStack.EMPTY);
        helper.assertTrue(loaded.matchesPresentationContext(17, key, inputs) && !loaded.matchesContext(17, key, inputs),
                "Clearing the grid preserves the template picker without accepting a late loaded-grid reply");
        helper.assertTrue(!loaded.matchesPresentationContext(18, key, inputs)
                        && !loaded.matchesPresentationContext(17, new RecipeTargetKey(key.kind(), 1), inputs)
                        && !loaded.matchesPresentationContext(17, key, inputs.subList(0, 9)),
                "The same card cannot transfer its picker to another menu, target, or slot layout");

        ItemStack reselected = formula.copy();
        FormulaRecipeSelection.set(reselected, new ResourceLocation("polymek", "formula_paper_second"));
        inputs.set(0, reselected);
        helper.assertTrue(!empty.matchesPresentationContext(17, key, inputs),
                "Changing only the recipe stored on a card must discard the previous selection");
        template.set(0, new ItemStack(Items.DIRT));
        MekanismItems.CRAFTING_FORMULA.get().setInventory(formula, template);
        inputs.set(0, formula);
        helper.assertTrue(!empty.matchesPresentationContext(17, key, inputs),
                "A different encoded template must discard the previous picker");

        RecipeTargetKey qio = new RecipeTargetKey(QIOIntegration.KIND, 0);
        NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
        grid.set(0, formula);
        RecipeSnapshot workbench = new RecipeSnapshot(17, qio, grid, List.of(), Optional.empty(), true);
        grid.set(1, new ItemStack(Items.DIRT));
        helper.assertTrue(!workbench.matchesPresentationContext(17, qio, grid),
                "An encoded formula used as a crafting ingredient must never mask changes to other ingredients");

        for (ItemStack blank : List.of(ItemStack.EMPTY, MekanismItems.CRAFTING_FORMULA.getItemStack())) {
            inputs.set(0, blank);
            inputs.set(1, new ItemStack(Items.DIRT));
            helper.assertTrue(!loaded.matchesPresentationContext(17, key, inputs),
                    "Removing or clearing a card must immediately release its picker");
            RecipeSnapshot manual = new RecipeSnapshot(17, key, inputs, List.of(), Optional.empty(), true);
            inputs.set(1, ItemStack.EMPTY);
            helper.assertTrue(!manual.matchesPresentationContext(17, key, inputs),
                    "Without an encoded card the actual grid must determine picker visibility");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void machineInputSnapshotMatchesNativeClientSlotOrder(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, MekanismBlocks.FORMULAIC_ASSEMBLICATOR.getBlock());
        TileEntityFormulaicAssemblicator tile = (TileEntityFormulaicAssemblicator) helper.getBlockEntity(position);
        var player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "polymek-input-order"));
        var menu = new FormulaicAssemblicatorContainer(19, player.getInventory(), tile);
        try {
            var visibleInputs = menu.slots.stream()
                    .filter(slot -> slot.x == 6 && slot.y == 26 || slot.x >= 26 && slot.x <= 62 && slot.y >= 17 && slot.y <= 53)
                    .toList();
            helper.assertTrue(visibleInputs.size() == 10, "The real menu must expose the formula followed by its complete nine-slot crafting grid");
            visibleInputs.get(0).set(MekanismItems.CRAFTING_FORMULA.getItemStack());
            for (int index = 1; index < visibleInputs.size(); index++) {
                if (index != 4) {
                    visibleInputs.get(index).set(new ItemStack(Items.PAPER, index));
                }
            }
            List<ItemStack> expected = visibleInputs.stream().map(slot -> slot.getItem().copy()).toList();
            List<ItemStack> captured = ((RecipeTarget) tile).polymek$inputStacks();
            helper.assertTrue(RecipeSnapshot.inputsMatch(expected, captured),
                    "The server input identity must match the client's native menu order including the formula and empty grid slots");
            captured.get(1).setCount(42);
            helper.assertTrue(visibleInputs.get(1).getItem().getCount() == 1,
                    "Capturing machine inputs must not expose its mutable native inventory stacks");
        } finally {
            menu.removed(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void forgedMenuTargetAndRecipeAreRejected(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, MekanismBlocks.FORMULAIC_ASSEMBLICATOR.getBlock());
        TileEntityFormulaicAssemblicator tile = (TileEntityFormulaicAssemblicator) helper.getBlockEntity(position);
        var player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "polymek-network-test"));
        player.setPos(helper.absolutePos(position).getCenter());
        var menu = new FormulaicAssemblicatorContainer(17, player.getInventory(), tile);
        player.containerMenu = menu;
        tile.getInventorySlots(null).stream().filter(slot -> {
            var containerSlot = slot.createContainerSlot();
            return containerSlot != null && containerSlot.x == 26 && containerSlot.y == 17;
        }).findFirst().orElseThrow().setStack(new ItemStack(Items.PAPER));
        RecipeTarget target = (RecipeTarget) tile;
        ResourceLocation selected = new ResourceLocation("polymek", "formula_paper_second");
        RecipeTargetKey key = new RecipeTargetKey(AssemblicatorIntegration.KIND, 0);
        helper.assertTrue(!RecipeNetwork.select(player, new RecipeSelectPayload(18, key, selected)), "Forged menu id is rejected");
        helper.assertTrue(!RecipeNetwork.select(player, new RecipeSelectPayload(17, new RecipeTargetKey(key.kind(), 1), selected)), "Forged target index is rejected");
        helper.assertTrue(!RecipeNetwork.select(player, new RecipeSelectPayload(17, key, new ResourceLocation("minecraft:diamond_block"))), "An existing unrelated recipe cannot be selected");
        helper.assertTrue(RecipeNetwork.select(player, new RecipeSelectPayload(17, key, selected)), "Matching authorized selection succeeds");
        helper.assertTrue(selected.equals(target.polymek$selectedRecipe()), "Accepted network selection updates the real machine");
        player.setPos(helper.absolutePos(position).getCenter().add(100, 0, 0));
        helper.assertTrue(!RecipeNetwork.select(player, new RecipeSelectPayload(17, key, selected)), "Out-of-range native machine access is rejected");
        player.containerMenu = player.inventoryMenu;
        menu.removed(player);
        helper.succeed();
    }
}
