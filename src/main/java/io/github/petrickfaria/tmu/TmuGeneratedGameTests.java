package io.github.petrickfaria.tmu;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Tmu.ID)
@PrefixGameTestTemplate(false)
public final class TmuGeneratedGameTests {
    private static final BlockPos POS = new BlockPos(2, 1, 2);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private TmuGeneratedGameTests() {}

    @GameTest(template = "empty")
    public static void generatedChestOpensAndConnects(GameTestHelper test) {
        var player = player(test);
        var chest = generated(Items.CHEST, 2);
        place(test, player, POS, chest);
        test.assertBlockPresent(Blocks.CHEST, POS);
        require(chest.getCount() == 1, "Chest placement did not consume exactly one item");

        // Open the chest while still holding the other generated chest.
        interact(test, player, POS, Direction.UP, chest);
        require(player.containerMenu instanceof ChestMenu menu && menu.getContainer().getContainerSize() == 27,
                "Generated stack blocked opening the single chest");
        player.closeContainer();

        place(test, player, POS.east(), chest);
        require(chest.isEmpty(), "Second chest was not consumed");
        interact(test, player, POS, Direction.UP, ItemStack.EMPTY);
        require(player.containerMenu instanceof ChestMenu, "Double chest did not open");
        var menu = (ChestMenu) player.containerMenu;
        require(menu.getContainer().getContainerSize() == 54, "Adjacent generated chests did not connect");

        menu.setCarried(generated(Items.ARROW, 7));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var arrows = menu.getSlot(0).getItem();
        require(menu.getCarried().isEmpty() && arrows.is(Items.ARROW) && arrows.getCount() == 7,
                "Chest inventory did not store the stack");
        player.closeContainer();
        var level = test.getLevel();
        var first = (Container) level.getBlockEntity(test.absolutePos(POS));
        var hopperPosRelative = first.getItem(0) == arrows ? POS.below() : POS.east().below();
        var hopperPos = test.absolutePos(hopperPosRelative);
        test.setBlock(hopperPosRelative, Blocks.HOPPER);
        var hopper = (HopperBlockEntity) level.getBlockEntity(hopperPos);
        HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
        require(hopper.getItem(0).is(Items.ARROW) && Prices.generated(hopper.getItem(0))
                && hopper.getItem(0).getCount() == 1 && arrows.getCount() == 6, "Hopper pull lost provenance or duplicated arrows");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedFurnaceProcessesGeneratedInputs(GameTestHelper test) {
        var player = player(test);
        var furnace = generated(Items.FURNACE, 1);
        place(test, player, POS, furnace);
        test.assertBlockPresent(Blocks.FURNACE, POS);
        require(furnace.isEmpty(), "Furnace placement did not consume its item");

        var coal = generated(Items.COAL, 1);
        interact(test, player, POS, Direction.UP, coal);
        require(player.containerMenu instanceof FurnaceMenu, "Generated fuel blocked opening the furnace");
        var menu = (FurnaceMenu) player.containerMenu;
        var ore = generated(Items.RAW_IRON, 1);
        require(menu.getSlot(0).mayPlace(ore) && menu.getSlot(1).mayPlace(coal),
                "Furnace rejected generated ore or fuel");
        menu.getSlot(0).set(ore);
        player.setItemInHand(HAND, ItemStack.EMPTY);
        menu.getSlot(1).set(coal);
        var level = test.getLevel();
        var pos = test.absolutePos(POS);
        var entity = (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
        for (int tick = 0; tick < 210; tick++) {
            AbstractFurnaceBlockEntity.serverTick(level, pos, level.getBlockState(pos), entity);
        }
        require(entity.getItem(0).isEmpty() && entity.getItem(1).isEmpty()
                && entity.getItem(2).is(Items.IRON_INGOT) && entity.getItem(2).getCount() == 1,
                "Generated ingredients did not smelt into exactly one ingot");
        player.closeContainer();
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedFunctionalBlocksPlace(GameTestHelper test) {
        var player = player(test);
        for (Item item : List.of(Items.BLAST_FURNACE, Items.SMOKER, Items.HOPPER, Items.DROPPER, Items.DISPENSER,
                Items.PISTON, Items.STICKY_PISTON, Items.OBSERVER, Items.CRAFTING_TABLE, Items.BARREL, Items.ANVIL,
                Items.ENCHANTING_TABLE, Items.CARTOGRAPHY_TABLE, Items.SMITHING_TABLE, Items.BREWING_STAND,
                Items.SHULKER_BOX)) {
            var stack = generated(item, 1);
            place(test, player, POS, stack);
            test.assertBlockPresent(Block.byItem(item), POS);
            require(stack.isEmpty(), "Functional block placement did not consume one " + item);
            test.setBlock(POS, Blocks.AIR);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedMaterialsWorkInVanillaStations(GameTestHelper test) {
        var player = player(test);
        test.setBlock(POS, Blocks.CRAFTING_TABLE);
        var log = generated(Items.OAK_LOG, 1);
        interact(test, player, POS, Direction.UP, log);
        require(player.containerMenu instanceof CraftingMenu, "Crafting table did not open");
        var menu = (CraftingMenu) player.containerMenu;
        player.setItemInHand(HAND, ItemStack.EMPTY);
        menu.setCarried(log);
        menu.clicked(1, 0, ClickType.PICKUP, player);
        require(menu.getSlot(0).getItem().is(Items.OAK_PLANKS), "Crafting rejected a generated log");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        require(menu.getSlot(1).getItem().isEmpty() && menu.getCarried().is(Items.OAK_PLANKS)
                && menu.getCarried().getCount() == 4, "Crafting did not consume one log for exactly four planks");
        menu.setCarried(ItemStack.EMPTY);
        player.closeContainer();

        var currency = generated(Items.EMERALD, 2);
        var offer = new MerchantOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.BREAD), 12, 0, .1f);
        require(offer.take(currency, ItemStack.EMPTY) && currency.getCount() == 1 && Prices.generated(currency),
                "Vanilla merchant rejected marked currency or consumed the wrong amount");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void markedShulkerRemainsAContainer(GameTestHelper test) {
        var box = generated(Items.SHULKER_BOX, 1);
        var contents = NonNullList.withSize(27, ItemStack.EMPTY);
        contents.set(4, new ItemStack(Items.DIAMOND, 5));
        BlockItem.setBlockEntityData(box, BlockEntityType.SHULKER_BOX,
                ContainerHelper.saveAllItems(new CompoundTag(), contents));
        place(test, player(test), POS, box);
        test.assertBlockPresent(Blocks.SHULKER_BOX, POS);
        var container = (Container) test.getLevel().getBlockEntity(test.absolutePos(POS));
        require(box.isEmpty() && container.getItem(4).is(Items.DIAMOND) && container.getItem(4).getCount() == 5,
                "Placement changed legitimate shulker inventory data");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedMaterialsBrewAndDispense(GameTestHelper test) {
        var player = player(test);
        place(test, player, POS, generated(Items.BREWING_STAND, 1));
        var level = test.getLevel();
        var pos = test.absolutePos(POS);
        var brewing = (BrewingStandBlockEntity) level.getBlockEntity(pos);
        brewing.setItem(0, marked(PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER)));
        brewing.setItem(3, generated(Items.NETHER_WART, 1));
        brewing.setItem(4, generated(Items.BLAZE_POWDER, 1));
        for (int tick = 0; tick <= 400; tick++) {
            BrewingStandBlockEntity.serverTick(level, pos, level.getBlockState(pos), brewing);
        }
        require(PotionUtils.getPotion(brewing.getItem(0)) == Potions.AWKWARD && brewing.getItem(3).isEmpty()
                && brewing.getItem(4).isEmpty(), "Brewing did not consume generated fuel and ingredients normally");

        var base = POS.west();
        test.setBlock(base, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.NORTH));
        var dispenser = (DispenserBlockEntity) level.getBlockEntity(test.absolutePos(base));
        dispenser.setItem(0, marked(new ItemStack(Items.WATER_BUCKET)));
        test.setBlock(base.west(), Blocks.REDSTONE_BLOCK);
        test.succeedWhen(() -> {
            test.assertBlockPresent(Blocks.WATER, base.north());
            require(dispenser.getItem(0).is(Items.BUCKET) && dispenser.getItem(0).getCount() == 1,
                    "Dispenser did not execute the vanilla bucket action");
        });
    }

    @GameTest(template = "empty")
    public static void generatedEquipmentUsesAndKeepsItsMetadata(GameTestHelper test) {
        var player = player(test);
        var shield = generated(Items.SHIELD, 1);
        use(test, player, shield);
        require(player.isUsingItem() && player.getUseItem() == shield, "Generated shield could not block");
        player.stopUsingItem();

        var bow = generated(Items.BOW, 1);
        bow.setHoverName(Component.literal("TMU GameTest"));
        player.getInventory().setItem(9, generated(Items.ARROW, 2));
        use(test, player, bow);
        bow.releaseUsing(test.getLevel(), player, bow.getUseDuration() - 20);
        require(bow.getDamageValue() == 1 && Prices.generated(bow) && bow.hasCustomHoverName()
                && player.getInventory().getItem(9).getCount() == 1, "Bow shot lost metadata or consumed the wrong amount");
        test.assertEntityPresent(EntityType.ARROW);
        player.stopUsingItem();

        var crossbow = generated(Items.CROSSBOW, 1);
        use(test, player, crossbow);
        crossbow.releaseUsing(test.getLevel(), player, crossbow.getUseDuration() - CrossbowItem.getChargeDuration(crossbow));
        require(CrossbowItem.isCharged(crossbow) && player.getInventory().getItem(9).isEmpty(),
                "Generated crossbow could not load exactly one arrow");
        player.stopUsingItem();
        use(test, player, crossbow);
        require(!CrossbowItem.isCharged(crossbow) && crossbow.getDamageValue() > 0 && Prices.generated(crossbow),
                "Generated crossbow could not fire");

        var armor = generated(Items.IRON_CHESTPLATE, 1);
        armor.enchant(Enchantments.UNBREAKING, 1);
        var tag = armor.getTag().copy();
        use(test, player, armor);
        require(player.getMainHandItem().isEmpty()
                && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE)
                && tag.equals(player.getItemBySlot(EquipmentSlot.CHEST).getTag()), "Equipping changed the armour's metadata");
        var pickaxe = generated(Items.IRON_PICKAXE, 1);
        var target = test.absolutePos(POS);
        test.setBlock(POS, Blocks.STONE);
        player.setItemInHand(HAND, pickaxe);
        require(player.gameMode.destroyBlock(target) && pickaxe.getDamageValue() == 1 && Prices.generated(pickaxe),
                "Generated pickaxe could not mine normally");
        test.assertBlockPresent(Blocks.AIR, POS);
        var sword = generated(Items.IRON_SWORD, 1);
        var targetMob = test.spawn(EntityType.COW, POS);
        sword.hurtEnemy(targetMob, player);
        require(sword.getDamageValue() == 1 && Prices.generated(sword), "Generated sword lost its normal hit durability");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void markedBucketsAndVehiclesUseVanillaActions(GameTestHelper test) {
        var player = player(test);
        var north = test.absolutePos(POS.north(2));
        player.setPos(north.getX() + .5, north.getY(), north.getZ() + .5);
        player.setXRot(45);
        test.setBlock(POS.below(), Blocks.STONE);
        test.setBlock(POS, Blocks.WATER);
        use(test, player, generated(Items.BUCKET, 1));
        require(player.getMainHandItem().is(Items.WATER_BUCKET), "Generated empty bucket could not collect water");
        test.assertBlockPresent(Blocks.AIR, POS);

        // Filled buckets are use fixtures because the normal TMU intake protects their contents.
        use(test, player, marked(new ItemStack(Items.WATER_BUCKET)));
        require(player.getMainHandItem().is(Items.BUCKET), "Marked water bucket did not empty");
        test.assertBlockPresent(Blocks.WATER, POS);
        var boat = generated(Items.OAK_BOAT, 1);
        use(test, player, boat);
        require(boat.isEmpty(), "Boat did not consume its stack on spawn");
        test.assertEntityPresent(EntityType.BOAT);

        test.setBlock(POS, Blocks.AIR);
        use(test, player, marked(new ItemStack(Items.LAVA_BUCKET)));
        require(player.getMainHandItem().is(Items.BUCKET), "Marked lava bucket did not empty");
        test.assertBlockPresent(Blocks.LAVA, POS);
        test.setBlock(POS, Blocks.RAIL);
        var cart = generated(Items.MINECART, 1);
        interact(test, player, POS, Direction.UP, cart);
        require(cart.isEmpty(), "Minecart did not consume its stack on spawn");
        test.assertEntityPresent(EntityType.MINECART);
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedPearlAndMarkedPotionCanBeUsed(GameTestHelper test) {
        var player = player(test);
        var pearl = generated(Items.ENDER_PEARL, 1);
        use(test, player, pearl);
        require(pearl.isEmpty(), "Ender pearl did not consume exactly one item");
        test.assertEntityPresent(EntityType.ENDER_PEARL);

        // Potion variants keep their vanilla effect NBT and are not priced by this test.
        var potion = marked(PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS));
        use(test, player, potion);
        require(player.isUsingItem() && PotionUtils.getPotion(potion) == Potions.SWIFTNESS,
                "Marked potion did not start drinking or lost its variant");
        var bottle = potion.finishUsingItem(test.getLevel(), player);
        require(bottle.is(Items.GLASS_BOTTLE) && potion.isEmpty() && player.hasEffect(MobEffects.MOVEMENT_SPEED),
                "Marked potion did not produce its normal effect and bottle");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void generatedChestReturnRetainsPenaltyAfterSerialization(GameTestHelper test) {
        var stack = generated(Items.CHEST, 2);
        var stored = ItemStack.of(stack.save(new CompoundTag()));
        var copy = stored.split(1);
        var account = new TmuAccount(() -> {});
        var key = ForgeRegistries.ITEMS.getKey(Items.CHEST);
        long value = Prices.price(key);
        require(stored.is(Items.CHEST) && Prices.generated(stored) && Prices.generated(copy),
                "Serializing and splitting lost the item ID or provenance");
        require(account.deposit(copy) && copy.isEmpty() && account.balance() == value * 3 / 4,
                "Returned chest did not credit exactly 75% or was not consumed");
        require(account.deposit(stored) && stored.isEmpty() && account.balance() == value * 3 / 2,
                "Remaining chest did not retain its penalty");
        require(account.deposit(new ItemStack(Items.CHEST)) && account.balance() == value * 5 / 2,
                "Original chest was incorrectly discounted");
        test.succeed();
    }

    private static void use(GameTestHelper test, FakePlayer player, ItemStack stack) {
        player.setItemInHand(HAND, stack);
        require(player.gameMode.useItem(player, test.getLevel(), stack, HAND).consumesAction(),
                "Server right-click failed for " + stack.getItem());
    }

    private static ItemStack marked(ItemStack stack) {
        stack.getOrCreateTag().putBoolean(Prices.GENERATED, true);
        return stack;
    }

    private static ItemStack generated(Item item, int count) {
        var account = new TmuAccount(() -> {});
        ItemStack original = new ItemStack(item, count);
        require(account.deposit(original) && original.isEmpty(), "TMU did not accept original " + item);
        long cost = Prices.price(ForgeRegistries.ITEMS.getKey(item)) * count;
        require(account.balance() == cost, "Original item did not credit full value");
        int ordered = account.produce(ForgeRegistries.ITEMS.getKey(item), 5);
        require(ordered == count && account.balance() == 0, "TMU charged incorrectly for " + item);
        var stack = account.output().getItem(0);
        require(stack.is(item) && Prices.generated(stack), "TMU changed the ID or lost the marker for " + item);
        return stack;
    }

    private static FakePlayer player(GameTestHelper test) {
        var player = new FakePlayer(test.getLevel(), new GameProfile(UUID.randomUUID(), "TmuTest"));
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        var pos = test.absolutePos(POS.north());
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        player.setYRot(0);
        return player;
    }

    private static void place(GameTestHelper test, FakePlayer player, BlockPos pos, ItemStack item) {
        test.setBlock(pos.below(), Blocks.STONE);
        interact(test, player, pos.below(), Direction.UP, item);
    }

    private static void interact(GameTestHelper test, FakePlayer player, BlockPos pos, Direction face, ItemStack stack) {
        player.setItemInHand(HAND, stack);
        var clicked = test.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(clicked), face, clicked, false);
        require(player.gameMode.useItemOn(player, test.getLevel(), stack, HAND, hit).consumesAction(),
                "Server interaction failed at " + pos + " with " + stack.getItem());
    }

    private static void require(boolean result, String message) {
        if (!result) throw new GameTestAssertException(message);
    }
}
