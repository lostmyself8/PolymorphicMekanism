package com.jerry.polymek.gametest.network;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.common.network.RecipeSnapshot;
import com.jerry.polymek.common.network.RecipeSnapshotPayload;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.compat.robit.RobitIntegration;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Verifies authoritative input identity, picker eligibility, and the real snapshot wire codec. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class RecipeSnapshotGameTests {

    private RecipeSnapshotGameTests() {
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void presentationIgnoresOnlyPositiveCountChangesWithoutRelaxingReplyIdentity(GameTestHelper helper) {
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        List<ItemStack> original = List.of(new ItemStack(Items.DIRT, 3), ItemStack.EMPTY);
        RecipeSnapshot snapshot = new RecipeSnapshot(17, key, original, List.of(), Optional.empty(), true);
        List<ItemStack> decreased = List.of(new ItemStack(Items.DIRT), ItemStack.EMPTY);
        List<ItemStack> increased = List.of(new ItemStack(Items.DIRT, 7), ItemStack.EMPTY);
        helper.assertTrue(snapshot.matchesPresentationContext(17, key, original) && snapshot.matchesContext(17, key, original),
                "The exact accepted input remains valid for both presentation and network acceptance");
        helper.assertTrue(snapshot.matchesPresentationContext(17, key, decreased)
                && snapshot.matchesPresentationContext(17, key, increased),
                "Decreasing or increasing a still-occupied stack must retain the accepted picker presentation");
        helper.assertTrue(!snapshot.matchesContext(17, key, decreased) && !snapshot.matchesContext(17, key, increased),
                "Presentation reuse must never permit a late response to ignore actual ingredient counts");
        helper.assertTrue(!snapshot.matchesPresentationContext(18, key, original)
                && !snapshot.matchesPresentationContext(17, new RecipeTargetKey(key.kind(), 1), original)
                && !snapshot.matchesPresentationContext(17, new RecipeTargetKey(PolymorphicMekanism.rl("other"), 0), original),
                "Another menu, target index, or target kind must immediately discard the displayed picker");
        helper.assertTrue(!snapshot.matchesPresentationContext(17, key, List.of(new ItemStack(Items.SPRUCE_LOG, 3), ItemStack.EMPTY)),
                "Replacing the material must discard the picker even when the old and new stack counts agree");
        ItemStack renamed = new ItemStack(Items.DIRT, 3);
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Changed picker material"));
        helper.assertTrue(!snapshot.matchesPresentationContext(17, key, List.of(renamed, ItemStack.EMPTY)),
                "Changed item components must discard presentation rather than reusing another material identity");
        helper.assertTrue(!snapshot.matchesPresentationContext(17, key, List.of(ItemStack.EMPTY, new ItemStack(Items.DIRT, 3)))
                && !snapshot.matchesPresentationContext(17, key, List.of(new ItemStack(Items.DIRT, 3), new ItemStack(Items.DIRT)))
                && !snapshot.matchesPresentationContext(17, key, List.of(new ItemStack(Items.DIRT, 3))),
                "Moving an ingredient, populating an empty slot, or changing the raw slot layout must invalidate presentation");
        helper.assertTrue(!snapshot.matchesPresentationContext(17, key, List.of(ItemStack.EMPTY, ItemStack.EMPTY)),
                "Consuming the last ingredient is an occupied-to-empty slot change, never a reusable count decrement");
        RecipeSnapshot latest = new RecipeSnapshot(17, key, decreased, List.of(), Optional.empty(), true);
        helper.assertTrue(latest.matchesContext(17, key, decreased) && !snapshot.matchesContext(17, key, decreased),
                "An exact new response may replace presentation, while a later-arriving old-count response must still be rejected");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void inputIdentityRejectsLateRepliesAndDefendsAgainstInventoryMutation(GameTestHelper helper) {
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        ItemStack dirt = new ItemStack(Items.DIRT, 3);
        List<ItemStack> inputs = new ArrayList<>(List.of(dirt));
        RecipeSnapshot snapshot = new RecipeSnapshot(17, key, inputs, List.of(), Optional.empty(), true);
        helper.assertTrue(snapshot.matchesContext(17, key, List.of(dirt.copy())), "An exact copy of the queried input must accept its reply");
        helper.assertTrue(!snapshot.matchesContext(17, key, List.of(ItemStack.EMPTY))
                && !snapshot.matchesContext(17, key, List.of(new ItemStack(Items.SPRUCE_LOG, 3))),
                "Removing dirt or replacing it with logs must reject the late dirt reply immediately");
        helper.assertTrue(!snapshot.matchesContext(18, key, List.of(dirt.copy()))
                && !snapshot.matchesContext(17, new RecipeTargetKey(key.kind(), 1), List.of(dirt.copy()))
                && !snapshot.matchesContext(17, new RecipeTargetKey(PolymorphicMekanism.rl("other"), 0), List.of(dirt.copy())),
                "The same ingredients in another menu, target kind, or target index cannot reuse the response");
        helper.assertTrue(!snapshot.matchesContext(17, key, List.of(new ItemStack(Items.DIRT, 2)))
                && !snapshot.matchesContext(17, key, List.of(dirt.copy(), ItemStack.EMPTY))
                && !snapshot.matchesContext(17, key, List.of(ItemStack.EMPTY, dirt.copy())),
                "Ingredient count, empty slots, and complete raw slot layout are part of the response context");
        ItemStack renamed = dirt.copy();
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Different material components"));
        helper.assertTrue(!snapshot.matchesContext(17, key, List.of(renamed)), "Changed item components invalidate the response");

        dirt.setCount(1);
        inputs.clear();
        snapshot.inputs().getFirst().setCount(9);
        helper.assertTrue(snapshot.matchesContext(17, key, List.of(new ItemStack(Items.DIRT, 3))),
                "Later inventory, source-list, and accessor mutations must not alter a captured response's input identity");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void pickerRequiresActualConflictOrMissingSameContextSelection(GameTestHelper helper) {
        RecipeTargetKey key = new RecipeTargetKey(RobitIntegration.SMELTING, 0);
        ResourceLocation first = PolymorphicMekanism.rl("first");
        ResourceLocation second = PolymorphicMekanism.rl("second");
        RecipeOption charcoal = new RecipeOption(first, new ItemStack(Items.CHARCOAL));
        RecipeOption emerald = new RecipeOption(second, new ItemStack(Items.EMERALD));
        List<ItemStack> logs = List.of(new ItemStack(Items.SPRUCE_LOG));
        RecipeSnapshot unique = new RecipeSnapshot(17, key, logs, List.of(charcoal), Optional.of(first), true);
        RecipeSnapshot automatic = new RecipeSnapshot(17, key, logs, List.of(charcoal), Optional.empty(), true);
        helper.assertTrue(!unique.hasMissingSelection() && !unique.requiresChoice() && !automatic.requiresChoice(),
                "An ordinary unique recipe must not show a switch button, with or without an explicit selection");
        RecipeSnapshot conflict = new RecipeSnapshot(17, key, logs, List.of(charcoal, emerald), Optional.of(first), true);
        helper.assertTrue(conflict.requiresChoice() && !conflict.hasMissingSelection(), "Multiple matching recipes require a choice picker");
        RecipeSnapshot missing = new RecipeSnapshot(17, key, logs, List.of(charcoal), Optional.of(second), true);
        helper.assertTrue(missing.requiresChoice() && missing.hasMissingSelection(),
                "A missing stored choice must remain repairable within its actual input context");
        RecipeSnapshot empty = new RecipeSnapshot(17, key, List.of(ItemStack.EMPTY), List.of(), Optional.empty(), false);
        helper.assertTrue(!empty.requiresChoice(), "An empty unselected furnace has no recipe choice to show");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void snapshotCodecRoundTripsEmptySlotsCountsAndComponents(GameTestHelper helper) {
        RecipeTargetKey key = new RecipeTargetKey(PolymorphicMekanism.rl("qio"), 2);
        ItemStack namedPaper = new ItemStack(Items.PAPER, 7);
        namedPaper.set(DataComponents.CUSTOM_NAME, Component.literal("Context component"));
        List<ItemStack> inputs = List.of(ItemStack.EMPTY, namedPaper, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        ResourceLocation selected = PolymorphicMekanism.rl("chosen");
        RecipeSnapshot original = new RecipeSnapshot(23, key, inputs,
                List.of(new RecipeOption(selected, new ItemStack(Items.CARROT, 2))), Optional.of(selected), false);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            RecipeSnapshotPayload.STREAM_CODEC.encode(buffer, new RecipeSnapshotPayload(original));
            RecipeSnapshot restored = RecipeSnapshotPayload.STREAM_CODEC.decode(buffer).snapshot();
            helper.assertTrue(!buffer.isReadable() && restored.matchesContext(23, key, inputs),
                    "The wire codec must preserve all nine raw slots, empty stacks, ingredient counts, and item components");
            helper.assertTrue(restored.options().size() == 1 && restored.options().getFirst().id().equals(selected)
                    && ItemStack.matches(restored.options().getFirst().output(), new ItemStack(Items.CARROT, 2))
                    && restored.selected().equals(Optional.of(selected)) && !restored.editable(),
                    "The input-aware response must preserve its existing options, selected recipe, and edit lock");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void snapshotCodecRejectsImpossibleInputCounts(GameTestHelper helper) {
        for (int inputCount : new int[]{-1, 11}) {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            try {
                buffer.writeVarInt(17);
                buffer.writeResourceLocation(RobitIntegration.SMELTING);
                buffer.writeVarInt(0);
                buffer.writeVarInt(inputCount);
                try {
                    RecipeSnapshotPayload.STREAM_CODEC.decode(buffer);
                    helper.fail("An impossible recipe input count must fail before attempting to read any stacks");
                } catch (IllegalArgumentException expected) {
                    helper.assertTrue(expected.getMessage().equals("Invalid recipe snapshot input count: " + inputCount),
                            "The wire codec must reject an invalid input count with a precise diagnostic");
                }
            } finally {
                buffer.release();
            }
        }
        helper.succeed();
    }
}
