package com.jerry.polymek.common.network;

import com.jerry.polymek.common.recipe.RecipeTargetKey;
import net.minecraft.network.FriendlyByteBuf;

/** Requests current choices from the open menu. */
public record RecipeQueryPayload(int containerId, RecipeTargetKey target) {

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        target.encode(buffer);
    }

    public static RecipeQueryPayload decode(FriendlyByteBuf buffer) {
        return new RecipeQueryPayload(buffer.readVarInt(), RecipeTargetKey.decode(buffer));
    }
}
