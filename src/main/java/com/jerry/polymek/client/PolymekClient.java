package com.jerry.polymek.client;

import com.jerry.polymek.PolymorphicMekanism;
import com.jerry.polymek.client.assemblicator.AssemblicatorClientIntegration;
import com.jerry.polymek.client.qio.QIOClientIntegration;
import com.jerry.polymek.client.robit.RobitClientIntegration;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Isolates screen and picker registration from the dedicated-server class loader.
 */
@Mod.EventBusSubscriber(modid = PolymorphicMekanism.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PolymekClient {

    private PolymekClient() {
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            AssemblicatorClientIntegration.register();
            QIOClientIntegration.register();
            RobitClientIntegration.register();
        });
    }
}