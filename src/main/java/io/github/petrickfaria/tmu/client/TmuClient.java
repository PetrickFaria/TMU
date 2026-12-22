package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = Tmu.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TmuClient {
    private TmuClient() {}

    @SubscribeEvent
    public static void registerClientFactories(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, Tmu.id("transmuter"),
                () -> (MenuScreens.ScreenConstructor<io.github.petrickfaria.tmu.TmuMenu, TmuScreen>) TmuScreen::new);
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, Tmu.id("transmuter"),
                () -> (BlockEntityRendererProvider<io.github.petrickfaria.tmu.TmuEntity, CrystalRenderer.State>) context -> new CrystalRenderer());
        event.register(ClientRegistries.ENTITY_RENDERER, Tmu.id("arcane_golem"),
                () -> (EntityRendererProvider<io.github.petrickfaria.tmu.ArcaneGolem>) ArcaneGolemRenderer::new);
    }

    @Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
    public static final class ModelLayers {
        private ModelLayers() {}

        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(ArcaneGolemModel.LAYER, IronGolemModel::createBodyLayer);
        }
    }
}
