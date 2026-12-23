package io.github.petrickfaria.tmu;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.math.BigDecimal;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.core.registries.BuiltInRegistries;

final class TmuPriceCommands {
    private static final SimpleCommandExceptionType DENIED = error("denied");
    private static final SimpleCommandExceptionType EMPTY_HAND = error("empty_hand");
    private static final SimpleCommandExceptionType INVALID_PRICE = error("invalid_price");

    private TmuPriceCommands() {}

    static void registerEvent(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmu")
                .then(Commands.literal("get").executes(context -> get(context.getSource())))
                .then(Commands.literal("reset").executes(context -> reset(context.getSource())))
                .then(Commands.literal("set")
                        .then(Commands.argument("valor", StringArgumentType.word())
                                .executes(context -> set(context.getSource(), StringArgumentType.getString(context, "valor"))))));
    }

    private static int set(CommandSourceStack source, String amount) throws CommandSyntaxException {
        requireOperator(source);
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        long raw;
        try {
            if (!amount.matches("[0-9]+")) throw INVALID_PRICE.create();
            raw = Long.parseLong(amount);
        } catch (NumberFormatException exception) {
            throw INVALID_PRICE.create();
        }
        if (raw <= 0 || raw > Prices.MAX_ADMIN_TMU) throw INVALID_PRICE.create();
        var data = TmuPriceData.get(source.getServer());
        long units = Prices.quantize(BigDecimal.valueOf(raw));
        if (data.set(id(item), units)) refresh(source, data);
        source.sendSuccess(() -> message("set", Component.translatable(item.getDescriptionId()), amount(player, units)), true);
        return 1;
    }

    private static int get(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        long units = Prices.price(id(item));
        source.sendSuccess(() -> units == 0 ? message("unpriced", Component.translatable(item.getDescriptionId()))
                : message("get", Component.translatable(item.getDescriptionId()), amount(player, units)), false);
        return 1;
    }

    private static int reset(CommandSourceStack source) throws CommandSyntaxException {
        requireOperator(source);
        var player = source.getPlayerOrException();
        var item = heldItem(player);
        var id = id(item);
        var data = TmuPriceData.get(source.getServer());
        if (!data.remove(id)) {
            source.sendSuccess(() -> message("no_override", Component.translatable(item.getDescriptionId())), false);
            return 0;
        }
        refresh(source, data);
        long units = Prices.price(id);
        source.sendSuccess(() -> units == 0 ? message("reset_unpriced", Component.translatable(item.getDescriptionId()))
                : message("reset", Component.translatable(item.getDescriptionId()), amount(player, units)), true);
        return 1;
    }

    private static void refresh(CommandSourceStack source, TmuPriceData data) {
        Prices.applyAdministrativePrices(data);
        Packets.broadcastPrices(source.getServer().getPlayerList());
    }

    private static void requireOperator(CommandSourceStack source) throws CommandSyntaxException {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) throw DENIED.create();
    }

    private static Item heldItem(ServerPlayer player) throws CommandSyntaxException {
        var stack = player.getMainHandItem();
        if (stack.isEmpty() || id(stack.getItem()) == null) throw EMPTY_HAND.create();
        return stack.getItem();
    }

    private static Identifier id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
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
