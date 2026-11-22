package com.jerry.polymek.gametest.registries;

import com.jerry.polymek.common.registries.PolymekDataComponents;
import com.jerry.polymek.compat.robit.RobitSmeltingChoice;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import mekanism.common.attachments.FormulaAttachment;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Verifies the shared Mekanism-registered data components through real registry, save, and network paths. */
@GameTestHolder("polymek")
@PrefixGameTestTemplate(false)
public final class DataComponentGameTests {

    private DataComponentGameTests() {
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void registeredRecipeChoicesPersistAndSynchronize(GameTestHelper helper) {
        var registryAccess = helper.getLevel().registryAccess();
        ResourceLocation formulaId = id("formula_recipe");
        ResourceLocation qio0Id = id("qio_recipe_0");
        ResourceLocation qio1Id = id("qio_recipe_1");
        ResourceLocation qio2Id = id("qio_recipe_2");
        ResourceLocation robitId = id("robit_smelting_choice");

        var formulaType = PolymekDataComponents.FORMULA_RECIPE.get();
        var qio0Type = PolymekDataComponents.qioRecipeComponent(0);
        var qio1Type = PolymekDataComponents.qioRecipeComponent(1);
        var qio2Type = PolymekDataComponents.qioRecipeComponent(2);
        var robitType = PolymekDataComponents.ROBIT_SMELTING_CHOICE.get();
        helper.assertTrue(BuiltInRegistries.DATA_COMPONENT_TYPE.get(formulaId) == formulaType, "The formula component is registered at its original id");
        helper.assertTrue(BuiltInRegistries.DATA_COMPONENT_TYPE.get(qio0Id) == qio0Type, "QIO component zero is registered at its original id");
        helper.assertTrue(BuiltInRegistries.DATA_COMPONENT_TYPE.get(qio1Id) == qio1Type, "QIO component one is registered at its original id");
        helper.assertTrue(BuiltInRegistries.DATA_COMPONENT_TYPE.get(qio2Id) == qio2Type, "QIO component two is registered at its original id");
        helper.assertTrue(BuiltInRegistries.DATA_COMPONENT_TYPE.get(robitId) == robitType, "The Robit component is registered at its original id");

        ResourceLocation formulaRecipe = id("formula_recipe_choice");
        ResourceLocation qio0Recipe = id("qio_recipe_choice_0");
        ResourceLocation qio1Recipe = id("qio_recipe_choice_1");
        ResourceLocation qio2Recipe = id("qio_recipe_choice_2");
        ResourceLocation robitRecipe = id("robit_recipe_choice");
        ItemStack original = new ItemStack(Items.PAPER);
        original.set(formulaType, Optional.of(formulaRecipe));
        original.set(qio0Type, qio0Recipe);
        original.set(qio1Type, qio1Recipe);
        original.set(qio2Type, qio2Recipe);
        original.set(robitType, new RobitSmeltingChoice(robitRecipe, new ItemStack(Items.IRON_INGOT)));

        ItemStack restored = ItemStack.parse(registryAccess, original.save(registryAccess))
              .orElseThrow(() -> new IllegalStateException("A saved recipe-choice stack failed to parse"));
        helper.assertTrue(Optional.of(formulaRecipe).equals(restored.get(formulaType)), "The formula recipe choice survives item persistence");
        helper.assertTrue(qio0Recipe.equals(restored.get(qio0Type)), "QIO window zero's choice survives item persistence");
        helper.assertTrue(qio1Recipe.equals(restored.get(qio1Type)), "QIO window one's choice survives item persistence");
        helper.assertTrue(qio2Recipe.equals(restored.get(qio2Type)), "QIO window two's choice survives item persistence");
        RobitSmeltingChoice restoredRobit = restored.get(robitType);
        helper.assertTrue(restoredRobit != null && robitRecipe.equals(restoredRobit.recipe())
                && ItemStack.isSameItemSameComponents(new ItemStack(Items.IRON_INGOT), restoredRobit.input()),
              "The Robit recipe and selected material survive item persistence");

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, original);
            ItemStack synchronizedStack = ItemStack.STREAM_CODEC.decode(buffer);
            helper.assertTrue(!buffer.isReadable(), "The encoded stack contains exactly one network value");
            helper.assertTrue(Optional.of(formulaRecipe).equals(synchronizedStack.get(formulaType)), "The formula recipe choice survives network synchronization");
            helper.assertTrue(qio0Recipe.equals(synchronizedStack.get(qio0Type)), "QIO window zero's choice survives network synchronization");
            helper.assertTrue(qio1Recipe.equals(synchronizedStack.get(qio1Type)), "QIO window one's choice survives network synchronization");
            helper.assertTrue(qio2Recipe.equals(synchronizedStack.get(qio2Type)), "QIO window two's choice survives network synchronization");
            RobitSmeltingChoice synchronizedRobit = synchronizedStack.get(robitType);
            helper.assertTrue(synchronizedRobit != null && robitRecipe.equals(synchronizedRobit.recipe())
                    && ItemStack.isSameItemSameComponents(new ItemStack(Items.IRON_INGOT), synchronizedRobit.input()),
                  "The Robit recipe and selected material survive network synchronization");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "polymek")
    public static void emptyAndEncodedFormulaComponentsRoundTripThroughSaveAndNetwork(GameTestHelper helper) {
        var type = PolymekDataComponents.FORMULA_RECIPE.get();
        ResourceLocation selected = id("formula_paper_second");
        var encodedValue = type.codec().encodeStart(NbtOps.INSTANCE, Optional.of(selected)).getOrThrow();
        helper.assertTrue(encodedValue instanceof StringTag && encodedValue.getAsString().equals(selected.toString()),
                "A nonempty formula selection keeps the original resource-location string representation");
        helper.assertTrue(type.codec().parse(NbtOps.INSTANCE, StringTag.valueOf(selected.toString())).getOrThrow().equals(Optional.of(selected)),
                "A stored resource-location string decodes directly as the selected formula recipe");
        var emptyValue = type.codec().encodeStart(NbtOps.INSTANCE, Optional.empty()).getOrThrow();
        helper.assertTrue(emptyValue instanceof CompoundTag tag && tag.isEmpty()
                && type.codec().parse(NbtOps.INSTANCE, emptyValue).getOrThrow().isEmpty(),
                "An unencoded formula value has the native optional-empty-map representation");

        ItemStack blank = MekanismItems.CRAFTING_FORMULA.asStack();
        assertFormulaRoundTrip(helper, blank);
        ItemStack encoded = blank.copy();
        encoded.set(type, Optional.of(selected));
        encoded.set(MekanismDataComponents.FORMULA_HOLDER,
                new FormulaAttachment(List.of(new ItemStack(Items.PAPER), ItemStack.EMPTY, ItemStack.EMPTY,
                        ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), false));
        assertFormulaRoundTrip(helper, encoded);

        ItemStack explicitEmpty = new ItemStack(Items.PAPER);
        explicitEmpty.set(type, Optional.empty());
        assertFormulaRoundTrip(helper, explicitEmpty);
        helper.succeed();
    }

    private static void assertFormulaRoundTrip(GameTestHelper helper, ItemStack original) {
        var access = helper.getLevel().registryAccess();
        ItemStack restored = ItemStack.parse(access, original.save(access))
                .orElseThrow(() -> new IllegalStateException("A formula component stack failed to load"));
        helper.assertTrue(ItemStack.matches(original, restored), "Both formula component states survive item persistence together");
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, original);
            ItemStack restoredNetwork = ItemStack.STREAM_CODEC.decode(buffer);
            helper.assertTrue(!buffer.isReadable() && ItemStack.matches(original, restoredNetwork),
                    "Both formula component states survive item network synchronization together");
        } finally {
            buffer.release();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("polymek", path);
    }
}
