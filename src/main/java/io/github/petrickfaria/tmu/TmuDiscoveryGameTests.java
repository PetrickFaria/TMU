package io.github.petrickfaria.tmu;

import io.github.petrickfaria.tmu.client.Catalog;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class TmuDiscoveryGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Identifier DIRT = Identifier.tryParse("minecraft:dirt");
    private static final Identifier DIAMOND = Identifier.tryParse("minecraft:diamond");
    private static final Identifier FRAG = Tmu.id("fragmentite");

    private TmuDiscoveryGameTests() {}

    public static void paidDepositsKeepItemsLocked(GameTestHelper test) {
        var entity = terminal(test, POS);
        var player = player(test, entity);
        var account = entity.openAccount(player);
        var menu = (TmuMenu) entity.createMenu(6, player.getInventory(), player);
        check(account.paidDiscovery() && account.catalogOrder() == 4
                && send(menu, player, 1, Packets.Action.OPEN_CATALOG, null, 0)
                && entry(menu, DIRT).locked() && menu.catalogEntries().size() == Prices.unlockPrices().size(),
                "New player did not default to the complete paid catalog and newest-first discovery");
        check(send(menu, player, 2, Packets.Action.SET_DISCOVERY_MODE, null, 1)
                && send(menu, player, 3, Packets.Action.BACK, null, 0), "Cannot enable paid discovery");
        menu.setCarried(new ItemStack(Items.DIRT));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(menu.getCarried().isEmpty() && account.wholeBalance() == 1 && !account.isUnlocked(DIRT),
                "Direct deposit unlocked dirt or failed to credit one TMU");
        check(send(menu, player, 4, Packets.Action.OPEN_CATALOG, null, 0) && entry(menu, DIRT).locked()
                && unlock(menu, player, 5, DIRT, Prices.UNITS_PER_TMU) && account.wholeBalance() == 0
                && !entry(menu, DIRT).locked() && account.output().getItem(0).getCount() == 1,
                "Dirt did not unlock manually for exactly one TMU and one unit");
        check(send(menu, player, 6, Packets.Action.BACK, null, 0), "Cannot close paid catalog");
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(player.getInventory().getItem(9).isEmpty() && !account.isUnlocked(DIAMOND)
                && account.wholeBalance() == 8190, "Shift-click granted a discovery in paid mode");
        check(send(menu, player, 7, Packets.Action.OPEN_CATALOG, null, 0)
                && send(menu, player, 8, Packets.Action.SET_DISCOVERY_MODE, null, 0)
                && send(menu, player, 9, Packets.Action.BACK, null, 0), "Cannot switch back to traditional discovery");
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(account.discoveries().equals(List.of(DIRT, DIAMOND)) && account.wholeBalance() == 16_380,
                "Traditional deposit or permanent manual unlock was lost");
        test.succeed();
    }

    public static void depositDiscoveryAndSelection(GameTestHelper test) {
        var entity = terminal(test, POS);
        var player = player(test, entity);
        var account = entity.openAccount(player);
        account.setPaidDiscovery(false);
        var menu = (TmuMenu) entity.createMenu(1, player.getInventory(), player);
        check(!account.paidDiscovery() && menu.catalogEntries().isEmpty(), "Traditional catalog was not empty");
        check(send(menu, player, 1, Packets.Action.OPEN_CATALOG, null, 0), "Catalog did not open");
        check(!unlock(menu, player, 2, DIRT, Prices.price(DIRT)), "Traditional mode accepted a paid unlock");
        check(send(menu, player, 3, Packets.Action.BACK, null, 0), "Catalog did not close");

        player.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(account.discoveries().isEmpty() && player.getInventory().getItem(9).is(Items.WATER_BUCKET),
                "Rejected stack created a discovery");
        menu.setCarried(new ItemStack(Items.DIRT, 5));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        long cost = Prices.price(DIRT);
        check(menu.getCarried().isEmpty() && account.balance() == cost * 5
                && entry(menu, DIRT).equals(new Packets.Entry(DIRT, cost, false)), "Deposit did not discover dirt");
        check(send(menu, player, 4, Packets.Action.OPEN_CATALOG, null, 0)
                && send(menu, player, 5, Packets.Action.SELECT, DIRT, 0)
                && send(menu, player, 6, Packets.Action.ORDER, DIRT, 0)
                && account.balance() == cost * 4 && Prices.generated(account.output().getItem(0)),
                "Traditional discovery did not permit production");

        var saved = new TmuAccount(() -> {});
        saved.load(account.save(new CompoundTag()));
        check(saved.discoveries().equals(List.of(DIRT)) && DIRT.equals(saved.selection()), "Discovery failed to persist");
        test.succeed();
    }

    public static void paidUnlockIsAtomic(GameTestHelper test) {
        var entity = terminal(test, POS);
        var player = player(test, entity);
        var account = entity.openAccount(player);
        var menu = (TmuMenu) entity.createMenu(2, player.getInventory(), player);
        long price = 8190L * 16;
        check(!send(menu, player, 1, Packets.Action.SET_DISCOVERY_MODE, null, 1)
                && send(menu, player, 2, Packets.Action.OPEN_CATALOG, null, 0)
                && !send(menu, player, 3, Packets.Action.SET_DISCOVERY_MODE, null, 2)
                && send(menu, player, 4, Packets.Action.SET_DISCOVERY_MODE, null, 1),
                "Mode switch did not validate its value or catalog context");
        check(Prices.unlockPrices().size() == menu.catalogEntries().size()
                && entry(menu, DIAMOND).equals(new Packets.Entry(DIAMOND, price, false, true))
                && entry(menu, FRAG).cost() == 800, "Locked offers did not reflect the server's prices");
        var water = Identifier.tryParse("minecraft:water_bucket");
        var barrier = Identifier.tryParse("minecraft:barrier");
        check(Prices.price(water) > 0 && !Prices.commercialItem(Items.BARRIER)
                && !Prices.commercialItem(Items.COMMAND_BLOCK) && !Prices.commercialItem(Items.FILLED_MAP)
                && menu.catalogEntries().stream().noneMatch(row -> row.id().equals(water) || row.id().equals(barrier)),
                "A non-commercial item appeared as unlockable");
        check(!send(menu, player, 5, Packets.Action.TOGGLE_FAVORITE, DIAMOND, 0)
                && !unlock(menu, player, 6, DIAMOND, price) && account.output().isEmpty() && account.balance() == 0,
                "Favorite or insufficient funds somehow unlocked the item");
        check(!send(menu, player, 7, Packets.Action.SELECT, DIAMOND, 0)
                && !send(menu, player, 8, Packets.Action.ORDER, DIAMOND, 0)
                && send(menu, player, 9, Packets.Action.OPEN_CATALOG, null, 0), "Locked item could be selected or ordered");

        long wallet = 10000L * 16;
        var tag = account.save(new CompoundTag());
        tag.putLong("Balance", wallet);
        account.load(tag);
        for (int i = 0; i < TmuAccount.OUTPUTS; i++) account.output().setItem(i, new ItemStack(Items.DIRT, 64));
        check(!menu.canReceive(DIAMOND) && !unlock(menu, player, 10, DIAMOND, price)
                && account.balance() == wallet && !account.isUnlocked(DIAMOND), "Full outputs caused a partial transaction");

        account.output().setItem(3, ItemStack.EMPTY);
        var compatible = TmuAccount.generatedStack(DIAMOND);
        compatible.setCount(63);
        account.output().setItem(4, compatible);
        check(!unlock(menu, player, 11, DIAMOND, 1) && !unlock(menu, player, 12, water, Prices.price(water))
                && !unlock(menu, player, 13, Tmu.id("missing"), 1) && account.balance() == wallet,
                "Forged price or invalid item generated an output");
        var request = new Packets.Request(2, menu.session(), 14, Packets.Action.UNLOCK, DIAMOND, 0, price);
        check(menu.canReceive(DIAMOND) && menu.handle(request, player) && !menu.handle(request, player)
                && !unlock(menu, player, 15, DIAMOND, price), "Unlock was rejected or repeatable");
        var output = account.output().getItem(4);
        check(output.is(Items.DIAMOND) && output.getCount() == 64 && Prices.generated(output)
                && account.output().getItem(3).isEmpty() && account.balance() == 1810L * 16
                && account.isUnlocked(DIAMOND) && !entry(menu, DIAMOND).locked(),
                "Payment did not add exactly one marked diamond to the compatible output");
        check(Prices.redemption(output) == price * 3 / 4, "Unlocked diamond lost its economic penalty");

        // With only an empty slot and an incompatible stack of the same item, use the empty slot.
        account.output().setItem(4, new ItemStack(Items.DIAMOND));
        check(unlock(menu, player, 16, FRAG, 800)
                && account.output().getItem(3).is(Tmu.FRAGMENTITE.get())
                && account.output().getItem(3).getCount() == 1, "Empty slot fallback did not deliver one item");
        check(send(menu, player, 17, Packets.Action.SELECT, FRAG, 0)
                && send(menu, player, 18, Packets.Action.ORDER, FRAG, 0)
                && account.output().getItem(3).getCount() == 2 && account.balance() == 1710L * 16,
                "Further units did not follow the normal production price and route");
        test.succeed();
    }

    public static void discoveryModesShareOnePersistentAccount(GameTestHelper test) {
        var first = terminal(test, POS);
        var second = terminal(test, POS.east(2));
        var player = player(test, first);
        var another = player(test, first);
        var account = first.openAccount(player);
        var menu = (TmuMenu) first.createMenu(3, player.getInventory(), player);
        var isolated = (TmuMenu) first.createMenu(4, another.getInventory(), another);
        account.setPaidDiscovery(false);
        account.deposit(new ItemStack(Items.DIRT, 64));
        account.deposit(new ItemStack(Items.DIAMOND));
        check(account.select(DIRT) && account.toggleFavorite(DIRT), "Setup failed to record selection and favorite");
        check(send(menu, player, 1, Packets.Action.OPEN_CATALOG, null, 0)
                && send(menu, player, 2, Packets.Action.SET_DISCOVERY_MODE, null, 1)
                && !entry(menu, DIRT).locked() && entry(menu, DIRT).favorite()
                && unlock(menu, player, 3, FRAG, 800), "Paid mode lost the old progress or failed to unlock Fragmentite");

        long remaining = account.balance();
        check(send(menu, player, 4, Packets.Action.SET_DISCOVERY_MODE, null, 0)
                && menu.catalogEntries().stream().map(Packets.Entry::id).toList().equals(List.of(DIRT, DIAMOND, FRAG))
                && account.balance() == remaining && account.isFavorite(DIRT)
                && DIRT.equals(account.selection()) && account.output().getItem(0).getCount() == 1,
                "Switching back lost progress, balance, selection or output");
        check(send(menu, player, 5, Packets.Action.SET_DISCOVERY_MODE, null, 1)
                && send(isolated, another, 1, Packets.Action.OPEN_CATALOG, null, 0)
                && isolated.catalogEntries().size() == Prices.unlockPrices().size() && entry(isolated, DIRT).locked(),
                "Mode or discoveries leaked to a different player");

        var rebuilt = player(test, second);
        rebuilt.setUUID(player.getUUID());
        var reopened = (TmuMenu) second.createMenu(5, rebuilt.getInventory(), rebuilt);
        check(send(reopened, rebuilt, 1, Packets.Action.OPEN_CATALOG, null, 0)
                && !entry(reopened, FRAG).locked() && entry(reopened, DIRT).favorite()
                && second.openAccount(rebuilt) == account, "Mode or progress was lost in another terminal or player instance");

        var disk = TmuPlayerData.get(test.getLevel()).save(new CompoundTag());
        var saved = TmuPlayerData.load(disk).account(player.getUUID());
        check(saved.paidDiscovery() && saved.discoveries().equals(List.of(DIRT, DIAMOND, FRAG))
                && saved.balance() == remaining && DIRT.equals(saved.selection()) && saved.isFavorite(DIRT)
                && Prices.generated(saved.output().getItem(0)), "Saved account did not restore progression and mode");
        var emptySettings = new TmuPlayerData();
        emptySettings.account(player.getUUID()).setPaidDiscovery(false);
        emptySettings.account(player.getUUID()).setCatalogOrder(0);
        var settingsOnly = TmuPlayerData.load(emptySettings.save(new CompoundTag())).account(player.getUUID());
        check(!settingsOnly.paidDiscovery() && settingsOnly.catalogOrder() == 0,
                "Explicit original defaults were not persisted on an otherwise empty account");
        var older = new CompoundTag();
        older.putBoolean("PaidDiscovery", true);
        older.putInt("CatalogOrder", 3);
        settingsOnly.load(older);
        check(settingsOnly.paidDiscovery() && settingsOnly.catalogOrder() == 3,
                "Persisted values from the previous format were lost");
        var noPreference = new CompoundTag();
        noPreference.putLong("Balance", 16);
        settingsOnly.load(noPreference);
        check(settingsOnly.paidDiscovery() && settingsOnly.catalogOrder() == 4 && settingsOnly.balance() == 16,
                "An existing account without saved preferences did not receive the new defaults");
        test.succeed();
    }

    public static void lockedCatalogSearchAndSort(GameTestHelper test) {
        var favorite = new Packets.Entry(DIRT, 16, true);
        var diamond = new Packets.Entry(DIAMOND, 8190 * 16, false);
        var fragment = new Packets.Entry(FRAG, 800, false, true);
        var granite = new Packets.Entry(Identifier.tryParse("minecraft:granite"), 30 * 16, false, true);
        var names = Map.of(DIRT, "Terra", DIAMOND, "Diamante", FRAG, "Âmbar", granite.id(), "Granito");
        var entries = List.of(diamond, favorite, granite, fragment);
        var locale = Locale.forLanguageTag("pt-BR");
        check(Catalog.view(entries, "ambar", 2, true, locale, row -> names.get(row.id())).equals(List.of(fragment)),
                "Translated search missed the locked item");
        var ascending = List.of(List.of(favorite, fragment, diamond, granite),
                List.of(favorite, granite, fragment, diamond), List.of(favorite, diamond, fragment, granite));
        var descending = List.of(List.of(favorite, granite, diamond, fragment),
                List.of(favorite, diamond, fragment, granite), List.of(favorite, diamond, fragment, granite));
        for (int sort = 0; sort < 3; sort++) {
            check(Catalog.view(entries, "", sort, true, locale, row -> names.get(row.id())).equals(ascending.get(sort))
                    && Catalog.view(entries, "", sort, false, locale, row -> names.get(row.id())).equals(descending.get(sort)),
                    "Sorting promoted a locked entry as discovered or lost favorite priority");
        }
        test.succeed();
    }

    private static TmuEntity terminal(GameTestHelper test, BlockPos relative) {
        test.setBlock(relative, Tmu.TRANSMUTER.get());
        return (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(relative));
    }

    private static Player player(GameTestHelper test, TmuEntity entity) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = entity.getBlockPos();
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        return player;
    }

    private static Packets.Entry entry(TmuMenu menu, Identifier item) {
        return menu.catalogEntries().stream().filter(row -> row.id().equals(item)).findFirst()
                .orElseThrow(() -> new GameTestAssertException(net.minecraft.network.chat.Component.literal("Missing catalog entry " + item), 0));
    }

    private static boolean send(TmuMenu menu, Player player, long sequence, Packets.Action action, Identifier item, int value) {
        long expectedCost = action == Packets.Action.ORDER ? Prices.price(item) : 0;
        return menu.handle(new Packets.Request(menu.containerId, menu.session(), sequence, action, item, value, expectedCost), player);
    }

    private static boolean unlock(TmuMenu menu, Player player, long sequence, Identifier item, long price) {
        return menu.handle(new Packets.Request(menu.containerId, menu.session(), sequence, Packets.Action.UNLOCK, item, 0, price),
                player);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(net.minecraft.network.chat.Component.literal(message), 0);
    }
}
