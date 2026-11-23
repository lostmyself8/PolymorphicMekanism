package com.jerry.polymek.compat.qio;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.qio.TileEntityQIODashboard;
import mekanism.common.util.ItemDataUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

/** Carries workbench choices through ordinary block drops, alongside Mekanism's sustained inventory. */
final class QIODashboardLootModifier extends LootModifier {

    static final Codec<QIODashboardLootModifier> CODEC = RecordCodecBuilder.create(
            instance -> codecStart(instance).apply(instance, QIODashboardLootModifier::new));

    private QIODashboardLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> drops, LootContext context) {
        if (context.getParamOrNull(LootContextParams.BLOCK_ENTITY) instanceof TileEntityQIODashboard dashboard) {
            CompoundTag saved = new CompoundTag();
            dashboard.writeSustainedData(saved);
            CompoundTag choices = saved.getCompound(QIOSelectionStorage.CHOICES_TAG);
            if (!choices.isEmpty()) {
                for (ItemStack drop : drops) {
                    if (drop.is(MekanismBlocks.QIO_DASHBOARD.asItem())) {
                        ItemDataUtils.setCompound(drop, QIOSelectionStorage.CHOICES_TAG, choices.copy());
                    }
                }
            }
        }
        return drops;
    }

    @Override
    public Codec<QIODashboardLootModifier> codec() {
        return CODEC;
    }
}
