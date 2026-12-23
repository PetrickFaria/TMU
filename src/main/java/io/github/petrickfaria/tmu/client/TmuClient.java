package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class TmuClient {
    private TmuClient() {}

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(Tmu.MENU.get(), TmuScreen::new);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(ArcaneGolemModel.LAYER, IronGolemModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Tmu.ENTITY.get(), context -> new CrystalRenderer());
        event.registerEntityRenderer(Tmu.ARCANE_GOLEM.get(), ArcaneGolemRenderer::new);
    }

    @SubscribeEvent
    public static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(Packets.Snapshot.TYPE, (packet, context) -> ClientPackets.receive(packet));
        event.register(Packets.PriceSheet.TYPE, (packet, context) -> ClientPackets.receivePrices(packet));
        event.register(Packets.Balance.TYPE, (packet, context) -> ClientPackets.receiveBalance(packet.wholeTmu()));
        event.register(Packets.ArcaneStrike.TYPE, (packet, context) -> ClientPackets.receiveStrike(packet));
    }
}
