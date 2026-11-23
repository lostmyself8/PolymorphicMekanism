package com.jerry.polymek.common.network;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.common.recipe.RecipeOption;
import com.jerry.polymek.common.recipe.RecipeTarget;
import com.jerry.polymek.common.recipe.RecipeTargetKey;
import com.jerry.polymek.common.recipe.RecipeTargets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import mekanism.api.security.ISecurityUtils;
import mekanism.common.inventory.container.ISecurityContainer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.Nullable;

/** Validates access and current inputs in one server task before permitting any native recipe mutation. */
public final class RecipeNetwork {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(PolymorphicMekanism.rl("recipes"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private static final Map<ServerPlayer, QueryStamp> LAST_QUERY = new WeakHashMap<>();

    private RecipeNetwork() {
    }

    /** Registers common codecs and handlers without loading any client-side screen classes. */
    public static void register() {
        CHANNEL.messageBuilder(RecipeQueryPayload.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RecipeQueryPayload::encode).decoder(RecipeQueryPayload::decode)
                .consumerMainThread((packet, context) -> query(context.get().getSender(), packet)).add();
        CHANNEL.messageBuilder(RecipeSelectPayload.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RecipeSelectPayload::encode).decoder(RecipeSelectPayload::decode)
                .consumerMainThread((packet, context) -> select(context.get().getSender(), packet)).add();
        CHANNEL.messageBuilder(RecipeSnapshotPayload.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RecipeSnapshotPayload::encode).decoder(RecipeSnapshotPayload::decode)
                .consumerMainThread((packet, context) -> RecipeSnapshots.accept(packet.snapshot())).add();
    }

    /** Retrieves a target only through the sender's still-open, authorized native menu. */
    public static @Nullable RecipeTarget resolve(ServerPlayer player, int containerId, RecipeTargetKey key) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != containerId || !menu.stillValid(player)
                || menu instanceof ISecurityContainer secured && !ISecurityUtils.INSTANCE.canAccess(player, secured.getSecurityObject())) {
            PolymorphicMekanism.LOGGER.warn("Rejected recipe context {} in menu {} for {}", key, containerId, player.getUUID());
            return null;
        }
        RecipeTarget target = RecipeTargets.resolve(player, menu, key);
        if (target == null) {
            PolymorphicMekanism.LOGGER.warn("Rejected unknown or unauthorized recipe target {} in menu {} for {}", key, containerId, player.getUUID());
        }
        return target;
    }

    private static void query(ServerPlayer player, RecipeQueryPayload packet) {
        RecipeTarget target = resolve(player, packet.containerId(), packet.target());
        if (target == null) {
            return;
        }
        List<ItemStack> inputs = target.polymek$inputStacks();
        QueryStamp stamp = LAST_QUERY.get(player);
        long tick = player.serverLevel().getGameTime();
        if (stamp != null && stamp.containerId == packet.containerId() && stamp.target.equals(packet.target())
                && RecipeSnapshot.inputsMatch(stamp.inputs, inputs) && tick - stamp.tick < 2) {
            return;
        }
        LAST_QUERY.put(player, new QueryStamp(packet.containerId(), packet.target(), inputs, tick));
        sendSnapshot(player, packet.containerId(), packet.target(), target);
    }

    /** Applies only an option matching the real inputs now, never a previously sent client preview. */
    public static boolean select(ServerPlayer player, RecipeSelectPayload packet) {
        RecipeTarget target = resolve(player, packet.containerId(), packet.target());
        if (target == null) {
            return false;
        }
        List<RecipeOption> options = target.polymek$options();
        boolean accepted = target.polymek$canSelect() && options.stream().anyMatch(option -> option.id().equals(packet.recipe()));
        if (accepted) {
            target.polymek$selectRecipe(packet.recipe());
            player.containerMenu.broadcastChanges();
        } else {
            PolymorphicMekanism.LOGGER.warn("Rejected non-matching or locked recipe {} for target {} in menu {} for {}", packet.recipe(), packet.target(), packet.containerId(), player.getUUID());
        }
        sendSnapshot(player, packet.containerId(), packet.target(), target);
        return accepted;
    }

    private static void sendSnapshot(ServerPlayer player, int containerId, RecipeTargetKey key, RecipeTarget target) {
        RecipeSnapshot snapshot = new RecipeSnapshot(containerId, key, target.polymek$inputStacks(), target.polymek$options(),
                Optional.ofNullable(target.polymek$selectedRecipe()), target.polymek$canSelect());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RecipeSnapshotPayload(snapshot));
    }

    private record QueryStamp(int containerId, RecipeTargetKey target, List<ItemStack> inputs, long tick) {

        private QueryStamp {
            inputs = inputs.stream().map(ItemStack::copy).toList();
        }
    }
}
