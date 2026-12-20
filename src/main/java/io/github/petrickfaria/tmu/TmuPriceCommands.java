package io.github.petrickfaria.tmu;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.math.BigDecimal;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.registries.ForgeRegistries;

final class TmuPriceCommands {
    private static final SimpleCommandExceptionType DENIED = error("denied");
    private static final SimpleCommandExceptionType EMPTY_HAND = error("empty_hand");

    private TmuPriceCommands() {}

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tmu")
                .then(Commands.literal("get").executes(context -> get(context.getSource())))
                .then(Commands.literal("reset").executes(context -> reset(context.getSource())))
                .then(Commands.literal("set")
                        .then(Commands.argument("valor", LongArgumentType.longArg(1, Prices.MAX_ADMIN_TMU))
                                .executes(context -> set(context.getSource(), LongArgumentType.getLong(context, "valor"))))));
    }

    private static int set(CommandSourceStack source, long raw) throws CommandSyntaxException {
        requireOperator(source);
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        var data = TmuPriceData.get(source.getServer());
        long units = Prices.quantize(BigDecimal.valueOf(raw));
        if (data.set(id(item), units)) refresh(source, data);
        source.sendSuccess(message("set", item.getDescription(), amount(player, units)), true);
        return 1;
    }

    private static int get(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        long units = Prices.price(id(item));
        source.sendSuccess(units == 0 ? message("unpriced", item.getDescription())
                : message("get", item.getDescription(), amount(player, units)), false);
        return 1;
    }

    private static int reset(CommandSourceStack source) throws CommandSyntaxException {
        requireOperator(source);
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        var id = id(item);
        var data = TmuPriceData.get(source.getServer());
        if (!data.remove(id)) {
            source.sendSuccess(message("no_override", item.getDescription()), false);
            return 0;
        }
        refresh(source, data);
        long units = Prices.price(id);
        source.sendSuccess(units == 0 ? message("reset_unpriced", item.getDescription())
                : message("reset", item.getDescription(), amount(player, units)), true);
        return 1;
    }

    private static void refresh(CommandSourceStack source, TmuPriceData data) {
        Prices.applyAdministrativePrices(data);
        Packets.broadcastPrices(source.getServer().getPlayerList());
    }

    private static void requireOperator(CommandSourceStack source) throws CommandSyntaxException {
        if (!source.hasPermission(2)) throw DENIED.create();
    }

    private static Item heldItem(ServerPlayer player) throws CommandSyntaxException {
        var stack = player.getMainHandItem();
        if (stack.isEmpty() || id(stack.getItem()) == null) throw EMPTY_HAND.create();
        return stack.getItem();
    }

    private static ResourceLocation id(Item item) {
        return ForgeRegistries.ITEMS.getKey(item);
    }

    private static String amount(ServerPlayer player, long units) {
        var locale = Locale.forLanguageTag(player.getLanguage().replace('_', '-'));
        return Prices.format(units, locale);
    }

    private static SimpleCommandExceptionType error(String key) {
        return new SimpleCommandExceptionType(message(key));
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("commands.tmu." + key, args);
    }
}
