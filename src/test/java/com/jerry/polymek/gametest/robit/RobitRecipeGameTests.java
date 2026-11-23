package com.jerry.polymek.gametest.robit;

import com.mojang.authlib.GameProfile;
import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.robit.RobitIntegration;
import com.jerry.polymek.compat.robit.RobitSmeltingTarget;
import com.jerry.polymek.compat.robit.RobitSmeltingChoice;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.Mekanism;
import mekanism.common.entity.EntityRobit;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismContainerTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import mekanism.api.Coord4D;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.ForgeInternalHandler;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;

/** Exercises the actual Robit menus, processing cache, entity save data, and item placement. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class RobitRecipeGameTests {

    private static final ResourceLocation SMELT_FIRST = id("robit_smelting_first");
    private static final ResourceLocation SMELT_SECOND = id("robit_smelting_second");

    private RobitRecipeGameTests() {
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void countSensitiveRecipesRefreshAuthorityWithoutInvalidatingSameMaterialPresentation(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        slots.get(0).setStack(new ItemStack(Items.RAW_COPPER, 2));
        ResourceLocation counted = id("robit_smelting_count_sensitive");
        ResourceLocation copper = target.polymek$options().stream().filter(option -> option.output().is(Items.COPPER_INGOT))
                .map(RecipeOption::id).findFirst().orElseThrow();
        target.polymek$selectRecipe(copper);
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        RecipeSnapshot before = snapshot(target, key);
        helper.assertTrue(before.options().size() == 2 && before.options().stream().anyMatch(option -> option.id().equals(counted))
                && before.requiresChoice(),
                "Two raw copper must match both the actual count-two fixture and native copper smelting");

        runTicks(robit, 100);
        helper.assertTrue(slots.get(0).getCount() == 1 && slots.get(1).getStack().is(Items.COPPER_INGOT)
                && slots.get(1).getCount() == 1,
                "The selected native recipe must actually consume one raw copper and produce one copper ingot");
        helper.assertTrue(before.matchesPresentationContext(17, key, target.polymek$inputStacks())
                && !before.matchesContext(17, key, target.polymek$inputStacks()),
                "The old picker may remain displayed for the same material while its old-count response remains unacceptable");
        RecipeSnapshot current = snapshot(target, key);
        helper.assertTrue(current.matchesContext(17, key, target.polymek$inputStacks()) && current.options().size() == 1
                && current.options().get(0).id().equals(copper) && !current.requiresChoice(),
                "A fresh exact response must remove the count-two candidate and resolve to the unique valid native recipe");
        helper.assertTrue(target.polymek$options().stream().noneMatch(option -> option.id().equals(counted))
                && copper.equals(target.polymek$selectedRecipe()),
                "Count-agnostic presentation must not relax current-input candidate or selected-recipe authority");
        helper.assertTrue(!before.matchesContext(17, key, target.polymek$inputStacks()),
                "An old-count reply arriving after the new exact response must still be rejected");

        runTicks(robit, 100);
        helper.assertTrue(slots.get(0).isEmpty() && slots.get(1).getCount() == 2,
                "The remaining native ingredient must finish as one further ordinary copper smelt");
        helper.assertTrue(!before.matchesPresentationContext(17, key, target.polymek$inputStacks()),
                "Consuming the last furnace ingredient must invalidate presentation instead of retaining a stale conflict button");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void replacedFurnaceInputCannotExposePreviousSelectionBeforeTick(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        slots.get(0).setStack(new ItemStack(Items.DIRT, 3));
        ResourceLocation dirtRecipe = target.polymek$options().stream().filter(option -> option.output().is(Items.DIAMOND))
                .map(RecipeOption::id).findFirst().orElseThrow();
        target.polymek$selectRecipe(dirtRecipe);
        runTicks(robit, 20);
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        RecipeSnapshot previous = snapshot(target, key);
        helper.assertTrue(previous.requiresChoice() && robit.getOperatingTicks() == 20,
                "The old input must have a real selected conflict and accumulated native progress");

        slots.get(0).setEmpty();
        RecipeSnapshot empty = snapshot(target, key);
        helper.assertTrue(empty.options().isEmpty() && empty.selected().isEmpty() && !empty.requiresChoice(),
                "An empty furnace must expose no picker choices even when it remembers the previous material");
        helper.assertTrue(target.polymek$smeltingChoice() != null,
                "Temporarily removing material must preserve the stored choice until another material is inserted");
        helper.assertTrue(!previous.matchesContext(17, key, target.polymek$inputStacks())
                && !previous.matchesPresentationContext(17, key, target.polymek$inputStacks()),
                "Removing dirt must immediately discard both its old reply and picker presentation");

        slots.get(0).setStack(new ItemStack(Items.RAW_IRON, 2));
        RecipeSnapshot current = snapshot(target, key);
        helper.assertTrue(current.options().size() == 1 && current.options().get(0).output().is(Items.IRON_INGOT),
                "The replacement raw iron must expose only its real native smelting recipe: " + current.options());
        helper.assertTrue(current.selected().isPresent() && !current.hasMissingSelection() && !current.requiresChoice(),
                "Before any entity tick, the new material must not inherit dirt's missing selection or show a conflict picker");
        helper.assertTrue(target.polymek$smeltingChoice() == null && robit.getOperatingTicks() == 0,
                "Reading current choices must discard another material's explicit selection and processing progress immediately");
        helper.assertTrue(!previous.matchesContext(17, key, target.polymek$inputStacks())
                && !empty.matchesContext(17, key, target.polymek$inputStacks())
                && !previous.matchesPresentationContext(17, key, target.polymek$inputStacks())
                && !empty.matchesPresentationContext(17, key, target.polymek$inputStacks()),
                "Neither dirt nor empty-input state may replace or present a picker for the new iron material");

        slots.get(0).setStack(new ItemStack(Items.DIRT, 3));
        target.polymek$selectRecipe(dirtRecipe);
        slots.get(0).setStack(new ItemStack(Items.SPRUCE_LOG, 2));
        RecipeSnapshot logs = snapshot(target, key);
        helper.assertTrue(logs.options().stream().anyMatch(option -> option.output().is(Items.CHARCOAL))
                && logs.options().stream().anyMatch(option -> option.output().is(Items.QUARTZ)),
                "Logs in this test pack legitimately match both native charcoal and the multi-material fixture");
        helper.assertTrue(logs.requiresChoice() && !logs.hasMissingSelection() && !logs.selected().equals(Optional.of(dirtRecipe))
                && target.polymek$smeltingChoice() == null,
                "A replacement log may show its real fixture conflict but must never inherit dirt's missing selection");
        helper.assertTrue(!previous.matchesPresentationContext(17, key, target.polymek$inputStacks())
                && !empty.matchesPresentationContext(17, key, target.polymek$inputStacks()),
                "A real log conflict must not make either the old dirt or empty-input picker presentation reusable");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void directNativeRecipeLookupNormalizesReplacedFurnaceInput(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 20);
        slots.get(0).setStack(new ItemStack(Items.RAW_IRON, 2));
        var recipe = robit.getRecipe(0);
        helper.assertTrue(recipe != null && recipe.getOutput(slots.get(0).getStack()).is(Items.IRON_INGOT),
                "Native recipe lookup before another tick must resolve the replacement material without consulting the old choice");
        helper.assertTrue(target.polymek$smeltingChoice() == null && robit.getOperatingTicks() == 0,
                "Native lookup must discard only the replaced material's selection and progress");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void queryingChangedIngredientCountPreservesSelectionAndProgress(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 3));
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 20);
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        RecipeSnapshot before = snapshot(target, key);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        helper.assertTrue(SMELT_FIRST.equals(target.polymek$selectedRecipe()) && !target.polymek$options().isEmpty(),
                "Reading selection before options after changing only ingredient count must retain the explicit choice");
        helper.assertTrue(robit.getRecipe(0) != null && robit.getOperatingTicks() == 20,
                "A count-only input change must keep the active native recipe and accumulated progress");
        helper.assertTrue(!before.matchesContext(17, key, target.polymek$inputStacks()),
                "The client still must refresh responses when the ingredient count changes");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void furnaceSelectionReplacesActualCacheAndPreservesProgress(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 3));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 20);
        helper.assertTrue(robit.getOperatingTicks() == 20, "The native Mekanism furnace cache must actually progress for twenty ticks");
        target.polymek$selectRecipe(SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 20, "Selecting a conflicting recipe for the same material must preserve native progress");
        long energyBefore = robit.getEnergyContainer().getEnergy().longValue();
        runTicks(robit, 79);
        helper.assertTrue(robit.getOperatingTicks() == 99, "The replacement native cache must resume the twenty saved processing ticks");
        helper.assertTrue(slots.get(1).isEmpty() && slots.get(0).getCount() == 3, "A replacement cache must not finish or consume material before the remaining processing ticks elapse");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(Items.AMETHYST_SHARD), "The native processing cache must smelt the newly selected output");
        helper.assertTrue(slots.get(1).getCount() == 1 && robit.getOperatingTicks() == 0, "The replacement recipe must finish exactly once on its remaining eightieth tick");
        helper.assertTrue(slots.get(0).getCount() == 2, "The selected furnace recipe must consume exactly its native ingredient amount");
        helper.assertTrue(robit.getEnergyContainer().getEnergy().longValue() < energyBefore, "Selected smelting must retain native energy consumption");
        slots.get(1).setEmpty();
        target.polymek$selectRecipe(SMELT_FIRST);
        runUntilOutput(robit, slots);
        helper.assertTrue(slots.get(1).getStack().is(Items.QUARTZ), "Selecting another recipe with unchanged material must replace the old cache");
        ResourceLocation vanilla = id("robit_smelting_vanilla");
        slots.get(1).setEmpty();
        target.polymek$selectRecipe(vanilla);
        runUntilOutput(robit, slots);
        helper.assertTrue(slots.get(1).getStack().is(Items.PRISMARINE_CRYSTALS), "Imported vanilla smelting recipes must retain their original recipe IDs");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void firstExplicitFurnaceSelectionPreservesDefaultRecipeProgress(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        runTicks(robit, 20);
        helper.assertTrue(target.polymek$smeltingChoice() == null && robit.getOperatingTicks() == 20, "The default native recipe must process without an explicit selection");
        ResourceLocation previous = target.polymek$selectedRecipe();
        helper.assertTrue(previous != null, "The native processing recipe must be discoverable before the first explicit selection");
        boolean selectFirst = !SMELT_FIRST.equals(previous);
        target.polymek$selectRecipe(selectFirst ? SMELT_FIRST : SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 20, "The first explicit selection must preserve work already performed by the default recipe");
        runTicks(robit, 79);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(1).isEmpty(), "The first explicit selection must resume rather than restart the native processing cache");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(selectFirst ? Items.QUARTZ : Items.AMETHYST_SHARD), "The first explicit selection must produce its new output after only the remaining ticks");
        helper.assertTrue(slots.get(1).getCount() == 1 && slots.get(0).getCount() == 1 && robit.getOperatingTicks() == 0, "The first explicit selection must retain native completion and material consumption");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void firstExplicitFurnaceSelectionForNewMaterialResetsProgress(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.OAK_LOG, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        runTicks(robit, 20);
        helper.assertTrue(target.polymek$smeltingChoice() == null && robit.getOperatingTicks() == 20, "The default native recipe must have real processing progress for the previous material");
        slots.get(0).setStack(new ItemStack(Items.BIRCH_LOG, 2));
        ResourceLocation recipe = id("robit_smelting_multi_material");
        target.polymek$selectRecipe(recipe);
        helper.assertTrue(robit.getOperatingTicks() == 0, "The first explicit selection after changing material before another tick must reset the old material's progress");
        RobitSmeltingChoice choice = target.polymek$smeltingChoice();
        helper.assertTrue(choice != null && choice.matchesMaterial(new ItemStack(Items.BIRCH_LOG)), "The first explicit selection must record the newly inserted material");
        runTicks(robit, 99);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(1).isEmpty() && slots.get(0).getCount() == 2, "A newly selected material must require a complete native processing cycle");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(Items.QUARTZ) && slots.get(1).getCount() == 1 && slots.get(0).getCount() == 1, "The new material must finish with exactly one selected output and one native material consumption");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void repeatedFurnaceSelectionsKeepAccumulatedNativeProgress(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 31);
        target.polymek$selectRecipe(SMELT_FIRST);
        helper.assertTrue(robit.getOperatingTicks() == 31, "Reselecting the active recipe must not reset native processing progress");
        target.polymek$selectRecipe(SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 31, "Changing the selected output must keep accumulated processing ticks");
        robit.tick();
        helper.assertTrue(robit.getOperatingTicks() == 32, "A rebuilt native cache must continue from the accumulated progress");
        target.polymek$selectRecipe(SMELT_FIRST);
        target.polymek$selectRecipe(SMELT_SECOND);
        target.polymek$selectRecipe(SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 32, "Multiple selections before another tick must preserve the latest native progress");
        runTicks(robit, 67);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(1).isEmpty() && slots.get(0).getCount() == 2, "Repeated cache replacement must neither restart processing nor consume materials early");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(Items.AMETHYST_SHARD) && slots.get(1).getCount() == 1, "Repeated selections must produce only the final selected output");
        helper.assertTrue(slots.get(0).getCount() == 1 && robit.getOperatingTicks() == 0, "Repeated selections must finish with one native material consumption");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void conflictingFurnaceOutputPausesPreservedProgressWithoutConsumption(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 20);
        slots.get(1).setStack(new ItemStack(Items.QUARTZ));
        target.polymek$selectRecipe(SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 20, "A blocked replacement output must retain the previous processing progress");
        long energyBefore = robit.getEnergyContainer().getEnergy().longValue();
        runTicks(robit, 17);
        helper.assertTrue(robit.getOperatingTicks() == 20, "The native output-space check must pause the retained processing ticks");
        helper.assertTrue(robit.getEnergyContainer().getEnergy().longValue() == energyBefore && slots.get(0).getCount() == 2, "A blocked replacement recipe must consume neither energy nor material");
        helper.assertTrue(slots.get(1).getStack().is(Items.QUARTZ) && slots.get(1).getCount() == 1, "A selected conflicting recipe must not overwrite the existing output");
        slots.get(1).setEmpty();
        runTicks(robit, 79);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(1).isEmpty(), "Removing the output obstruction must resume the saved processing ticks");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(Items.AMETHYST_SHARD) && slots.get(1).getCount() == 1, "The unblocked native cache must finish with the selected output");
        helper.assertTrue(slots.get(0).getCount() == 1 && robit.getOperatingTicks() == 0, "The unblocked recipe must finish exactly one native operation");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void lastTickFurnaceSelectionFinishesOnlyTheFinalSelectedRecipe(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        target.polymek$selectRecipe(SMELT_FIRST);
        runTicks(robit, 99);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(1).isEmpty(), "The initial native recipe must be one tick away from completing");
        target.polymek$selectRecipe(SMELT_SECOND);
        target.polymek$selectRecipe(SMELT_FIRST);
        target.polymek$selectRecipe(SMELT_SECOND);
        helper.assertTrue(robit.getOperatingTicks() == 99 && slots.get(0).getCount() == 2 && slots.get(1).isEmpty(), "Last-tick selections must preserve progress without producing or consuming anything immediately");
        robit.tick();
        helper.assertTrue(slots.get(1).getStack().is(Items.AMETHYST_SHARD) && slots.get(1).getCount() == 1, "The next native tick must produce exactly the final selected result");
        helper.assertTrue(slots.get(0).getCount() == 1 && robit.getOperatingTicks() == 0, "A last-tick switch must complete and reset exactly once");
        robit.tick();
        helper.assertTrue(slots.get(1).getCount() == 1 && slots.get(0).getCount() == 1 && robit.getOperatingTicks() == 1, "A completed replacement cache must start its next operation rather than replay the retained progress");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void furnaceSelectionSurvivesEntitySaveAndActualItemPlacement(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        furnaceSlots(robit).get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        ((RobitSmeltingTarget) robit).polymek$selectRecipe(SMELT_SECOND);
        runTicks(robit, 20);
        helper.assertTrue(robit.getOperatingTicks() == 20, "Entity save coverage must start with real native processing progress");
        CompoundTag saved = new CompoundTag();
        robit.addAdditionalSaveData(saved);
        EntityRobit restored = createRobit(helper);
        restored.readAdditionalSaveData(saved);
        helper.assertTrue(SMELT_SECOND.equals(((RobitSmeltingTarget) restored).polymek$selectedRecipe()), "Entity save data must preserve the explicit selected recipe");
        helper.assertTrue(restored.getOperatingTicks() == 20, "Entity save data must retain Mekanism's saved native processing progress");
        restored.tick();
        helper.assertTrue(restored.getOperatingTicks() == 21, "A reloaded native cache must continue the saved processing progress");
        ItemStack picked = restored.getPickedResult(new EntityHitResult(restored));
        RobitSmeltingChoice savedChoice = RobitSmeltingChoice.read(picked.getTag());
        helper.assertTrue(savedChoice != null && savedChoice.recipe().equals(SMELT_SECOND), "Picking the Robit must write its furnace selection to the real item");
        BlockPos pad = new BlockPos(2, 1, 2);
        helper.setBlock(pad, MekanismBlocks.CHARGEPAD.getBlock());
        ServerPlayer player = createPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, picked);
        BlockPos absolutePad = helper.absolutePos(pad);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePad), Direction.UP, absolutePad, false);
        picked.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        List<EntityRobit> placed = helper.getLevel().getEntitiesOfClass(EntityRobit.class, new AABB(absolutePad).inflate(2));
        helper.assertTrue(placed.size() == 1, "Using the picked Robit item must place exactly one Robit on its chargepad");
        EntityRobit placedRobit = placed.get(0);
        helper.assertTrue(SMELT_SECOND.equals(((RobitSmeltingTarget) placedRobit).polymek$selectedRecipe()), "Actual item placement must restore the selected recipe before ticking");
        helper.assertTrue(placedRobit.getOperatingTicks() == 0, "Picking up and placing a Robit must retain Mekanism's native progress reset");
        runUntilOutput(placedRobit, furnaceSlots(placedRobit));
        helper.assertTrue(furnaceSlots(placedRobit).get(1).getStack().is(Items.AMETHYST_SHARD), "The placed Robit must continue processing its stored selection");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void missingLockedFurnaceRecipeDoesNotSwitchToAnotherOutput(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.NAUTILUS_SHELL, 2));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        target.polymek$restoreSmeltingChoice(new RobitSmeltingChoice(id("robit_deleted_recipe"), slots.get(0).getStack()));
        helper.assertTrue(id("robit_deleted_recipe").equals(target.polymek$selectedRecipe()),
                "An unavailable recipe for the same material remains recoverable before another entity tick");
        RecipeSnapshot missing = snapshot(target, new RecipeTargetKey(RobitIntegration.SMELTING, 0));
        helper.assertTrue(missing.hasMissingSelection() && missing.requiresChoice(),
                "A genuinely missing same-material choice must remain visible so the player can repair it");
        for (int tick = 0; tick < 120; tick++) {
            robit.tick();
        }
        helper.assertTrue(slots.get(1).isEmpty(), "A missing locked recipe must not silently produce another conflict candidate");
        helper.assertTrue(slots.get(0).getCount() == 2, "A missing locked recipe must not consume materials");
        helper.assertTrue(target.polymek$selectedRecipe().equals(id("robit_deleted_recipe")), "The missing selection must remain visible for the player to repair");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek", timeoutTicks = 100)
    public static void reselectingSameFurnaceRecipeForNewMaterialUpdatesFingerprint(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        List<IInventorySlot> slots = furnaceSlots(robit);
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        ResourceLocation recipe = id("robit_smelting_multi_material");
        slots.get(0).setStack(new ItemStack(Items.OAK_LOG, 2));
        target.polymek$selectRecipe(recipe);
        for (int tick = 0; tick < 20; tick++) {
            robit.tick();
        }
        helper.assertTrue(robit.getOperatingTicks() > 0, "The selected multi-material recipe must have real processing progress before changing material");
        slots.get(0).setStack(new ItemStack(Items.BIRCH_LOG, 2));
        target.polymek$selectRecipe(recipe);
        helper.assertTrue(robit.getOperatingTicks() == 0, "Reselecting the same recipe for another material must reset previous progress");
        RobitSmeltingChoice choice = target.polymek$smeltingChoice();
        helper.assertTrue(choice != null && choice.matchesMaterial(new ItemStack(Items.BIRCH_LOG)), "Immediate same-ID reselection must record the new material fingerprint");
        runUntilOutput(robit, slots);
        helper.assertTrue(slots.get(1).getStack().is(Items.QUARTZ), "The native processing path must produce the selected multi-material recipe output");
        helper.assertTrue(slots.get(0).getCount() == 1, "The new material must be consumed exactly once");
        helper.assertTrue(recipe.equals(target.polymek$selectedRecipe()), "The next native ticks must retain the explicit reselection instead of clearing it");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void legacyAndUnreadableSmeltingChoicesKeepRobitUsable(GameTestHelper helper) {
        EntityRobit robit = createRobit(helper);
        ItemStack legacyItem = robit.getPickedResult(new EntityHitResult(robit));
        helper.assertTrue(RobitSmeltingChoice.read(legacyItem.getTag()) == null,
                "An ordinary Robit item created without a selection must still load");

        List<IInventorySlot> slots = furnaceSlots(robit);
        slots.get(0).setStack(new ItemStack(Items.RAW_IRON));
        RobitSmeltingTarget target = (RobitSmeltingTarget) robit;
        ResourceLocation iron = target.polymek$options().get(0).id();
        target.polymek$selectRecipe(iron);
        CompoundTag saved = new CompoundTag();
        robit.addAdditionalSaveData(saved);
        CompoundTag choice = saved.getCompound("polymek_smelting_choice");
        choice.getCompound("input").putString("id", "polymek:removed_material");
        robit.readAdditionalSaveData(saved);
        helper.assertTrue(target.polymek$smeltingChoice() == null && slots.get(0).getStack().is(Items.RAW_IRON),
                "Removing the selected material's mod must only discard that selection during entity load");
        choice.put("input", new ItemStack(Items.RAW_IRON).save(new CompoundTag()));
        choice.putString("recipe", "ILLEGAL RECIPE");
        robit.readAdditionalSaveData(saved);
        helper.assertTrue(target.polymek$smeltingChoice() == null, "Malformed saved recipe IDs must allow entity load");
        runUntilOutput(robit, slots);
        helper.assertTrue(slots.get(0).isEmpty() && slots.get(1).getStack().is(Items.IRON_INGOT),
                "A recovered Robit must continue native furnace processing with its retained inventory");
        helper.succeed();
    }

    private static RecipeSnapshot snapshot(RobitSmeltingTarget target, RecipeTargetKey key) {
        return new RecipeSnapshot(17, key, target.polymek$inputStacks(), target.polymek$options(),
                Optional.ofNullable(target.polymek$selectedRecipe()), target.polymek$canSelect());
    }

    private static EntityRobit createRobit(GameTestHelper helper) {
        // GameTestServer has no profile cache. Call Forge's username listener for this offline player.
        if (!UsernameCache.containsUUID(Mekanism.gameProfile.getId())) {
            new ForgeInternalHandler().playerLogin(new PlayerLoggedInEvent(FakePlayerFactory.get(helper.getLevel(), Mekanism.gameProfile)));
        }
        BlockPos home = new BlockPos(1, 1, 1);
        helper.setBlock(home, MekanismBlocks.CHARGEPAD.getBlock());
        BlockPos position = helper.absolutePos(new BlockPos(2, 2, 2));
        EntityRobit robit = EntityRobit.create(helper.getLevel(), position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        if (robit == null) {
            throw new IllegalStateException("Mekanism did not create a Robit for the integration test");
        }
        robit.setHome(new Coord4D(helper.absolutePos(home), helper.getLevel()));
        robit.setNoAi(true);
        robit.getEnergyContainer().setEnergy(EntityRobit.MAX_ENERGY);
        return robit;
    }

    private static ServerPlayer createPlayer(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "polymek-robit"));
        new ForgeInternalHandler().playerLogin(new PlayerLoggedInEvent(player));
        BlockPos position = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(position.getX(), position.getY(), position.getZ());
        return player;
    }

    private static List<IInventorySlot> furnaceSlots(EntityRobit robit) {
        return robit.getContainerInventorySlots(MekanismContainerTypes.SMELTING_ROBIT.get());
    }

    private static void runUntilOutput(EntityRobit robit, List<IInventorySlot> slots) {
        for (int tick = 0; tick < 120 && slots.get(1).isEmpty(); tick++) {
            robit.tick();
        }
    }

    private static void runTicks(EntityRobit robit, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            robit.tick();
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("polymek", path);
    }
}
