package com.jerry.polymek.common.network;

import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Synchronizes the server's validated menu context, visible inputs, options and selection. */
public record RecipeSnapshotPayload(RecipeSnapshot snapshot) {

    private static final int MAX_INPUTS = 10;
    private static final int MAX_OPTIONS = 65536;

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(snapshot.containerId());
        snapshot.target().encode(buffer);
        List<ItemStack> inputs = snapshot.inputs();
        buffer.writeVarInt(inputs.size());
        for (ItemStack input : inputs) {
            writeStack(buffer, input);
        }
        buffer.writeVarInt(snapshot.options().size());
        for (RecipeOption option : snapshot.options()) {
            buffer.writeResourceLocation(option.id());
            writeStack(buffer, option.output());
        }
        buffer.writeOptional(snapshot.selected(), FriendlyByteBuf::writeResourceLocation);
        buffer.writeBoolean(snapshot.editable());
    }

    public static RecipeSnapshotPayload decode(FriendlyByteBuf buffer) {
        int containerId = buffer.readVarInt();
        RecipeTargetKey target = RecipeTargetKey.decode(buffer);
        int inputCount = buffer.readVarInt();
        if (inputCount < 0 || inputCount > MAX_INPUTS) {
            throw new IllegalArgumentException("Invalid recipe snapshot input count: " + inputCount);
        }
        List<ItemStack> inputs = new ArrayList<>(inputCount);
        for (int i = 0; i < inputCount; i++) {
            inputs.add(readStack(buffer));
        }
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_OPTIONS) {
            throw new IllegalArgumentException("Invalid recipe snapshot size: " + size);
        }
        List<RecipeOption> options = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            options.add(new RecipeOption(buffer.readResourceLocation(), readStack(buffer)));
        }
        Optional<ResourceLocation> selected = buffer.readOptional(FriendlyByteBuf::readResourceLocation);
        return new RecipeSnapshotPayload(new RecipeSnapshot(containerId, target, inputs, options, selected, buffer.readBoolean()));
    }

    /** Forge's standard stack packet stores a signed byte count. Mekanism slots can hold larger counts. */
    private static void writeStack(FriendlyByteBuf buffer, ItemStack stack) {
        buffer.writeItem(stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        if (!stack.isEmpty()) {
            buffer.writeVarInt(stack.getCount());
        }
    }

    private static ItemStack readStack(FriendlyByteBuf buffer) {
        ItemStack stack = buffer.readItem();
        if (!stack.isEmpty()) {
            int count = buffer.readVarInt();
            if (count <= 0) {
                throw new IllegalArgumentException("Invalid recipe snapshot stack count: " + count);
            }
            stack.setCount(count);
        }
        return stack;
    }
}
