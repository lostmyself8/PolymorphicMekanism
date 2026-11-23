package com.jerry.polymek;

import com.jerry.polymek.common.network.RecipeNetwork;
import com.jerry.polymek.common.network.RecipeSnapshots;
import com.jerry.polymek.compat.assemblicator.AssemblicatorIntegration;
import com.jerry.polymek.compat.assemblicator.ClearFormulaRecipe;
import com.jerry.polymek.compat.qio.QIOIntegration;
import com.jerry.polymek.compat.robit.RobitIntegration;
import com.mojang.logging.LogUtils;
import mekanism.common.base.IModModule;
import mekanism.common.lib.Version;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(PolymorphicMekanism.MOD_ID)
public class PolymorphicMekanism implements IModModule {

    public static final String MOD_ID = "polymek";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Polymorphic Mekanism version number
     */
    public final Version versionNumber;

    public PolymorphicMekanism() {
        versionNumber = new Version(ModLoadingContext.get().getActiveContainer());

        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ClearFormulaRecipe.register(modEventBus);
        RecipeNetwork.register();
        AssemblicatorIntegration.registerCommon();
        QIOIntegration.registerCommon(modEventBus);
        RobitIntegration.registerCommon();
    }

    public static ResourceLocation rl(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    @Override
    public Version getVersion() {
        return versionNumber;
    }

    @Override
    public void resetClient() {
        RecipeSnapshots.clear();
    }

    @Override
    public String getName() {
        return "Polymorphic";
    }
}
