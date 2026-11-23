package com.jerry.polymek.compat.assemblicator;

import com.jerry.polymek.PolymorphicMekanism;
import mekanism.api.NBTConstants;
import mekanism.common.item.ItemCraftingFormula;
import mekanism.common.util.ItemDataUtils;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.NotNull;

/** Clears a single configured formula in either crafting grid on Mekanism 10.4. */
public final class ClearFormulaRecipe extends CustomRecipe {

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, PolymorphicMekanism.MOD_ID);
    private static final RegistryObject<SimpleCraftingRecipeSerializer<ClearFormulaRecipe>> SERIALIZER =
            SERIALIZERS.register("clear_formula", () -> new SimpleCraftingRecipeSerializer<>(ClearFormulaRecipe::new));

    private ClearFormulaRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }

    private ItemStack configuredFormula(CraftingContainer grid) {
        ItemStack result = ItemStack.EMPTY;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (!stack.isEmpty()) {
                if (!result.isEmpty() || !(stack.getItem() instanceof ItemCraftingFormula item)
                        || !(item.hasInventory(stack) || item.isInvalid(stack) || FormulaRecipeSelection.get(stack) != null)) {
                    return ItemStack.EMPTY;
                }
                result = stack;
            }
        }
        return result;
    }

    @Override
    public boolean matches(@NotNull CraftingContainer grid, @NotNull Level level) {
        return !configuredFormula(grid).isEmpty();
    }

    @Override
    public @NotNull ItemStack assemble(@NotNull CraftingContainer grid, @NotNull RegistryAccess registries) {
        ItemStack stack = configuredFormula(grid).copyWithCount(1);
        if (!stack.isEmpty()) {
            ((ItemCraftingFormula) stack.getItem()).setInventory(stack, null);
            ItemDataUtils.removeData(stack, NBTConstants.INVALID);
            FormulaRecipeSelection.clear(stack);
        }
        return stack;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width > 0 && height > 0;
    }

    @Override
    public @NotNull RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }
}
