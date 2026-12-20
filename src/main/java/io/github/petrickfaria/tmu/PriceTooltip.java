package io.github.petrickfaria.tmu;

import java.math.BigInteger;
import java.text.NumberFormat;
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
    private static final BigInteger UNITS = BigInteger.valueOf(Prices.UNITS_PER_TMU);
    private static final BigInteger HALF_TMU = UNITS.shiftRight(1);
    private static final String VALUE = "tooltip.tmu.value";
    private static final String TOTAL = "tooltip.tmu.total";
    private static final String RETURN = "tooltip.tmu.return";
    private static final String RETURN_TOTAL = "tooltip.tmu.return_total";
    private static final String UNAVAILABLE = "tooltip.tmu.unavailable";
    private static final String GENERATED = "tooltip.tmu.generated";

    private PriceTooltip() {}

    public static void append(List<Component> lines, ItemStack stack, long base, Locale locale) {
        long returned = Prices.redemption(stack, base);
        boolean generated = Prices.generated(stack);
        int count = stack.getCount();
        if (base > 0) {
            addAmount(lines, VALUE, base, 1, locale);
            if (count > 1) addAmount(lines, TOTAL, base, count, locale);
        }
        if (returned == 0 || count > Long.MAX_VALUE / returned) {
            add(lines, UNAVAILABLE, Component.translatable(UNAVAILABLE).withStyle(ChatFormatting.DARK_GRAY));
        } else if (generated || returned != base) {
            addAmount(lines, RETURN, returned, 1, locale);
            if (count > 1) addAmount(lines, RETURN_TOTAL, returned, count, locale);
        }
        if (returned > 0 && (base % Prices.UNITS_PER_TMU != 0 || returned % Prices.UNITS_PER_TMU != 0)) {
            String key = "tooltip.tmu.rounding";
            add(lines, key, Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
        if (generated) add(lines, GENERATED, Component.translatable(GENERATED).withStyle(ChatFormatting.GRAY));
    }

    private static void addAmount(List<Component> lines, String key, long units, int count, Locale locale) {
        // Round only after multiplying the exact price. A reference total can exceed the ledger capacity.
        var total = BigInteger.valueOf(units).multiply(BigInteger.valueOf(count)).add(HALF_TMU).divide(UNITS);
        var number = Component.literal(NumberFormat.getIntegerInstance(locale).format(total))
                .withStyle(style -> style.withColor(NUMBER_COLOR));
        add(lines, key, Component.translatable(key, number).withStyle(style -> style.withColor(LABEL_COLOR)));
    }

    private static void add(List<Component> lines, String key, Component line) {
        if (lines.stream().noneMatch(current ->
                current.getContents() instanceof TranslatableContents translated && translated.getKey().equals(key))) {
            lines.add(line);
        }
    }
}
