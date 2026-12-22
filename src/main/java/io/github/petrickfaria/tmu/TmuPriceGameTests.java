package io.github.petrickfaria.tmu;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraftforge.registries.ForgeRegistries;

public final class TmuPriceGameTests {
    private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-BR");

    private TmuPriceGameTests() {}

    public static void administrativePricesAndLiveTrading(GameTestHelper test) throws CommandSyntaxException {
        var level = test.getLevel();
        var server = level.getServer();
        var data = TmuPriceData.get(server);
        var before = data.save(new CompoundTag()).getCompoundOrEmpty("Prices");
        var diamond = ForgeRegistries.ITEMS.getKey(Items.DIAMOND);
        var unpricedItem = ForgeRegistries.ITEMS.getKey(Items.PETRIFIED_OAK_SLAB);
        var fragment = Tmu.id("fragmentite");
        BlockPos machinePos = new BlockPos(1, 1, 1);
        test.setBlock(machinePos, Tmu.TRANSMUTER.get());
        var machine = (TmuEntity) level.getBlockEntity(test.absolutePos(machinePos));
        var pos = machine.getBlockPos();
        var admin = test.makeMockServerPlayer(false);
        var buyer = test.makeMockServerPlayer(false);
        buyer.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        var adminFeedback = new Feedback();
        var buyerFeedback = new Feedback();
        var operator = admin.createCommandSourceStack().withSource(adminFeedback).withPermission(LevelBasedPermissionSet.GAMEMASTER);
        var regular = buyer.createCommandSourceStack().withSource(buyerFeedback).withMaximumPermission(PermissionSet.NO_PERMISSIONS);
        var commands = new CommandDispatcher<CommandSourceStack>();
        TmuPriceCommands.register(commands);

        long originalDiamond = Prices.price(diamond);
        check(originalDiamond > 0 && Prices.price(unpricedItem) == 0 && Prices.price(fragment) == 800, "Wrong price test baseline");
        admin.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_INGOT));
        reject(commands, operator, "tmu set 50", "commands.tmu.empty_hand");
        reject(commands, operator, "tmu reset", "commands.tmu.empty_hand");
        reject(commands, operator, "tmu get", "commands.tmu.empty_hand");

        try {
            var stack = new ItemStack(Items.DIAMOND, 64);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Custom name"));
            var originalStack = stack.copy();
            admin.setItemInHand(InteractionHand.MAIN_HAND, stack);
            buyer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
            reject(commands, regular, "tmu set 256", "commands.tmu.denied");
            reject(commands, regular, "tmu reset", "commands.tmu.denied");
            expect(commands, regular, "tmu get", 1, "commands.tmu.get", buyerFeedback);
            for (String invalid : List.of("0", "-5", "5.5", "5000000000000000000", "9223372036854775808")) {
                reject(commands, operator, "tmu set " + invalid, null);
            }
            check(Prices.price(diamond) == originalDiamond, "A rejected command modified the price");

            var menu = new TmuMenu(55, buyer.getInventory(), pos, machine);
            var account = machine.openAccount(buyer);
            var balance = new CompoundTag();
            balance.putLong("Balance", 20_000 * 16L);
            account.load(balance);
            account.setPaidDiscovery(true);
            check(request(menu, buyer, 1, Packets.Action.OPEN_CATALOG, null, 0)
                    && entry(menu, diamond).cost() == originalDiamond, "Missing default catalog price");

            expect(commands, operator, "tmu set 5000", 1, "commands.tmu.set", adminFeedback);
            check(ItemStack.matches(stack, originalStack) && admin.getMainHandItem() == stack,
                    "The price command consumed or modified the held stack");
            check(entry(menu, diamond).cost() == 5000 * 16L && entry(menu, diamond).locked()
                    && !request(menu, buyer, 2, Packets.Action.UNLOCK, diamond, originalDiamond)
                    && request(menu, buyer, 3, Packets.Action.UNLOCK, diamond, 5000 * 16L),
                    "The other player's catalog or paid unlock used an old price");
            check(account.balance() == 15_000 * 16L && account.toggleFavorite(diamond)
                    && request(menu, buyer, 4, Packets.Action.SELECT, diamond, 0), "Unlock or selection changed");
            expect(commands, operator, "tmu set 1024", 1, "commands.tmu.set", adminFeedback);
            expect(commands, regular, "tmu get", 1, "commands.tmu.get", buyerFeedback);
            check(arg(buyerFeedback.last, 1).equals("1,025"), "The other player's lookup did not report the new price");
            check(entry(menu, diamond).favorite() && entry(menu, diamond).cost() == 1025 * 16L
                    && !request(menu, buyer, 5, Packets.Action.ORDER, diamond, 5000 * 16L)
                    && request(menu, buyer, 6, Packets.Action.ORDER, diamond, 1025 * 16L)
                    && account.balance() == 13_975 * 16L, "Favorite, updated purchase or stale quote check failed");

            var generated = account.output().getItem(0).copy();
            check(generated.getCount() == 2 && Prices.generated(generated)
                    && account.deposit(generated) && account.balance() == 13_975 * 16L + 2 * 1025 * 12L,
                    "Generated items were not credited at 75% of the new price");

            admin.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PETRIFIED_OAK_SLAB));
            expect(commands, operator, "tmu set 256", 1, "commands.tmu.set", adminFeedback);
            check(Prices.price(unpricedItem) == 255 * 16L && Prices.unlockPrice(unpricedItem) == 255 * 16L
                    && arg(adminFeedback.last, 1).equals("255"), "Unpriced item or rounding down failed");
            var reloaded = TmuPriceData.load(data.save(new CompoundTag()));
            Prices.applyAdministrativePrices(reloaded);
            check(Prices.price(unpricedItem) == 255 * 16L && Prices.price(diamond) == 1025 * 16L,
                    "Prices failed their SavedData round-trip");
            Prices.load(server);
            check(Prices.price(unpricedItem) == 255 * 16L && Prices.price(diamond) == 1025 * 16L,
                    "Rebuilding the reference table erased a custom price");
            expect(commands, operator, "tmu reset", 1, "commands.tmu.reset_unpriced", adminFeedback);
            check(Prices.price(unpricedItem) == 0 && Prices.unlockPrice(unpricedItem) == 0, "Reset invented a price for the unpriced item");

            admin.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Tmu.FRAGMENTITE.get()));
            expect(commands, operator, "tmu set 500", 1, "commands.tmu.set", adminFeedback);
            check(Prices.price(fragment) == 500 * 16L, "Override did not take priority over the fixed price");
            expect(commands, operator, "tmu set 9", 1, "commands.tmu.set", adminFeedback);
            check(Prices.price(fragment) == 9 * 16L, "Single-digit price was rounded");
            expect(commands, operator, "tmu reset", 1, "commands.tmu.reset", adminFeedback);
            check(Prices.price(fragment) == 800, "Reset did not restore the fixed price");
            admin.setItemInHand(InteractionHand.MAIN_HAND, stack);
            expect(commands, operator, "tmu set " + Prices.MAX_ADMIN_TMU, 1, "commands.tmu.set", adminFeedback);
            check(Prices.price(diamond) == 576_460_752_303_423_485L * 16L
                    && !account.canDeposit(new ItemStack(Items.DIAMOND, 64)), "A large price overflowed the ledger");
            expect(commands, operator, "tmu reset", 1, "commands.tmu.reset", adminFeedback);
            check(Prices.price(diamond) == originalDiamond && account.isUnlocked(diamond) && account.isFavorite(diamond),
                    "Reset lost the previous default, discovery or favorite");
        } finally {
            for (var id : List.of(diamond, unpricedItem, fragment)) {
                if (before.contains(id.toString())) data.set(id, before.getLongOr(id.toString(), 0));
                else data.remove(id);
            }
            Prices.applyAdministrativePrices(data);
        }
        test.succeed();
    }

    public static void exactStackTooltips(GameTestHelper test) {
        var original = Component.literal("Vanilla tooltip");
        var lines = new ArrayList<Component>();
        var stack = new ItemStack(Items.IRON_INGOT);
        long price = 255 * 16L;
        for (int count : new int[]{1, 10, 64}) {
            lines.clear();
            lines.add(original);
            stack.setCount(count);
            PriceTooltip.append(lines, stack, price, PORTUGUESE);
            PriceTooltip.append(lines, stack, price, PORTUGUESE);
            check(lines.size() == (count == 1 ? 2 : 3) && lines.get(0) == original, "Duplicated or replaced tooltip");
            verifyAmount(lines.get(1), "tooltip.tmu.value", "255");
            if (count > 1) verifyAmount(lines.get(2), "tooltip.tmu.total", count == 10 ? "2.550" : "16.320");
        }

        stack.setCount(10);
        Prices.markGenerated(stack);
        lines.clear();
        PriceTooltip.append(lines, stack, price, PORTUGUESE);
        verifyAmount(lines.get(2), "tooltip.tmu.return", "191");
        verifyAmount(lines.get(3), "tooltip.tmu.return_total", "1.913");

        lines.clear();
        stack.setCount(64);
        stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        PriceTooltip.append(lines, stack, 576_460_752_303_423_485L * 16L, PORTUGUESE);
        verifyAmount(lines.get(1), "tooltip.tmu.total", "36.893.488.147.419.103.040");
        check(key(lines.get(2)).equals("tooltip.tmu.unavailable"), "Oversized stack appeared redeemable");
        test.succeed();
    }

    private static boolean request(TmuMenu menu, ServerPlayer buyer, long seq, Packets.Action action, Identifier id, long price) {
        return menu.handle(new Packets.Request(menu.containerId, menu.session(), seq, action, id, 0, price), buyer);
    }

    private static Packets.Entry entry(TmuMenu menu, Identifier id) {
        return menu.catalogEntries().stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> new GameTestAssertException(net.minecraft.network.chat.Component.literal("Catalog missing " + id), 0));
    }

    private static void expect(CommandDispatcher<CommandSourceStack> commands, CommandSourceStack source,
                               String command, int result, String expected, Feedback feedback) throws CommandSyntaxException {
        feedback.last = null;
        check(commands.execute(command, source) == result && feedback.last != null && key(feedback.last).equals(expected),
                "Unexpected response for " + command);
    }

    private static void reject(CommandDispatcher<CommandSourceStack> commands, CommandSourceStack source,
                               String command, String translation) {
        try {
            commands.execute(command, source);
        } catch (CommandSyntaxException exception) {
            if (translation == null || exception.getRawMessage() instanceof Component component
                    && key(component).equals(translation)) return;
        }
        throw new GameTestAssertException(net.minecraft.network.chat.Component.literal("Command was not rejected as expected: " + command), 0);
    }

    private static void verifyAmount(Component line, String translation, String amount) {
        var number = (Component) ((TranslatableContents) line.getContents()).getArgs()[0];
        check(key(line).equals(translation) && number.getString().equals(amount)
                        && line.getStyle().getColor().getValue() == 0xD45CFF
                        && number.getStyle().getColor().getValue() == 0xFFE22E,
                "Wrong amount or colors for " + translation);
    }

    private static String arg(Component line, int index) {
        return ((TranslatableContents) line.getContents()).getArgs()[index].toString();
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    private static final class Feedback implements CommandSource {
        private Component last;

        @Override public void sendSystemMessage(Component message) { last = message; }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(net.minecraft.network.chat.Component.literal(message), 0);
    }
}
