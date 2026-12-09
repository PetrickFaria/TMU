package io.github.petrickfaria.tmu;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;

public final class PriceTooltip {
    private static final TextColor LABEL_COLOR = TextColor.fromRgb(0xD45CFF);
    private static final TextColor NUMBER_COLOR = TextColor.fromRgb(0xFFE22E);
    private static final String VALUE = "tooltip.tmu.value";
    private static final String RETURN = "tooltip.tmu.return";
    private static final String UNAVAILABLE = "tooltip.tmu.unavailable";
    private static final String RESTRICTED = "tooltip.tmu.restricted";

    private PriceTooltip() {}

    public static void append(List<Component> lines, ItemStack stack, long base, Locale locale) {
        long returned = Prices.redemption(stack, base);
        boolean generated = Prices.generated(stack);
        if (base > 0) {
            Component number = Component.literal(Prices.format(base, locale)).withStyle(style -> style.withColor(NUMBER_COLOR));
            add(lines, VALUE, Component.translatable(VALUE, number).withStyle(style -> style.withColor(LABEL_COLOR)));
        }
        if (returned == 0) {
            add(lines, UNAVAILABLE, Component.translatable(UNAVAILABLE).withStyle(ChatFormatting.DARK_GRAY));
        } else if (generated || returned != base) {
            add(lines, RETURN, Component.translatable(RETURN, Prices.format(returned, locale)).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (generated) add(lines, RESTRICTED, Component.translatable(RESTRICTED).withStyle(ChatFormatting.GRAY));
    }

    private static void add(List<Component> lines, String key, Component line) {
        if (lines.stream().noneMatch(current ->
                current.getContents() instanceof TranslatableContents translated && translated.getKey().equals(key))) {
            lines.add(line);
        }
    }
}
