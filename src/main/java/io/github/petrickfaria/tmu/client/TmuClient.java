package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = Tmu.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TmuClient {
    private TmuClient() {}

    @SubscribeEvent
    public static void registerScreens(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(Tmu.MENU.get(), TmuScreen::new));
    }

    @Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
    public static final class Renderers {
        private Renderers() {}

        @SubscribeEvent
        public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(ArcaneGolemModel.LAYER, IronGolemModel::createBodyLayer);
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Tmu.ENTITY.get(), context -> new CrystalRenderer());
            event.registerEntityRenderer(Tmu.ARCANE_GOLEM.get(), ArcaneGolemRenderer::new);
        }
    }
}
