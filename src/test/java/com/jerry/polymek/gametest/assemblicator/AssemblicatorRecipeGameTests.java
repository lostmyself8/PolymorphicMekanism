package com.jerry.polymek.gametest.assemblicator;

import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.compat.assemblicator.FormulaRecipeSelection;
import com.jerry.polymek.compat.assemblicator.ClearFormulaRecipe;
import com.jerry.polymek.common.recipe.RecipeTarget;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.assemblicator.AssemblicatorIntegration;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.text.EnumColor;
import mekanism.api.math.FloatingLong;
import mekanism.common.util.MekanismUtils;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Exercises real Mekanism machines and Mixin-transformed methods in an actual server recipe environment. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class AssemblicatorRecipeGameTests {
    private static final ResourceLocation DIAMOND = new ResourceLocation("polymek", "dev_conflict_diamond");
    private static final ResourceLocation PAPER_SECOND = new ResourceLocation("polymek", "formula_paper_second");
    private static final ResourceLocation BUCKET_SECOND = new ResourceLocation("polymek", "formula_bucket_second");

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void assemblicatorCraftKeepsPickerPresentationUntilLastIngredientIsConsumed(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        IInventorySlot input = slot(tile, 26, 17);
        input.setStack(new ItemStack(Items.PAPER, 2));
        RecipeTarget target = (RecipeTarget) tile;
        target.polymek$selectRecipe(PAPER_SECOND);
        RecipeTargetKey key = new RecipeTargetKey(AssemblicatorIntegration.KIND, 0);
        RecipeSnapshot before = new RecipeSnapshot(19, key, target.polymek$inputStacks(), target.polymek$options(),
                Optional.ofNullable(target.polymek$selectedRecipe()), target.polymek$canSelect());
        helper.assertTrue(before.requiresChoice(), "The populated native machine must start with a genuine selectable conflict");

        helper.assertTrue(tile.craftSingle() && input.getCount() == 1 && outputCount(tile, Items.CARROT) == 1,
                "One real native craft must consume one of two ingredients and produce the selected output");
        helper.assertTrue(before.matchesPresentationContext(19, key, target.polymek$inputStacks())
                && !before.matchesContext(19, key, target.polymek$inputStacks()),
                "Native ingredient consumption must preserve the picker while requiring an exact fresh response");
        helper.assertTrue(target.polymek$options().stream().anyMatch(option -> option.id().equals(PAPER_SECOND))
                && PAPER_SECOND.equals(target.polymek$selectedRecipe()),
                "The reused presentation must still describe a real selected recipe for the remaining material");

        helper.assertTrue(tile.craftSingle() && input.isEmpty() && outputCount(tile, Items.CARROT) == 2,
                "The second native craft must consume the last ingredient and produce exactly one further output");
        helper.assertTrue(!before.matchesPresentationContext(19, key, target.polymek$inputStacks()),
                "Exhausting the native input slot must immediately invalidate the old picker presentation");
        helper.assertTrue(target.polymek$selectedRecipe() == null && !tile.hasRecipe() && !tile.craftSingle(),
                "An exhausted grid neither advertises nor crafts the remembered choice");
        input.setStack(new ItemStack(Items.PAPER, 4));
        helper.assertTrue(PAPER_SECOND.equals(target.polymek$selectedRecipe()) && tile.craftSingle()
                && input.getCount() == 3 && outputCount(tile, Items.CARROT) == 3,
                "Replenishing an exhausted slot restores the exact selection at a different stack size");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void dirtChoiceSurvivesPickingUpAndReplacingTheStack(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        IInventorySlot input = slot(tile, 26, 17);
        input.setStack(new ItemStack(Items.DIRT, 5));
        RecipeTarget target = (RecipeTarget) tile;
        target.polymek$selectRecipe(DIAMOND);
        helper.assertTrue(tile.craftSingle() && tile.craftSingle() && outputCount(tile, Items.DIAMOND) == 2,
                "Repeated native crafts start with the selected diamond output");
        ItemStack held = input.getStack().copy();
        input.setStack(ItemStack.EMPTY);
        helper.assertTrue(target.polymek$selectedRecipe() == null && target.polymek$options().isEmpty()
                && !tile.hasRecipe() && !tile.craftSingle(), "Picking up the entire stack clears the active recipe");
        helper.runAfterDelay(2, () -> {
            input.setStack(held);
            helper.assertTrue(DIAMOND.equals(target.polymek$selectedRecipe()) && tile.craftSingle(),
                    "Replacing the picked-up dirt restores the chosen recipe without a second click");
            helper.assertTrue(input.getCount() == 2 && outputCount(tile, Items.DIAMOND) == 3 && outputCount(tile, Items.EMERALD) == 0,
                    "Only one more dirt is consumed and the output stays diamond");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void multiSlotChoiceSurvivesPartialRefillAndReload(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        IInventorySlot top = slot(tile, 26, 17);
        IInventorySlot bottom = slot(tile, 26, 35);
        top.setStack(new ItemStack(Items.OAK_PLANKS));
        bottom.setStack(new ItemStack(Items.OAK_PLANKS, 2));
        RecipeTarget target = (RecipeTarget) tile;
        var choice = target.polymek$options().stream().filter(option -> !option.id().equals(target.polymek$selectedRecipe()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Expected two recipes for vertically stacked oak planks"));
        target.polymek$selectRecipe(choice.id());
        helper.assertTrue(tile.craftSingle() && top.isEmpty() && bottom.getCount() == 1,
                "Consuming an uneven pair leaves a partial grid");
        helper.assertTrue(!choice.id().equals(target.polymek$selectedRecipe()) && target.polymek$options().stream()
                .anyMatch(option -> option.output().is(Items.OAK_BUTTON)), "The remaining plank has its own native recipe");
        bottom.setStack(ItemStack.EMPTY);
        var restored = machine(helper, new BlockPos(3, 1, 1));
        restored.load(tile.saveWithFullMetadata());
        RecipeTarget reloaded = (RecipeTarget) restored;
        helper.assertTrue(reloaded.polymek$selectedRecipe() == null && !restored.craftSingle(),
                "Saving an empty machine keeps its remembered choice inactive");
        slot(restored, 26, 17).setStack(new ItemStack(Items.OAK_PLANKS, 3));
        helper.assertTrue(!choice.id().equals(reloaded.polymek$selectedRecipe()), "One replenished slot does not activate a two-slot choice");
        slot(restored, 26, 35).setStack(new ItemStack(Items.OAK_PLANKS));
        helper.assertTrue(choice.id().equals(reloaded.polymek$selectedRecipe()) && restored.craftSingle()
                && outputCount(restored, choice.output().getItem()) == 2 * choice.output().getCount(),
                "Finishing the refill restores the selected output across a save and load");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void missingManualChoiceStillBlocksConflictsAfterRefill(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        IInventorySlot input = slot(tile, 26, 17);
        input.setStack(new ItemStack(Items.DIRT, 2));
        ((RecipeTarget) tile).polymek$selectRecipe(DIAMOND);
        input.setStack(ItemStack.EMPTY);
        IInventorySlot moved = slot(tile, 44, 35);
        moved.setStack(new ItemStack(Items.DIRT, 2));
        helper.assertTrue(DIAMOND.equals(((RecipeTarget) tile).polymek$selectedRecipe()),
                "A matching shapeless recipe follows the material to a different slot");
        moved.setStack(ItemStack.EMPTY);
        var saved = tile.saveWithFullMetadata();
        ResourceLocation removed = new ResourceLocation("polymek", "removed_manual_recipe");
        saved.putString("polymek:selected_recipe", removed.toString());
        var restored = machine(helper, new BlockPos(3, 1, 1));
        restored.load(saved);
        RecipeTarget target = (RecipeTarget) restored;
        IInventorySlot refill = slot(restored, 44, 35);
        refill.setStack(new ItemStack(Items.DIRT, 4));
        helper.assertTrue(removed.equals(target.polymek$selectedRecipe()) && !restored.hasRecipe()
                && !restored.craftSingle() && refill.getCount() == 4,
                "A missing choice on the same material blocks competing outputs even after a count change");
        target.polymek$selectRecipe(DIAMOND);
        helper.assertTrue(restored.craftSingle() && outputCount(restored, Items.DIAMOND) == 1,
                "Explicit reselection repairs the missing choice");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void editingAnEncodedFormulaPreservesTheIndependentManualChoice(GameTestHelper helper) {
        ItemStack encoded = encodedFormula(helper);
        var tile = machine(helper, new BlockPos(3, 1, 1));
        IInventorySlot input = slot(tile, 26, 17);
        input.setStack(new ItemStack(Items.DIRT));
        RecipeTarget target = (RecipeTarget) tile;
        target.polymek$selectRecipe(DIAMOND);
        input.setStack(ItemStack.EMPTY);
        tile.getFormulaSlot().setStack(encoded);
        ResourceLocation apple = new ResourceLocation("polymek", "formula_paper_first");
        target.polymek$selectRecipe(apple);
        input.setStack(new ItemStack(Items.PAPER));
        helper.assertTrue(apple.equals(target.polymek$selectedRecipe()) && tile.craftSingle() && outputCount(tile, Items.APPLE) == 1,
                "An installed formula uses its own edited recipe");
        tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        input.setStack(new ItemStack(Items.DIRT));
        tile.encodeFormula();
        helper.assertTrue(DIAMOND.equals(FormulaRecipeSelection.get(tile.getFormulaSlot().getStack()))
                && tile.craftSingle() && outputCount(tile, Items.DIAMOND) == 1,
                "A blank formula encodes the restored manual choice independently of the edited formula");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void manualConflictUsesSelectedRecipe(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.PAPER, 3));
        RecipeTarget target = (RecipeTarget) tile;
        helper.assertTrue(target.polymek$options().stream().anyMatch(option -> option.id().equals(PAPER_SECOND)), "Conflicting recipe is enumerable");
        target.polymek$selectRecipe(PAPER_SECOND);
        helper.assertTrue(tile.craftSingle(), "The native manual craft succeeds");
        helper.assertTrue(outputCount(tile, Items.CARROT) == 1 && outputCount(tile, Items.APPLE) == 0, "The chosen conflict produces the actual carrot");
        helper.assertTrue(slot(tile, 26, 17).getCount() == 2, "Native ingredient consumption remains exact");
        helper.assertTrue(PAPER_SECOND.equals(target.polymek$selectedRecipe()), "A conflict selection stays locked while its recipe still matches");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void changingInputClearsStaleManualChoice(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        IInventorySlot input = slot(tile, 26, 17);
        input.setStack(new ItemStack(Items.DIRT));
        tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        RecipeTarget target = (RecipeTarget) tile;
        target.polymek$selectRecipe(DIAMOND);

        input.setStack(new ItemStack(Items.OAK_LOG));
        helper.runAfterDelay(1, () -> {
            var options = target.polymek$options();
            helper.assertTrue(options.size() == 1 && options.get(0).output().is(Items.OAK_PLANKS), "The changed input has only the native oak-plank recipe");
            ResourceLocation planks = options.get(0).id();
            helper.assertTrue(planks.equals(target.polymek$selectedRecipe()), "The unique native recipe is selected before any craft or picker click");
            helper.assertTrue(!DIAMOND.equals(target.polymek$selectedRecipe()), "The stale conflict selection is cleared after the input changes");
            tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
            tile.encodeFormula();
            helper.assertTrue(planks.equals(FormulaRecipeSelection.get(tile.getFormulaSlot().getStack())),
                    "The unique recipe can be encoded without another manual selection");
            helper.assertTrue(tile.craftSingle(), "Changing to a unique recipe does not require another manual selection");
            helper.assertTrue(input.isEmpty() && outputCount(tile, Items.OAK_PLANKS) == 4,
                    "The native oak-log recipe consumes the log and produces four planks");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void encodedFormulaMovesAndClearsSelection(GameTestHelper helper) {
        var first = machine(helper, new BlockPos(1, 1, 1));
        slot(first, 26, 17).setStack(new ItemStack(Items.PAPER));
        first.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        ((RecipeTarget) first).polymek$selectRecipe(PAPER_SECOND);
        first.encodeFormula();
        ItemStack encoded = first.getFormulaSlot().getStack().copy();
        helper.assertTrue(PAPER_SECOND.equals(FormulaRecipeSelection.get(encoded)), "The formula item records exact recipe identity");
        var second = machine(helper, new BlockPos(3, 1, 1));
        second.getFormulaSlot().setStack(encoded);
        slot(second, 26, 17).setStack(new ItemStack(Items.PAPER));
        helper.assertTrue(second.craftSingle() && outputCount(second, Items.CARROT) == 1, "A different machine consumes the formula's selected recipe");
        var player = helper.makeMockPlayer();
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, encoded.copy());
        player.getItemInHand(InteractionHand.MAIN_HAND).use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ItemStack cleared = player.getItemInHand(InteractionHand.MAIN_HAND);
        helper.assertTrue(FormulaRecipeSelection.get(cleared) == null
                && !MekanismItems.CRAFTING_FORMULA.get().hasInventory(cleared), "Native clearing removes both formula and recipe choice");
        helper.assertTrue(!cleared.hasTag(), "Shift clearing restores a stackable blank formula");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void blankFormulaHasNoClearRecipeOrSelectionTooltip(GameTestHelper helper) {
        ItemStack blank = MekanismItems.CRAFTING_FORMULA.getItemStack();
        helper.assertTrue(FormulaRecipeSelection.get(blank) == null && !blank.hasTag(),
                "A new formula has no stored selection or configuration tags");
        CraftingContainer input = gridWith(blank);
        helper.assertTrue(helper.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel()).isEmpty(),
                "A default blank formula does not offer an unnecessary clear-configuration recipe");
        helper.assertTrue(blank.getTooltipLines(null, TooltipFlag.NORMAL).stream()
                .noneMatch(line -> line.getContents() instanceof TranslatableContents contents
                        && (contents.getKey().equals("recipe.polymek.encoded") || contents.getKey().equals("recipe.polymek.source"))),
                "An empty recipe selection adds no Polymek recipe tooltip");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void workbenchClearRecipeResetsFormulaAndSelectionBeforeTakingOutput(GameTestHelper helper) {
        ItemStack encoded = encodedFormula(helper);
        ItemStack original = encoded.copy();
        CraftingContainer input = gridWith(encoded);
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow(() -> new IllegalStateException("The encoded formula has no clear-configuration recipe"));
        helper.assertTrue(recipe.getId().equals(new ResourceLocation("polymek", "clear_formula"))
                && recipe instanceof ClearFormulaRecipe, "RecipeManager resolves the formula clearing recipe");
        ItemStack output = recipe.assemble(input, helper.getLevel().registryAccess());
        assertBlankFormula(helper, output);
        helper.assertTrue(ItemStack.matches(encoded, original), "Native recipe assembly never mutates the encoded input");
        helper.assertTrue(!recipe.matches(gridWith(output), helper.getLevel()),
                "A cleared formula cannot be repeatedly cleared");

        ItemStack orphaned = MekanismItems.CRAFTING_FORMULA.getItemStack();
        FormulaRecipeSelection.set(orphaned, PAPER_SECOND);
        CraftingContainer orphanedInput = gridWith(orphaned);
        helper.assertTrue(recipe.matches(orphanedInput, helper.getLevel()),
                "A remaining custom selection alone is clearable through Mekanism's stored recipe ID");
        assertBlankFormula(helper, recipe.assemble(orphanedInput, helper.getLevel().registryAccess()));
        helper.assertTrue(PAPER_SECOND.equals(FormulaRecipeSelection.get(orphaned)),
                "Clearing an orphaned selection also leaves its recipe input unchanged");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void workbenchClickAndShiftCraftProduceDefaultBlankFormulas(GameTestHelper helper) {
        ItemStack encoded = encodedFormula(helper);
        craftClearedFormulaInWorkbench(helper, encoded.copy(), false);
        craftClearedFormulaInWorkbench(helper, encoded.copy(), true);
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void encodedEmeraldFormulaTooltipUsesSerializableRecipeId(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.DIRT));
        tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        ResourceLocation emerald = new ResourceLocation("polymek", "dev_conflict_emerald");
        ((RecipeTarget) tile).polymek$selectRecipe(emerald);
        tile.encodeFormula();
        ItemStack encoded = tile.getFormulaSlot().getStack().copy();
        helper.assertTrue(emerald.equals(FormulaRecipeSelection.get(encoded)), "The native encoded formula keeps the emerald recipe identity");

        List<Component> tooltip = encoded.getTooltipLines(null, TooltipFlag.NORMAL);
        Component selectedLine = tooltip.stream().filter(line -> line.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals("recipe.polymek.encoded")).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing selected recipe tooltip on the encoded formula"));
        TranslatableContents contents = (TranslatableContents) selectedLine.getContents();
        Object recipeArgument = contents.getArgs().length == 1 ? contents.getArgs()[0] : null;
        helper.assertTrue(recipeArgument instanceof String recipeId && emerald.toString().equals(recipeId),
              "The actual formula tooltip carries the complete recipe id as a string argument");
        helper.assertTrue(EnumColor.GRAY.getColor().equals(selectedLine.getStyle().getColor()), "The complete selected-recipe tooltip line uses Mekanism gray formatting");

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeComponent(selectedLine);
            Component decoded = buffer.readComponent();
            helper.assertTrue(decoded.equals(selectedLine) && !buffer.isReadable(), "The real selected-recipe tooltip component survives network serialization unchanged");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 140)
    public static void automaticCraftingKeepsEncodedChoice(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.PAPER));
        slot(tile, 8, 98).setStack(new ItemStack(Items.PAPER, 4));
        tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        ((RecipeTarget) tile).polymek$selectRecipe(PAPER_SECOND);
        tile.encodeFormula();
        tile.getEnergyContainer().setEnergy(FloatingLong.create(1_000_000));
        tile.nextMode();
        helper.assertTrue(!((RecipeTarget) tile).polymek$canSelect(), "Automatic mode locks recipe changes");
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(outputCount(tile, Items.CARROT) >= 2, "Native automatic ticks craft the chosen recipe repeatedly");
            helper.assertTrue(outputCount(tile, Items.APPLE) == 0, "Automatic crafting never changes to the conflicting output");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void missingEncodedRecipeStopsAndCanBeReselected(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.PAPER));
        ItemStack formula = MekanismItems.CRAFTING_FORMULA.getItemStack();
        NonNullList<ItemStack> input = NonNullList.withSize(9, ItemStack.EMPTY);
        input.set(0, new ItemStack(Items.PAPER));
        MekanismItems.CRAFTING_FORMULA.get().setInventory(formula, input);
        ResourceLocation removed = new ResourceLocation("polymek", "removed_formula_recipe");
        FormulaRecipeSelection.set(formula, removed);
        tile.getFormulaSlot().setStack(formula);
        helper.assertTrue(!tile.craftSingle(), "A missing encoded recipe never falls through to a conflicting recipe");
        helper.assertTrue(slot(tile, 26, 17).getCount() == 1 && outputCount(tile, Items.APPLE) == 0, "Invalid selection consumes no ingredients");
        RecipeTarget target = (RecipeTarget) tile;
        helper.assertTrue(removed.equals(target.polymek$selectedRecipe()), "The missing identity remains visible for recovery");
        target.polymek$selectRecipe(PAPER_SECOND);
        helper.assertTrue(tile.craftSingle() && outputCount(tile, Items.CARROT) == 1, "An explicit matching selection repairs the formula");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void selectedRecipeKeepsNativeRemainders(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.WATER_BUCKET));
        ((RecipeTarget) tile).polymek$selectRecipe(BUCKET_SECOND);
        helper.assertTrue(tile.craftSingle(), "The bucket conflict crafts successfully");
        helper.assertTrue(outputCount(tile, Items.EMERALD) == 1 && outputCount(tile, Items.DIAMOND) == 0, "The selected output is used");
        helper.assertTrue(outputCount(tile, Items.BUCKET) == 1, "Native recipe remainder handling preserves the empty bucket");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void unencodedChoiceSurvivesNbt(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.PAPER));
        ((RecipeTarget) tile).polymek$selectRecipe(PAPER_SECOND);
        var nbt = tile.saveWithFullMetadata();
        var restored = machine(helper, new BlockPos(3, 1, 1));
        restored.load(nbt);
        helper.assertTrue(PAPER_SECOND.equals(((RecipeTarget) restored).polymek$selectedRecipe()), "The machine's independent selection survives NBT");
        helper.assertTrue(restored.craftSingle() && outputCount(restored, Items.CARROT) == 1, "Reloaded machine uses the stored choice for actual crafting");
        helper.succeed();
    }

    private static CraftingContainer gridWith(ItemStack stack) {
        CraftingContainer grid = MekanismUtils.getDummyCraftingInv();
        grid.setItem(0, stack);
        return grid;
    }

    private static ItemStack encodedFormula(GameTestHelper helper) {
        var tile = machine(helper, new BlockPos(1, 1, 1));
        slot(tile, 26, 17).setStack(new ItemStack(Items.PAPER));
        tile.getFormulaSlot().setStack(MekanismItems.CRAFTING_FORMULA.getItemStack());
        ((RecipeTarget) tile).polymek$selectRecipe(PAPER_SECOND);
        tile.encodeFormula();
        return tile.getFormulaSlot().getStack().copy();
    }

    private static void assertBlankFormula(GameTestHelper helper, ItemStack stack) {
        helper.assertTrue(stack.is(MekanismItems.CRAFTING_FORMULA.get()) && stack.getCount() == 1,
                "Clearing produces exactly one crafting formula");
        helper.assertTrue(!MekanismItems.CRAFTING_FORMULA.get().hasInventory(stack)
                && FormulaRecipeSelection.get(stack) == null,
                "The cleared output resets both native formula data and exact recipe selection");
        helper.assertTrue(!stack.hasTag() && ItemStack.isSameItemSameTags(stack, MekanismItems.CRAFTING_FORMULA.getItemStack()),
                "The cleared output matches the item's default stack without residual NBT");
    }

    private static void craftClearedFormulaInWorkbench(GameTestHelper helper, ItemStack encoded, boolean shift) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "polymek-formula"));
        BlockPos position = new BlockPos(3, 1, 1);
        helper.setBlock(position, Blocks.CRAFTING_TABLE);
        CraftingMenu menu = new CraftingMenu(31, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(position)));
        player.containerMenu = menu;
        try {
            menu.getSlot(1).set(encoded);
            menu.slotsChanged(menu.getSlot(1).container);
            assertBlankFormula(helper, menu.getSlot(0).getItem());
            helper.assertTrue(PAPER_SECOND.equals(FormulaRecipeSelection.get(menu.getSlot(1).getItem())),
                    "The workbench preview keeps the input's original encoded recipe");
            menu.clicked(0, 0, shift ? ClickType.QUICK_MOVE : ClickType.PICKUP, player);
            helper.assertTrue(menu.getSlot(1).getItem().isEmpty() && menu.getSlot(0).getItem().isEmpty(),
                    "Taking the clearing result consumes exactly its single input formula");
            if (shift) {
                helper.assertTrue(menu.getCarried().isEmpty() && player.getInventory().countItem(MekanismItems.CRAFTING_FORMULA.get()) == 1,
                        "Shift crafting moves exactly one cleared formula into the player inventory");
                ItemStack crafted = player.getInventory().items.stream().filter(stack -> stack.is(MekanismItems.CRAFTING_FORMULA.get()))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Shift crafting did not deliver the cleared formula"));
                assertBlankFormula(helper, crafted);
            } else {
                assertBlankFormula(helper, menu.getCarried());
            }
        } finally {
            player.containerMenu = player.inventoryMenu;
            menu.removed(player);
        }
    }

    private static TileEntityFormulaicAssemblicator machine(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, MekanismBlocks.FORMULAIC_ASSEMBLICATOR.getBlock());
        return (TileEntityFormulaicAssemblicator) helper.getBlockEntity(position);
    }

    private static IInventorySlot slot(TileEntityFormulaicAssemblicator tile, int x, int y) {
        return tile.getInventorySlots(null).stream().filter(slot -> {
            var containerSlot = slot.createContainerSlot();
            return containerSlot != null && containerSlot.x == x && containerSlot.y == y;
        }).findFirst().orElseThrow(() -> new IllegalStateException("Missing native slot at " + x + "," + y));
    }

    private static int outputCount(TileEntityFormulaicAssemblicator tile, Item item) {
        return tile.getInventorySlots(null).stream().filter(slot -> slot instanceof OutputInventorySlot).map(IInventorySlot::getStack)
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }
}
