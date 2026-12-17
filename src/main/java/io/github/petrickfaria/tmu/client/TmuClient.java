package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.IronGolemModel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = Tmu.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TmuClient {
    private TmuClient() {}
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(Tmu.MENU.get(), TmuScreen::new));
    }
    @SubscribeEvent
    public static void modelLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ArcaneGolemModel.LAYER, IronGolemModel::createBodyLayer);
    }
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Tmu.ENTITY.get(), context -> new CrystalRenderer());
        event.registerEntityRenderer(Tmu.ARCANE_GOLEM.get(), ArcaneGolemRenderer::new);
    }
}
