package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.PriceTooltip;
import io.github.petrickfaria.tmu.Tmu;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class TmuTooltips {
    private static Map<ResourceLocation, Long> prices;
    private TmuTooltips() {}

    static void setPrices(Map<ResourceLocation, Long> values) { prices = values; }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        prices = null;
    }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (prices == null || event.getItemStack().isEmpty()) return;
        String language = Minecraft.getInstance().getLanguageManager().getSelected().getCode();
        ItemStack stack = event.getItemStack();
        long cost = prices.getOrDefault(ForgeRegistries.ITEMS.getKey(stack.getItem()), 0L);
        PriceTooltip.append(event.getToolTip(), stack, cost, Locale.forLanguageTag(language.replace('_', '-')));
    }

}
