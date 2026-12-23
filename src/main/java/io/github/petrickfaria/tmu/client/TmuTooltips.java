package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.PriceTooltip;
import io.github.petrickfaria.tmu.Tmu;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.core.registries.BuiltInRegistries;

@EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class TmuTooltips {
    private static Map<Identifier, Long> prices;
    private TmuTooltips() {}

    static void setPrices(Map<Identifier, Long> values) { prices = values; }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        prices = null;
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (prices == null || event.getItemStack().isEmpty()) return;
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        ItemStack stack = event.getItemStack();
        long cost = prices.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()), 0L);
        PriceTooltip.append(event.getToolTip(), stack, cost, Locale.forLanguageTag(language.replace('_', '-')));
    }

}
