package com.jerry.polymek.common.network;

import com.jerry.polymek.common.recipe.RecipeTargetKey;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Carries the selected id for validation against the open menu and current inputs. */
public record RecipeSelectPayload(int containerId, RecipeTargetKey target, ResourceLocation recipe) {

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(containerId);
        target.encode(buffer);
        buffer.writeResourceLocation(recipe);
    }

    public static RecipeSelectPayload decode(FriendlyByteBuf buffer) {
        return new RecipeSelectPayload(buffer.readVarInt(), RecipeTargetKey.decode(buffer), buffer.readResourceLocation());
    }
}
