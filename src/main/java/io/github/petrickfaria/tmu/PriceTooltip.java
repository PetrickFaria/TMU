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
    private static final String GENERATED = "tooltip.tmu.generated";

    private PriceTooltip() {}

    public static void append(List<Component> lines, ItemStack stack, long base, Locale locale) {
        long returned = Prices.redemption(stack, base);
        boolean generated = Prices.generated(stack);
        if (base > 0) {
            add(lines, VALUE, amount(VALUE, base, locale));
        }
        if (returned == 0) {
            add(lines, UNAVAILABLE, Component.translatable(UNAVAILABLE).withStyle(ChatFormatting.DARK_GRAY));
        } else if (generated || returned != base) {
            add(lines, RETURN, amount(RETURN, returned, locale));
        }
        if (returned > 0 && (base % Prices.UNITS_PER_TMU != 0 || returned % Prices.UNITS_PER_TMU != 0)) {
            String key = "tooltip.tmu.rounding";
            add(lines, key, Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
        if (generated) add(lines, GENERATED, Component.translatable(GENERATED).withStyle(ChatFormatting.GRAY));
    }

    private static Component amount(String key, long units, Locale locale) {
        var number = Component.literal(Prices.formatWhole(Prices.wholeTmu(units), locale))
                .withStyle(style -> style.withColor(NUMBER_COLOR));
        return Component.translatable(key, number).withStyle(style -> style.withColor(LABEL_COLOR));
    }

    private static void add(List<Component> lines, String key, Component line) {
        if (lines.stream().noneMatch(current ->
                current.getContents() instanceof TranslatableContents translated && translated.getKey().equals(key))) {
            lines.add(line);
        }
    }
}
