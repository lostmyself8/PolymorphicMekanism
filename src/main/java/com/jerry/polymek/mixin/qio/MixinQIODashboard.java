package com.jerry.polymek.mixin.qio;

import com.jerry.polymek.compat.qio.QIOCraftingTarget;
import com.jerry.polymek.compat.qio.QIOSelectionStorage;
import mekanism.api.providers.IBlockProvider;
import mekanism.common.content.qio.QIOCraftingWindow;
import mekanism.common.tile.qio.TileEntityQIOComponent;
import mekanism.common.tile.qio.TileEntityQIODashboard;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Saves each workbench choice alongside Mekanism's other sustained dashboard data. */
@Mixin(value = TileEntityQIODashboard.class, remap = false)
public abstract class MixinQIODashboard extends TileEntityQIOComponent implements QIOSelectionStorage {

    @Shadow
    public abstract QIOCraftingWindow[] getCraftingWindows();

    protected MixinQIODashboard(IBlockProvider blockProvider, BlockPos position, BlockState state) {
        super(blockProvider, position, state);
    }

    @Override
    public void polymek$storeRecipe(int index, @Nullable ResourceLocation recipeId) {
        setChanged();
    }

    @Override
    public void writeSustainedData(CompoundTag tag) {
        super.writeSustainedData(tag);
        CompoundTag choices = new CompoundTag();
        QIOCraftingWindow[] windows = getCraftingWindows();
        for (int index = 0; index < windows.length; index++) {
            ResourceLocation selected = ((QIOCraftingTarget) windows[index]).polymek$selectedRecipe();
            if (selected != null) {
                choices.putString(Integer.toString(index), selected.toString());
            }
        }
        if (!choices.isEmpty()) {
            tag.put(CHOICES_TAG, choices);
        }
    }

    @Override
    public void readSustainedData(CompoundTag tag) {
        super.readSustainedData(tag);
        CompoundTag choices = tag.getCompound(CHOICES_TAG);
        QIOCraftingWindow[] windows = getCraftingWindows();
        for (int index = 0; index < windows.length; index++) {
            String key = Integer.toString(index);
            ResourceLocation selected = choices.contains(key, Tag.TAG_STRING) ? new ResourceLocation(choices.getString(key)) : null;
            ((QIOCraftingTarget) windows[index]).polymek$restoreRecipe(selected);
        }
    }
}
