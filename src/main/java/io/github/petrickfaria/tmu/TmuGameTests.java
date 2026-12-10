package io.github.petrickfaria.tmu;

import io.github.petrickfaria.tmu.client.Catalog;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Tmu.ID)
@PrefixGameTestTemplate(false)
public final class TmuGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final ResourceLocation DIRT = new ResourceLocation("minecraft", "dirt");
    private static final ResourceLocation FRAG = Tmu.id("fragmentite");

    private TmuGameTests() {}

    static void register(RegisterGameTestsEvent event) {
        event.register(TmuGameTests.class);
    }

    @GameTest(template = "empty")
    public static void registrationAndShape(GameTestHelper test) {
        var entity = machine(test);
        check(entity.getType() == Tmu.ENTITY.get(), "Wrong block entity type");
        check(new ItemStack(Tmu.FRAGMENTITE.get()).getMaxStackSize() == 64, "Fragmentite stack size");
        check(entity.getBlockState().getCollisionShape(test.getLevel(), entity.getBlockPos()).bounds().maxY == .75,
                "Base height must be 12/16");
        check(!entity.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent(), "Hopper handler exposed");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void menuAndDeposit(GameTestHelper test) {
        var entity = machine(test);
        var player = test.makeMockPlayer();
        player.setPos(entity.getBlockPos().getX() + .5, entity.getBlockPos().getY(), entity.getBlockPos().getZ() + .5);
        var account = entity.openAccount(player);
        var menu = (TmuMenu) entity.createMenu(1, player.getInventory(), player);
        var second = (TmuMenu) entity.createMenu(2, player.getInventory(), player);
        check(menu.slots.size() == 42 && menu.stillValid(player), "Menu failed to bind its six TMU and 36 player slots");
        menu.setCarried(new ItemStack(Tmu.FRAGMENTITE.get(), 2));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(menu.getSlot(0).getItem().isEmpty() && menu.getCarried().isEmpty()
                && account.balance() == 100 * 16, "Direct deposit failed");
        player.getInventory().setItem(9, new ItemStack(Items.DIRT, 32));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        player.getInventory().setItem(0, new ItemStack(Items.DIRT, 8));
        second.clicked(TmuMenu.PLAYER_START + 27, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(TmuMenu.PLAYER_START + 27, 0, ClickType.QUICK_MOVE, player);
        check(account.balance() == 140 * 16 && account.discoveries().equals(List.of(FRAG, DIRT)), "Shift or discovery failed");
        player.getInventory().setItem(9, new ItemStack(Items.BARRIER, 1));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(player.getInventory().getItem(9).is(Items.BARRIER) && account.balance() == 140 * 16, "Invalid item was consumed");
        test.setBlock(POS, Blocks.AIR);
        check(!menu.stillValid(player) && !second.stillValid(player), "Removed machine still accessible");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void catalogNavigationAndPersonalBalance(GameTestHelper test) {
        var machine = machine(test);
        var secondPos = POS.east(2);
        test.setBlock(secondPos, Tmu.TRANSMUTER.get());
        var terminal = (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(secondPos));
        var first = nearbyPlayer(test, machine);
        var second = nearbyPlayer(test, machine);
        var account = machine.openAccount(first);
        var separate = machine.openAccount(second);
        account.deposit(new ItemStack(Items.DIRT));
        account.deposit(new ItemStack(Tmu.FRAGMENTITE.get()));
        var main = (TmuMenu) machine.createMenu(17, first.getInventory(), first);
        var other = (TmuMenu) machine.createMenu(17, second.getInventory(), second);
        var next = (TmuMenu) terminal.createMenu(17, first.getInventory(), first);
        var held = new ItemStack(Items.BARRIER, 3);
        main.setCarried(held);

        check(account == terminal.openAccount(first) && account != separate && separate.balance() == 0,
                "Terminal did not bind balances to the player UUID");
        check(!submit(main, first, 1, Packets.Action.ORDER, DIRT, 5), "Order without confirmed selection");
        check(submit(main, first, 2, Packets.Action.OPEN_CATALOG, null, 0), "Catalog did not open");
        check(!main.getSlot(0).isActive() && !main.getSlot(5).isActive() && main.getSlot(6).isActive(),
                "Catalog must hide only machine slots");
        check(main.getCarried() == held && main.getCarried().getCount() == 3, "Navigation changed carried stack");
        first.getInventory().setItem(9, new ItemStack(Items.DIRT, 8));
        main.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, first);
        check(first.getInventory().getItem(0).getCount() == 8 && account.balance() == 51 * 16,
                "Catalog shift-click transmuted instead of moving inventory stack");
        check(!submit(main, first, 3, Packets.Action.SELECT, Tmu.id("unknown"), 0), "Undiscovered selection accepted");
        check(account.selection() == null && main.getSlot(0).isActive(), "Invalid selection modified or trapped the menu");
        check(submit(main, first, 4, Packets.Action.OPEN_CATALOG, null, 0)
                && submit(main, first, 5, Packets.Action.TOGGLE_FAVORITE, FRAG, 0)
                && submit(main, first, 6, Packets.Action.SELECT, DIRT, 0), "Catalog actions failed");
        check(terminal.openAccount(first).isFavorite(FRAG) && separate.discoveries().isEmpty()
                && separate.selection() == null && !separate.isFavorite(FRAG), "Personal catalog leaked to a second player");
        check(submit(other, second, 1, Packets.Action.OPEN_CATALOG, null, 0)
                && submit(other, second, 2, Packets.Action.BACK, null, 0), "Returning from catalog failed");
        check(account.selection().equals(DIRT) && main.getSlot(0).isActive(), "Confirmation or back changed the selection");

        check(!other.handle(new Packets.Request(17, main.session(), 3, Packets.Action.ORDER, DIRT, 5), second),
                "Another menu accepted a request with a reused container id");
        check(!submit(other, second, 3, Packets.Action.ORDER, DIRT, 5), "One player spent another's balance");
        check(!submit(next, first, 1, Packets.Action.ORDER, DIRT, 255), "Unknown quantity accepted");
        check(submit(next, first, 2, Packets.Action.ORDER, DIRT, 4), "Selection did not follow player to second terminal");
        check(!submit(next, first, 2, Packets.Action.ORDER, DIRT, 4), "Replayed request executed twice");
        check(submit(main, first, 7, Packets.Action.ORDER, DIRT, 5), "Maximum order failed");
        check(!submit(next, first, 3, Packets.Action.ORDER, DIRT, 5), "Two menus spent the same balance");
        check(next.getSlot(1).getItem().getCount() == 51 && account.balance() == 0
                && other.getSlot(1).getItem().isEmpty(), "Outputs did not follow the player's wallet");
        check(main.getCarried() == held, "Orders changed cursor inventory");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void balanceCycleAndPacketRoundTrip(GameTestHelper test) {
        int[] values = {0, 250, 500, 750, 999, 1000, 1001, 1250, 1850, 2000, 2500};
        float[] expected = {0, .25f, .5f, .75f, .999f, 1, .001f, .25f, .85f, 1, .5f};
        for (int i = 0; i < values.length; i++) {
            check(Math.abs(BalanceCycle.fill(values[i] * 16L) - expected[i]) < .00001f, "Wrong balance cycle fill");
        }
        check(BalanceCycle.index(16000) == 0 && BalanceCycle.index(16001) == 1, "Exact thousand must finish its cycle");
        check(BalanceCycle.fill(Long.MAX_VALUE) > 0 && BalanceCycle.fill(Long.MAX_VALUE) <= 1,
                "Large balance overflow");
        var id = java.util.UUID.randomUUID();
        var snapshot = new Packets.Snapshot(4, id, Long.MAX_VALUE, DIRT, 3, List.of(new Packets.Entry(DIRT, 16, true)));
        var request = new Packets.Request(4, id, 3, Packets.Action.ORDER, DIRT, 5);
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            snapshot.write(buffer);
            check(snapshot.equals(Packets.Snapshot.read(buffer)), "Snapshot lost balance, selection or catalog");
            request.write(buffer);
            check(request.equals(Packets.Request.read(buffer)), "Request lost session, selection or amount");
        } finally {
            buffer.release();
        }
        test.succeed();
    }

    private static net.minecraft.world.entity.player.Player nearbyPlayer(GameTestHelper test, TmuEntity entity) {
        var player = test.makeMockPlayer();
        var pos = entity.getBlockPos();
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        return player;
    }

    private static boolean submit(TmuMenu menu, net.minecraft.world.entity.player.Player player, long sequence,
                                  Packets.Action action, ResourceLocation item, int quantity) {
        return menu.handle(new Packets.Request(menu.containerId, menu.session(), sequence, action, item, quantity), player);
    }

    @GameTest(template = "empty")
    public static void outputCapacityAndPenalty(GameTestHelper test) {
        var account = new TmuAccount(() -> {});
        check(account.produce(DIRT, 5) == 0, "Undiscovered item minted");
        account.deposit(new ItemStack(Items.DIRT));
        ItemStack fragments = new ItemStack(Tmu.FRAGMENTITE.get(), 20);
        account.deposit(fragments);
        check(account.produce(DIRT, 5) == 320 && account.balance() == 681 * 16, "All or total cost incorrect");
        for (int i = 0; i < 5; i++) check(account.output().getItem(i).getCount() == 64, "Incomplete output");
        check(account.produce(FRAG, 0) == 0 && account.balance() == 681 * 16, "Full output consumed balance");
        var returned = account.output().removeItem(0, 1);
        check(Prices.generated(returned) && account.deposit(returned) && account.balance() == 681 * 16 + 12, "75% return failed");
        check(account.produce(DIRT, 4) == 1 && account.output().getItem(0).getCount() == 64, "Compatible stack wasn't filled");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void nonStackableAndQuantities(GameTestHelper test) {
        var account = new TmuAccount(() -> {});
        account.deposit(new ItemStack(Items.SADDLE));
        account.deposit(new ItemStack(Tmu.FRAGMENTITE.get(), 64));
        account.deposit(new ItemStack(Items.DIAMOND, 12));
        check(account.produce(new ResourceLocation("minecraft", "saddle"), 5) == 5, "Non-stackable limit");
        for (int i = 0; i < 5; i++) {
            check(account.output().getItem(i).getCount() == 1, "Non-stackable stack larger than one");
            account.output().removeItemNoUpdate(i);
        }
        for (int button = 0; button < 5; button++) {
            check(account.produce(FRAG, button) == TmuMenu.QUANTITIES[button], "Incorrect button quantity");
        }
        check(account.output().getItem(0).getCount() == 64 && account.output().getItem(1).getCount() == 27,
                "Existing compatible stack must be filled first");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void persistenceAndLegacyMigration(GameTestHelper test) {
        var terminal = machine(test);
        var old = new TmuAccount(() -> {});
        old.deposit(new ItemStack(Items.DIRT, 21));
        old.deposit(new ItemStack(Tmu.FRAGMENTITE.get(), 5));
        old.produce(FRAG, 0);
        check(old.select(FRAG) && old.toggleFavorite(DIRT), "Could not prepare a 1.3.0 save");
        var legacy = old.save(new net.minecraft.nbt.CompoundTag());
        legacy.putString("LegacySource", java.util.UUID.randomUUID().toString());
        terminal.load(legacy);
        var drops = Block.getDrops(terminal.getBlockState(), test.getLevel(), terminal.getBlockPos(), terminal);
        check(drops.size() == 1 && drops.get(0).is(Tmu.BLOCK_ITEM.get()), "Expected one legacy block drop");

        var player = nearbyPlayer(test, terminal);
        var other = nearbyPlayer(test, terminal);
        long balance = old.balance();
        var account = terminal.openAccount(player);
        check(account.balance() == balance && account.discoveries().equals(List.of(DIRT, FRAG))
                && FRAG.equals(account.selection()) && account.isFavorite(DIRT)
                && Prices.generated(account.output().getItem(0)), "Migration lost 1.3.0 data");
        check(terminal.openAccount(other).balance() == 0 && terminal.openAccount(player).balance() == balance,
                "Two opens credited the same legacy data twice");

        test.setBlock(POS, Blocks.AIR);
        var second = POS.east(2);
        test.setBlock(second, Tmu.TRANSMUTER.get());
        var placed = (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(second));
        check(net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(test.getLevel(), player, placed.getBlockPos(), drops.get(0)),
                "Block item could not restore a pending migration");
        placed.placedFromItem();
        check(placed.openAccount(other).balance() == 0 && placed.openAccount(player).balance() == balance,
                "Moving the legacy block allowed a duplicate transfer");

        var menu = (TmuMenu) placed.createMenu(18, player.getInventory(), player);
        check(!submit(menu, player, 1, Packets.Action.SET_CATALOG_ORDER, null, 3)
                && submit(menu, player, 2, Packets.Action.OPEN_CATALOG, null, 0)
                && !submit(menu, player, 3, Packets.Action.SET_CATALOG_ORDER, null, 255)
                && submit(menu, player, 4, Packets.Action.SET_CATALOG_ORDER, null, 3)
                && placed.openAccount(other).catalogOrder() == 0, "Catalog order was not private and validated");
        var world = TmuPlayerData.get(test.getLevel());
        var disk = world.save(new net.minecraft.nbt.CompoundTag());
        var reloaded = TmuPlayerData.load(disk);
        var saved = reloaded.account(player.getUUID());
        check(saved.balance() == balance && saved.discoveries().equals(List.of(DIRT, FRAG))
                && FRAG.equals(saved.selection()) && saved.isFavorite(DIRT) && saved.catalogOrder() == 3
                && Prices.generated(saved.output().getItem(0)), "Player data did not survive reload");
        String receipt = drops.get(0).getTag().getCompound("BlockEntityTag").getString("LegacySource");
        check(!receipt.isEmpty() && reloaded.claim(receipt, old, other.getUUID())
                && reloaded.account(other.getUUID()).balance() == 0, "Migration receipt did not survive reload");

        for (int i = 0; i < TmuAccount.OUTPUTS; i++) saved.output().setItem(i, new ItemStack(Items.DIRT, 64));
        check(!reloaded.claim("full", old, player.getUUID()) && saved.balance() == balance,
                "Partial migration credited a block with full outputs");
        saved.output().setItem(0, ItemStack.EMPTY);
        check(reloaded.claim("full", old, player.getUUID()) && saved.balance() == balance * 2,
                "Pending migration could not retry");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void antiLaundering(GameTestHelper test) {
        var recipes = test.getLevel().getRecipeManager();
        var log = new ItemStack(Items.OAK_LOG);
        var recipeInput = new net.minecraft.world.inventory.CraftingContainer(
                new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
                    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) { return true; }
                    @Override public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int slot) {
                        return ItemStack.EMPTY;
                    }
                }, 2, 2);
        recipeInput.setItem(0, log);
        check(recipes.getRecipeFor(RecipeType.CRAFTING, recipeInput, test.getLevel()).isPresent(), "Baseline crafting unavailable");
        log.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        check(recipes.getRecipeFor(RecipeType.CRAFTING, recipeInput, test.getLevel()).isEmpty(), "Generated log launders into planks");

        var ore = new ItemStack(Items.RAW_IRON);
        var furnace = new SimpleContainer(ore);
        check(recipes.getRecipeFor(RecipeType.SMELTING, furnace, test.getLevel(), null).isPresent(), "Baseline smelting unavailable");
        ore.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        check(recipes.getRecipeFor(RecipeType.SMELTING, furnace, test.getLevel(), null).isEmpty(), "Cached smelting laundered ore");

        var emerald = new ItemStack(Items.EMERALD);
        var offer = new MerchantOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.BREAD), 12, 0, .1f);
        check(offer.satisfiedBy(emerald, ItemStack.EMPTY), "Baseline trade unavailable");
        emerald.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        check(!offer.satisfiedBy(emerald, ItemStack.EMPTY), "Generated currency accepted");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void priceAndCatalogRules(GameTestHelper test) {
        int[][] cases = {{1,1},{8,8},{32,30},{64,65},{128,130},{256,255},{1024,1025},{8192,8190}};
        for (int[] row : cases) check(Prices.quantize(BigDecimal.valueOf(row[0])) == row[1] * 16, "Bad rounding");
        check(Prices.quantize(new BigDecimal("12.5")) == 15 * 16 && Prices.price(FRAG) == 50 * 16, "Bad tie or fragment price");
        check(Prices.quantize(new BigDecimal("1.75")) == 28 && Prices.quantize(new BigDecimal("1.3")) == 0,
                "Fractional recipe prices must be represented exactly or excluded");
        var entries = List.of(new Packets.Entry(FRAG, 800, false), new Packets.Entry(DIRT, 16, false),
                new Packets.Entry(Tmu.id("emerald"), 480, false));
        var names = java.util.Map.of(FRAG, "Fragmentita", DIRT, "Terra", Tmu.id("emerald"), "Âmbar");
        var locale = Locale.forLanguageTag("pt-BR");
        for (int sort = 0; sort < 3; sort++) {
            var low = Catalog.view(entries, "", sort, true, locale, entry -> names.get(entry.id()));
            var high = Catalog.view(entries, "", sort, false, locale, entry -> names.get(entry.id()));
            check(low.get(0).id().equals(List.of(Tmu.id("emerald"), DIRT, FRAG).get(sort))
                    && low.get(0).equals(high.get(2)), "Catalog sort or direction incorrect");
        }
        var ties = List.of(new Packets.Entry(FRAG, 16, false), new Packets.Entry(DIRT, 16, false));
        check(Catalog.view(ties, "", 1, false, locale, entry -> names.get(entry.id())).equals(ties),
                "Changing direction disturbed equal-cost discovery order");
        var matching = Catalog.view(entries, "ambar", 0, true, locale, entry -> names.get(entry.id()));
        check(matching.size() == 1 && matching.get(0).id().equals(Tmu.id("emerald")), "Translated search failed");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void favoriteMenuAndOrdering(GameTestHelper test) {
        var entity = machine(test);
        var player = nearbyPlayer(test, entity);
        var account = entity.openAccount(player);
        var menu = (TmuMenu) entity.createMenu(11, player.getInventory(), player);
        account.deposit(new ItemStack(Items.DIRT));
        account.select(DIRT);
        long balance = account.balance();

        check(!submit(menu, player, 1, Packets.Action.TOGGLE_FAVORITE, DIRT, 0),
                "Favorite accepted outside the catalog");
        check(submit(menu, player, 2, Packets.Action.OPEN_CATALOG, null, 0), "Cannot open catalog");
        check(!submit(menu, player, 3, Packets.Action.TOGGLE_FAVORITE, FRAG, 0) && !account.isFavorite(FRAG),
                "Undiscovered item could be marked");
        check(submit(menu, player, 4, Packets.Action.TOGGLE_FAVORITE, DIRT, 0) && account.isFavorite(DIRT),
                "A discovered item could not be marked");
        check(!submit(menu, player, 4, Packets.Action.TOGGLE_FAVORITE, DIRT, 0) && account.isFavorite(DIRT),
                "Replayed click changed the favorite twice");

        var second = POS.east(2);
        test.setBlock(second, Tmu.TRANSMUTER.get());
        var other = (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(second));
        check(other.openAccount(player).isFavorite(DIRT), "Favorite did not follow the player to a second terminal");
        check(submit(menu, player, 5, Packets.Action.TOGGLE_FAVORITE, DIRT, 0) && !account.isFavorite(DIRT),
                "Second click did not clear the favorite");
        check(account.balance() == balance && DIRT.equals(account.selection()) && account.output().isEmpty(),
                "Favorites altered the trade or selected item");

        var apple = new Packets.Entry(new ResourceLocation("minecraft", "apple"), 20, true);
        var gold = new Packets.Entry(new ResourceLocation("minecraft", "gold_ingot"), 90, false);
        var dirt = new Packets.Entry(DIRT, 10, false);
        var iron = new Packets.Entry(new ResourceLocation("minecraft", "iron_ingot"), 30, true);
        var entries = List.of(gold, dirt, iron, apple);
        var names = java.util.Map.of(apple.id(), "Maçã", gold.id(), "Barra de ouro", dirt.id(), "Terra", iron.id(), "Barra de ferro");
        var locale = Locale.forLanguageTag("pt-BR");
        var ascending = List.of(List.of(iron, apple, gold, dirt), List.of(apple, iron, dirt, gold), List.of(iron, apple, gold, dirt));
        var descending = List.of(List.of(apple, iron, dirt, gold), List.of(iron, apple, gold, dirt), List.of(apple, iron, dirt, gold));
        for (int sort = 0; sort < ascending.size(); sort++) {
            check(Catalog.view(entries, "", sort, true, locale, entry -> names.get(entry.id())).equals(ascending.get(sort)),
                    "Favorites lost priority or ordering in ascending mode");
            check(Catalog.view(entries, "", sort, false, locale, entry -> names.get(entry.id())).equals(descending.get(sort)),
                    "Favorites lost priority or ordering in descending mode");
        }
        check(Catalog.view(entries, "barra", 1, false, locale, entry -> names.get(entry.id())).equals(List.of(iron, gold)),
                "Favorite priority did not survive filtering");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void entryPricesAndMetadata(GameTestHelper test) {
        var entity = machine(test);
        var player = nearbyPlayer(test, entity);
        var account = entity.openAccount(player);
        var menu = (TmuMenu) entity.createMenu(1, player.getInventory(), player);

        menu.setCarried(new ItemStack(Items.BUCKET, 2));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(menu.getCarried().isEmpty() && menu.getSlot(0).getItem().isEmpty() && account.balance() == 1540 * 16,
                "Empty buckets were not deposited");
        player.getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 3));
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(player.getInventory().getItem(9).isEmpty() && account.balance() == (1540 + 765) * 16,
                "Raw iron was not credited separately");
        check(account.deposit(new ItemStack(Items.GRASS_BLOCK)) && account.balance() == (1540 + 765 + 2) * 16,
                "Grass was not credited separately");

        var shield = new ItemStack(Items.SHIELD);
        check(Prices.redemption(shield) == 305 * 16, "Undamaged shield has the wrong price");
        shield.setDamageValue(shield.getMaxDamage() / 2);
        long half = Prices.redemption(shield);
        check(half == 2440 && account.deposit(shield), "Wear was not reflected in the shield's redemption");
        var marked = new ItemStack(Items.SHIELD);
        marked.setDamageValue(marked.getMaxDamage() / 2);
        marked.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        check(Prices.redemption(marked) == half * 3 / 4, "Loss of value for wear and provenance did not compose");
        check(account.deposit(marked), "Generated shield with normal durability metadata was refused");

        var decorated = new ItemStack(Items.SHIELD);
        decorated.enchant(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING, 1);
        player.getInventory().setItem(9, decorated);
        menu.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
        check(player.getInventory().getItem(9) == decorated, "Enchanted shield was lost");
        var water = new ItemStack(Items.WATER_BUCKET);
        menu.setCarried(water);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(menu.getCarried() == water && Prices.redemption(water, 1600) == 0, "Filled bucket lost its contents");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void tooltipAndCustomPrices(GameTestHelper test) {
        var overrides = com.google.gson.JsonParser.parseString("""
                {"minecraft:iron_ingot":300,"minecraft:dirt":0,"tmu:fragmentite":999}
                """).getAsJsonObject();
        var table = new java.util.HashMap<net.minecraft.world.item.Item, BigDecimal>();
        Prices.applyOverrides(overrides, table);
        check(table.get(Items.IRON_INGOT).intValueExact() == 300 && table.get(Items.DIRT).signum() == 0
                && !table.containsKey(Tmu.FRAGMENTITE.get()), "Custom price or fixed Fragmentite rule failed");

        var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        var original = net.minecraft.network.chat.Component.literal("Original");
        lines.add(original);
        var sample = new ItemStack(Items.DIAMOND, 64);
        sample.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        long cost = Prices.price(new ResourceLocation("minecraft", "diamond"));
        var locale = Locale.forLanguageTag("pt-BR");
        PriceTooltip.append(lines, sample, cost, locale);
        PriceTooltip.append(lines, sample, cost, locale);
        check(lines.size() == 4 && lines.get(0) == original, "Tooltip text was duplicated or replaced");
        var price = (net.minecraft.network.chat.contents.TranslatableContents) lines.get(1).getContents();
        var returned = (net.minecraft.network.chat.contents.TranslatableContents) lines.get(2).getContents();
        var value = (net.minecraft.network.chat.Component) price.getArgs()[0];
        check(price.getKey().equals("tooltip.tmu.value") && lines.get(1).getStyle().getColor().getValue() == 0xD45CFF
                && value.getStyle().getColor().getValue() == 0xFFE22E, "Tooltip label and amount lost their separate colors");
        check(value.getString().equals("8.190") && returned.getArgs()[0].equals("6.142,5")
                && Prices.redemption(sample) == 98280, "Tooltip diverged from the server or showed a stack total");

        lines.clear();
        lines.add(original);
        PriceTooltip.append(lines, new ItemStack(Items.SHIELD), 305 * 16L, locale);
        check(lines.size() == 2 && lines.get(0) == original
                && ((net.minecraft.network.chat.Component) ((net.minecraft.network.chat.contents.TranslatableContents)
                lines.get(1).getContents()).getArgs()[0]).getString().equals("305"),
                "Non-stackable item did not show its unit value");

        var sheet = new Packets.PriceSheet(Prices.table());
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            sheet.write(buffer);
            check(sheet.equals(Packets.PriceSheet.read(buffer)), "Global prices did not round-trip");
        } finally {
            buffer.release();
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void horizontalFacing(GameTestHelper test) {
        var entity = machine(test);
        var pos = entity.getBlockPos();
        var player = nearbyPlayer(test, entity);
        var block = Tmu.TRANSMUTER.get();
        check(block.defaultBlockState().getValue(TmuBlock.FACING) == net.minecraft.core.Direction.NORTH,
                "Existing blocks must retain the north-facing default");
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            player.setYRot(direction.toYRot());
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                    net.minecraft.core.Direction.UP, pos, false);
            var context = new net.minecraft.world.item.context.BlockPlaceContext(player,
                    net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(block), hit);
            var placed = block.getStateForPlacement(context);
            check(placed.getValue(TmuBlock.FACING) == direction.getOpposite(), "Front does not face the placing player");
            check(placed.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90).getValue(TmuBlock.FACING)
                    == direction.getOpposite().getClockWise(), "Structure rotation lost the front");
            check(placed.getCollisionShape(test.getLevel(), pos).bounds().maxY == .75, "Facing changed the collision");
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void economyAudit(GameTestHelper test) throws java.io.IOException {
        var ids = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKeys().stream()
                .sorted().toList();
        var references = Prices.seedReferences();
        var vanilla = Prices.vanillaReferences();
        var live = ProjectEPrices.read();
        var upstream = new java.util.TreeMap<String, Long>();
        var account = new TmuAccount(() -> {});
        var rows = new java.util.ArrayList<String>();
        rows.add("item\temc_referencia\tvalor_tmu\ttestado");
        for (var id : ids) {
            var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(id);
            Long emc = live.get(item);
            if (emc != null) upstream.put(id.toString(), emc);
            BigDecimal reference = references.get(item);
            if (reference == null) reference = emc == null ? vanilla.get(item) : BigDecimal.valueOf(emc);
            if (reference != null && reference.signum() > 0 && !id.equals(FRAG)) {
                check(Prices.price(id) == Prices.quantize(reference), "EMC reference missing or rounded incorrectly: " + id);
            }
            long price = Prices.price(id);
            String label = id + "\t" + (reference == null ? "" : reference.toPlainString()) + "\t";
            if (price == 0) {
                rows.add(label + "\tsem preço");
                continue;
            }
            var stack = new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(id));
            if (stack.getItem().getCraftingRemainingItem() == Items.BUCKET) {
                check(!account.canDeposit(stack), "Priced filled bucket can lose its contents: " + id);
                rows.add(label + Prices.format(price, Locale.ROOT) + "\tbalde com conteúdo");
            } else if (!stack.serializeNBT().getCompound("ForgeCaps").isEmpty()) {
                check(!account.canDeposit(stack), "Priced item can lose its Forge capability data: " + id);
                rows.add(label + Prices.format(price, Locale.ROOT) + "\tdados Forge armazenados");
            } else if (!Prices.supportedStack(stack)) {
                check(!account.canDeposit(stack), "Priced item can lose unaccounted NBT: " + id);
                rows.add(label + Prices.format(price, Locale.ROOT) + "\tNBT especial no item padrão");
            } else {
                var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
                PriceTooltip.append(lines, stack, price, Locale.ROOT);
                check(lines.size() == 1, "Priced item lost its tooltip or displays unavailable: " + id);
                long before = account.balance();
                check(account.deposit(stack) && stack.isEmpty() && account.balance() - before == price,
                        "Priced default item could not be deposited at full value: " + id);
                rows.add(label + Prices.format(price, Locale.ROOT) + "\tcomercializável");
            }
        }
        java.nio.file.Files.write(java.nio.file.Path.of("economia-tmu.tsv"), rows, java.nio.charset.StandardCharsets.UTF_8);
        if (!upstream.isEmpty()) {
            java.nio.file.Files.writeString(java.nio.file.Path.of("projecte-emc.json"),
                    new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(upstream));
        }
        test.succeed();
    }

    private static TmuEntity machine(GameTestHelper test) {
        test.setBlock(POS, Tmu.TRANSMUTER.get());
        return (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(POS));
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new net.minecraft.gametest.framework.GameTestAssertException(message);
    }
}
