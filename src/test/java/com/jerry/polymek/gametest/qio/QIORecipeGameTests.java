package com.jerry.polymek.gametest.qio;

import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.qio.QIOCraftingTarget;
import com.jerry.polymek.compat.qio.QIOIntegration;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import mekanism.common.inventory.PortableQIODashboardInventory;
import mekanism.common.content.qio.QIOCraftingWindow;
import mekanism.common.inventory.container.slot.HotBarSlot;
import mekanism.common.inventory.container.slot.MainInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.qio.TileEntityQIODashboard;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Exercises native, mixin-transformed QIO windows in a real server level instead of inspecting source strings. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class QIORecipeGameTests {
    private static final ResourceLocation APPLE = new ResourceLocation("polymek", "qio_conflict_a");
    private static final ResourceLocation CARROT = new ResourceLocation("polymek", "qio_conflict_b");
    private static final ResourceLocation MILK = new ResourceLocation("polymek", "qio_milk_b");

    private QIORecipeGameTests() {
    }

    private static TileEntityQIODashboard dashboard(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, MekanismBlocks.QIO_DASHBOARD.getBlock().defaultBlockState());
        return (TileEntityQIODashboard) helper.getBlockEntity(position);
    }

    private static QIOCraftingTarget target(QIOCraftingWindow window) {
        return (QIOCraftingTarget) window;
    }

    private static FakePlayer player(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "PolymekQIOTest"));
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void qioCraftKeepsPickerPresentationUntilLastIngredientIsConsumed(GameTestHelper helper) {
        QIOCraftingWindow window = dashboard(helper).getCraftingWindows()[0];
        QIOCraftingTarget target = target(window);
        window.getInputSlot(0).setStack(new ItemStack(Items.PAPER, 2));
        target.polymek$selectRecipe(CARROT);
        RecipeTargetKey key = new RecipeTargetKey(QIOIntegration.KIND, 0);
        RecipeSnapshot before = new RecipeSnapshot(21, key, target.polymek$inputStacks(), target.polymek$options(),
                Optional.ofNullable(target.polymek$selectedRecipe()), target.polymek$canSelect());
        helper.assertTrue(before.requiresChoice(), "The native QIO grid must start with a genuine selectable conflict");

        ItemStack first = window.performCraft(player(helper), window.getOutputSlot().getStack().copy(), 1);
        helper.assertTrue(first.is(Items.CARROT) && first.getCount() == 1 && window.getInputSlot(0).getCount() == 1,
                "One native QIO craft must produce the selected output while reducing the ingredient stack from two to one");
        helper.assertTrue(before.matchesPresentationContext(21, key, target.polymek$inputStacks())
                && !before.matchesContext(21, key, target.polymek$inputStacks()),
                "An occupied QIO stack decrement must retain presentation without accepting an obsolete-count reply");
        helper.assertTrue(target.polymek$options().stream().anyMatch(option -> option.id().equals(CARROT))
                && window.getOutputSlot().getStack().is(Items.CARROT),
                "The remaining material must still expose and natively produce the selected conflict recipe");

        ItemStack second = window.performCraft(player(helper), window.getOutputSlot().getStack().copy(), 1);
        helper.assertTrue(second.is(Items.CARROT) && second.getCount() == 1 && window.getInputSlot(0).isEmpty()
                && window.getOutputSlot().isEmpty(),
                "A second native QIO craft must consume the last ingredient and clear the native output");
        helper.assertTrue(!before.matchesPresentationContext(21, key, target.polymek$inputStacks()),
                "An exhausted QIO ingredient slot must immediately invalidate its previous picker presentation");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void inputSnapshotPreservesCompleteNativeGridOrder(GameTestHelper helper) {
        QIOCraftingWindow window = dashboard(helper).getCraftingWindows()[0];
        List<ItemStack> expected = new ArrayList<>(9);
        for (int index = 0; index < 9; index++) {
            ItemStack stack = index == 4 ? ItemStack.EMPTY : new ItemStack(Items.PAPER, index + 1);
            window.getInputSlot(index).setStack(stack);
            expected.add(stack.copy());
        }
        List<ItemStack> captured = target(window).polymek$inputStacks();
        helper.assertTrue(captured.size() == 9 && RecipeSnapshot.inputsMatch(expected, captured),
                "A QIO response must retain the complete row-major native grid, including empty slots and counts");
        captured.get(0).setCount(42);
        helper.assertTrue(window.getInputSlot(0).getCount() == 1,
                "A QIO input capture must not expose its mutable native inventory stacks");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void selectsRealOutputsAndKeepsAllWindowsIndependent(GameTestHelper helper) {
        TileEntityQIODashboard dashboard = dashboard(helper);
        QIOCraftingWindow[] windows = dashboard.getCraftingWindows();
        for (QIOCraftingWindow window : windows) {
            window.getInputSlot(0).setStack(new ItemStack(Items.PAPER, 4));
            helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(APPLE)), "Apple conflict recipe must match");
            helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(CARROT)), "Carrot conflict recipe must match");
        }
        target(windows[0]).polymek$selectRecipe(APPLE);
        target(windows[1]).polymek$selectRecipe(CARROT);
        target(windows[2]).polymek$selectRecipe(APPLE);
        helper.assertTrue(windows[0].getOutputSlot().getStack().is(Items.APPLE), "Window zero must display the chosen real output");
        helper.assertTrue(windows[1].getOutputSlot().getStack().is(Items.CARROT), "Window one must display its own chosen output");
        helper.assertTrue(windows[2].getOutputSlot().getStack().is(Items.APPLE), "Window two must remain independent");
        target(windows[0]).polymek$selectRecipe(CARROT);
        helper.assertTrue(APPLE.equals(target(windows[2]).polymek$selectedRecipe()), "Changing window zero must not alter window two");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void clearingInputsRetainsChoiceWithoutCandidatesAndReusesItOnRefill(GameTestHelper helper) {
        QIOCraftingWindow[] windows = dashboard(helper).getCraftingWindows();
        QIOCraftingWindow window = windows[0];
        QIOCraftingWindow neighbor = windows[1];
        window.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
        neighbor.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
        target(window).polymek$selectRecipe(CARROT);
        target(neighbor).polymek$selectRecipe(APPLE);
        helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(APPLE)), "The populated workbench must expose the apple conflict");
        helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(CARROT)), "The populated workbench must expose the carrot conflict");
        helper.assertTrue(window.getOutputSlot().getStack().is(Items.CARROT), "The selected conflict must resolve before clearing the workbench");

        for (int slot = 0; slot < 9; slot++) {
            window.getInputSlot(slot).setEmpty();
        }
        helper.assertTrue(target(window).polymek$options().isEmpty(), "An empty native workbench must have no recipe candidates");
        helper.assertTrue(window.getOutputSlot().isEmpty(), "Removing all materials must clear the native output");
        helper.assertTrue(CARROT.equals(target(window).polymek$selectedRecipe()), "Clearing inputs must retain the remembered conflict choice");
        helper.assertTrue(APPLE.equals(target(neighbor).polymek$selectedRecipe()), "Clearing one workbench must not change another workbench's choice");
        helper.assertTrue(neighbor.getOutputSlot().getStack().is(Items.APPLE), "The other populated workbench must retain its actual output");

        window.getInputSlot(8).setStack(new ItemStack(Items.PAPER));
        helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(APPLE)), "Refilling a different input slot must restore the apple candidate");
        helper.assertTrue(target(window).polymek$options().stream().anyMatch(option -> option.id().equals(CARROT)), "Refilling a different input slot must restore the carrot candidate");
        helper.assertTrue(CARROT.equals(target(window).polymek$selectedRecipe()), "Refilling must reuse the remembered recipe id");
        helper.assertTrue(window.getOutputSlot().getStack().is(Items.CARROT), "Refilling must restore the selected native output");
        ItemStack crafted = window.performCraft(player(helper), window.getOutputSlot().getStack().copy(), 1);
        helper.assertTrue(crafted.is(Items.CARROT) && crafted.getCount() == 1, "Native crafting after refill must produce the remembered conflict output");
        helper.assertTrue(window.getInputSlot(8).isEmpty(), "Native crafting must consume the refilled material");
        helper.assertTrue(neighbor.getOutputSlot().getStack().is(Items.APPLE), "Crafting after refill must not disturb the other workbench");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void retainsIndependentChoicesAcrossBlockSaveAndLoad(GameTestHelper helper) {
        TileEntityQIODashboard dashboard = dashboard(helper);
        for (int index = 0; index < 3; index++) {
            QIOCraftingWindow window = dashboard.getCraftingWindows()[index];
            window.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
            target(window).polymek$selectRecipe(index == 1 ? CARROT : APPLE);
        }
        CompoundTag saved = dashboard.saveWithoutMetadata();
        TileEntityQIODashboard restored = new TileEntityQIODashboard(dashboard.getBlockPos(), dashboard.getBlockState());
        restored.setLevel(helper.getLevel());
        restored.load(saved);
        for (int index = 0; index < 3; index++) {
            QIOCraftingWindow window = restored.getCraftingWindows()[index];
            window.invalidateRecipe();
            helper.assertTrue((index == 1 ? CARROT : APPLE).equals(target(window).polymek$selectedRecipe()), "Block save must retain each workbench choice");
            helper.assertTrue(window.getOutputSlot().getStack().is(index == 1 ? Items.CARROT : Items.APPLE), "Loaded window must resolve the saved recipe");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void blockLootAndPlacementRetainTheSelectedRecipes(GameTestHelper helper) {
        TileEntityQIODashboard dashboard = dashboard(helper);
        QIOCraftingWindow[] windows = dashboard.getCraftingWindows();
        for (int index = 0; index < windows.length; index++) {
            windows[index].getInputSlot(0).setStack(new ItemStack(Items.PAPER));
            target(windows[index]).polymek$selectRecipe(index == 1 ? CARROT : APPLE);
        }
        ItemStack dropped = Block.getDrops(dashboard.getBlockState(), helper.getLevel(), dashboard.getBlockPos(), dashboard)
                .stream().filter(stack -> stack.is(MekanismBlocks.QIO_DASHBOARD.asItem())).findFirst().orElseThrow();
        BlockPos destination = new BlockPos(3, 1, 1);
        helper.setBlock(destination, dashboard.getBlockState());
        TileEntityQIODashboard placed = (TileEntityQIODashboard) helper.getBlockEntity(destination);
        var state = placed.getBlockState();
        state.getBlock().setPlacedBy(helper.getLevel(), placed.getBlockPos(), state, null, dropped);
        helper.runAfterDelay(2, () -> {
            for (int index = 0; index < windows.length; index++) {
                QIOCraftingWindow loaded = placed.getCraftingWindows()[index];
                helper.assertTrue((index == 1 ? CARROT : APPLE).equals(target(loaded).polymek$selectedRecipe()),
                        "Placing a dropped dashboard must restore each window's remembered recipe");
                helper.assertTrue(loaded.getOutputSlot().getStack().is(index == 1 ? Items.CARROT : Items.APPLE),
                        "The placed workbench must resolve its saved materials and selected output");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void retainsPortableChoicesAcrossInventoryRecreation(GameTestHelper helper) {
        ItemStack stack = new ItemStack(MekanismItems.PORTABLE_QIO_DASHBOARD.get());
        PortableQIODashboardInventory inventory = new PortableQIODashboardInventory(stack, player(helper).getInventory());
        for (int index = 0; index < 3; index++) {
            QIOCraftingWindow window = inventory.getCraftingWindows()[index];
            window.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
            target(window).polymek$selectRecipe(index == 2 ? CARROT : APPLE);
        }
        PortableQIODashboardInventory restored = new PortableQIODashboardInventory(stack.copy(), player(helper).getInventory());
        for (int index = 0; index < 3; index++) {
            QIOCraftingWindow window = restored.getCraftingWindows()[index];
            helper.assertTrue((index == 2 ? CARROT : APPLE).equals(target(window).polymek$selectedRecipe()), "Portable item must retain each window choice");
            helper.assertTrue(window.getOutputSlot().getStack().is(index == 2 ? Items.CARROT : Items.APPLE), "Recreated portable inventory must resolve its saved output");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void editingMaterialsReleasesChoiceButMissingRecipeDoesNotFallback(GameTestHelper helper) {
        QIOCraftingWindow window = dashboard(helper).getCraftingWindows()[0];
        window.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
        target(window).polymek$selectRecipe(CARROT);
        window.getInputSlot(0).setStack(new ItemStack(Items.OAK_LOG));
        helper.assertTrue(target(window).polymek$selectedRecipe() == null, "A user material edit must release a no-longer-matching choice");
        helper.assertTrue(window.getOutputSlot().getStack().is(Items.OAK_PLANKS), "The next unrelated recipe must remain usable without a selector");
        window.getInputSlot(0).setStack(new ItemStack(Items.PAPER));
        ResourceLocation missing = new ResourceLocation("polymek", "missing_qio_recipe");
        target(window).polymek$restoreRecipe(missing);
        window.invalidateRecipe();
        helper.assertTrue(window.getOutputSlot().isEmpty(), "A removed locked recipe must not silently craft the first conflict");
        helper.assertTrue(missing.equals(target(window).polymek$selectedRecipe()), "An invalid locked id must remain available for the UI to diagnose");
        target(window).polymek$selectRecipe(CARROT);
        helper.assertTrue(window.getOutputSlot().getStack().is(Items.CARROT), "An explicit re-selection must recover an invalid recipe");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void nativeShiftCraftKeepsChosenOutputAndDoesNotMixRecipes(GameTestHelper helper) {
        QIOCraftingWindow window = dashboard(helper).getCraftingWindows()[0];
        window.getInputSlot(0).setStack(new ItemStack(Items.PAPER, 4));
        target(window).polymek$selectRecipe(CARROT);
        SimpleContainer destination = new SimpleContainer(36);
        List<HotBarSlot> hotbar = new ArrayList<>();
        List<MainInventorySlot> main = new ArrayList<>();
        for (int index = 0; index < 9; index++) {
            hotbar.add(new HotBarSlot(destination, index, 0, 0));
        }
        for (int index = 9; index < 36; index++) {
            main.add(new MainInventorySlot(destination, index, 0, 0));
        }
        window.performCraft(player(helper), hotbar, main);
        helper.assertTrue(destination.countItem(Items.CARROT) == 4, "Native shift craft must consume four inputs into the chosen output");
        helper.assertTrue(destination.countItem(Items.APPLE) == 0, "Native shift craft must not cross into the other conflict recipe");
        helper.assertTrue(window.getInputSlot(0).isEmpty(), "Native shift craft must consume the available input");
        helper.assertTrue(CARROT.equals(target(window).polymek$selectedRecipe()), "Crafting depletion must not erase the saved choice");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void nativeCraftKeepsSelectedRecipeRemainders(GameTestHelper helper) {
        QIOCraftingWindow window = dashboard(helper).getCraftingWindows()[0];
        window.getInputSlot(0).setStack(new ItemStack(Items.MILK_BUCKET));
        target(window).polymek$selectRecipe(MILK);
        FakePlayer player = player(helper);
        ItemStack result = window.performCraft(player, window.getOutputSlot().getStack().copy(), 1);
        helper.assertTrue(result.is(Items.CARROT), "Native craft must use the selected milk conflict output");
        int buckets = player.getInventory().countItem(Items.BUCKET);
        for (int index = 0; index < 9; index++) {
            ItemStack stack = window.getInputSlot(index).getStack();
            if (stack.is(Items.BUCKET)) {
                buckets += stack.getCount();
            }
        }
        helper.assertTrue(buckets == 1, "Native remaining-item handling must return exactly one bucket");
        helper.assertTrue(MILK.equals(target(window).polymek$selectedRecipe()), "Container remainders must not replace the selected recipe");
        helper.succeed();
    }
}
