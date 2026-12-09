package io.github.petrickfaria.tmu;

import net.minecraft.world.Container;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Tmu.ID)
public final class Provenance {
    private Provenance() {}

    public static boolean containsGenerated(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            if (Prices.generated(container.getItem(i))) return true;
        }
        return false;
    }

    @SubscribeEvent public static void blockUse(PlayerInteractEvent.RightClickBlock event) {
        if (!Prices.generated(event.getItemStack())) return;
        event.setUseItem(Event.Result.DENY);
        if (!event.getLevel().getBlockState(event.getPos()).is(Tmu.TRANSMUTER.get())) event.setUseBlock(Event.Result.DENY);
    }

    @SubscribeEvent public static void itemUse(PlayerInteractEvent.RightClickItem event) {
        if (Prices.generated(event.getItemStack())) event.setCanceled(true);
    }

    @SubscribeEvent public static void mobUse(PlayerInteractEvent.EntityInteract event) {
        if (Prices.generated(event.getItemStack())) event.setCanceled(true);
    }

    @SubscribeEvent public static void preciseMobUse(PlayerInteractEvent.EntityInteractSpecific event) {
        if (Prices.generated(event.getItemStack())) event.setCanceled(true);
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (!Prices.generated(event.getItemStack())) return;
        event.getToolTip().add(Component.translatable("tooltip.tmu.generated").withStyle(ChatFormatting.GOLD));
        event.getToolTip().add(Component.translatable("tooltip.tmu.restricted").withStyle(ChatFormatting.GRAY));
    }
}
