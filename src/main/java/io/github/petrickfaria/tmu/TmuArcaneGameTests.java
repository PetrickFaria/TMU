package io.github.petrickfaria.tmu;

import java.util.UUID;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Tmu.ID)
@PrefixGameTestTemplate(false)
public final class TmuArcaneGameTests {
    private static final BlockPos TERMINAL = new BlockPos(8, 1, 8);
    private static final long COST = 1_000_000L * Prices.UNITS_PER_TMU;

    private TmuArcaneGameTests() {}

    @GameTest(template = "arcane_arena")
    public static void exactGolemChargeAndCommittedState(GameTestHelper test) {
        var terminal = terminal(test, TERMINAL);
        var level = test.getLevel();
        var owner = UUID.randomUUID();
        var account = account(test, owner);
        var source = taggedGolem(test, Vec3.atCenterOf(terminal).add(0, 0, -3), owner);
        source.setCustomName(Component.literal("Guardião"));
        source.setYRot(37);
        source.setXRot(13);
        var originalPos = source.position();
        setBalance(account, 999_999L * Prices.UNITS_PER_TMU);
        ArcaneTransformation.convertNearby(level, terminal);
        check(source.isAlive() && account.wholeBalance() == 999_999 && arcaneCount(test, terminal) == 0,
                "Insufficient creator balance transformed a golem");
        setBalance(account, COST - 1);
        ArcaneTransformation.convertNearby(level, terminal);
        check(source.isAlive() && account.balance() == COST - 1, "The rounded display overrode exact funds");

        setBalance(account, COST);
        ArcaneTransformation.convertNearby(level, terminal);
        ArcaneTransformation.convertNearby(level, terminal);
        var golems = level.getEntitiesOfClass(ArcaneGolem.class, scan(terminal));
        check(account.balance() == 0 && source.isRemoved() && golems.size() == 1,
                "Exact balance failed to debit once or duplicated a golem");
        var arcane = golems.get(0);
        check(arcane.getMaxHealth() == 1000 && arcane.getHealth() == 1000
                && arcane.getCustomName().equals(Component.literal("Guardião"))
                && arcane.getYRot() == 37 && arcane.getXRot() == 13 && arcane.position().equals(originalPos)
                && arcane.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner),
                "Transformation lost health, owner, name, position or orientation");
        var tag = new CompoundTag();
        check(arcane.save(tag), "Arcane golem was excluded from saves");
        var reloaded = EntityType.loadEntityRecursive(tag, level, entity -> entity);
        check(reloaded instanceof ArcaneGolem saved && saved.getMaxHealth() == 1000
                && saved.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner),
                "Arcane golem or ownership did not survive entity save");

        var target = EntityType.ZOMBIE.create(level);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.setHealth(200);
        check(arcane.doHurtTarget(target), "Inherited arcane melee attack failed");
        float damage = 200 - target.getHealth();
        check(damage >= 37.5f && damage <= 107.5f && (damage - 37.5f) % 5 == 0,
                "The actual damage was not exactly five times a vanilla iron golem roll");
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void nearbyBalancesAreIsolatedAndSpendPerGolem(GameTestHelper test) {
        var level = test.getLevel();
        var terminal = terminal(test, TERMINAL);
        var otherTerminal = terminal(test, TERMINAL.east(2));
        var owner = UUID.randomUUID();
        var rival = UUID.randomUUID();
        var first = account(test, owner);
        var second = account(test, rival);
        setBalance(first, 1_500_000L * Prices.UNITS_PER_TMU + 3);
        setBalance(second, 500_000L * Prices.UNITS_PER_TMU);
        var feet = Vec3.atCenterOf(terminal);
        var robin = taggedGolem(test, feet.add(0, 0, -3), rival);
        var outOfRange = taggedGolem(test, feet.add(5, 5, 0), owner);
        var natural = taggedGolem(test, feet.add(1, 0, -3), null);
        var boundary = taggedGolem(test, feet.add(0, 7, 0), owner);
        ArcaneTransformation.convertNearby(level, terminal);
        check(arcaneCount(test, terminal) == 1 && boundary.isRemoved() && outOfRange.isAlive()
                && robin.isAlive() && natural.isAlive() && first.balance() == 500_000L * Prices.UNITS_PER_TMU + 3
                && second.wholeBalance() == 500_000, "Three-dimensional radius, creator isolation or residual balance failed");

        setBalance(first, 5 * COST);
        for (int i = 0; i < 5; i++) taggedGolem(test, feet.add(i - 2, 0, -3), owner);
        ArcaneTransformation.convertNearby(level, terminal);
        ArcaneTransformation.convertNearby(level, otherTerminal);
        check(arcaneCount(test, terminal) == 6 && first.balance() == 0 && robin.isAlive() && natural.isAlive()
                && second.wholeBalance() == 500_000, "Multiple same-tick golems did not spend individually");
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void failedAndReentrantInsertionCannotDoubleSpend(GameTestHelper test) {
        var level = test.getLevel();
        var terminal = terminal(test, TERMINAL);
        var otherTerminal = terminal(test, TERMINAL.east(2));
        var owner = UUID.randomUUID();
        var wallet = account(test, owner);
        setBalance(wallet, COST);
        var left = taggedGolem(test, Vec3.atCenterOf(terminal).add(-1, 0, -3), owner);
        var right = taggedGolem(test, Vec3.atCenterOf(terminal).add(1, 0, -3), owner);
        var rejection = new SpawnHook(owner, event -> event.setCanceled(true));
        MinecraftForge.EVENT_BUS.register(rejection);
        try {
            ArcaneTransformation.convertNearby(level, terminal);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(rejection);
        }
        check(wallet.balance() == COST && left.isAlive() && right.isAlive() && arcaneCount(test, terminal) == 0,
                "A cancelled spawn consumed TMU or the original iron golem");

        var nested = new SpawnHook(owner, event -> ArcaneTransformation.convertNearby(level, otherTerminal));
        MinecraftForge.EVENT_BUS.register(nested);
        try {
            ArcaneTransformation.convertNearby(level, terminal);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(nested);
        }
        check(nested.calls == 1 && wallet.balance() == 0 && left.isAlive() != right.isAlive()
                && arcaneCount(test, terminal) == 1, "A second terminal spent money already reserved by the first");
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void onlyManualPumpkinPlacementIdentifiesTheCreator(GameTestHelper test) {
        var level = test.getLevel();
        var terminal = terminal(test, TERMINAL);
        var owner = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "GolemBuilder"), null);
        var feet = new BlockPos(6, 1, 4);
        var head = frame(test, feet);
        owner.setPos(head.getX(), head.getY() - 1, head.getZ() - 2);
        var pumpkin = new ItemStack(Items.CARVED_PUMPKIN);
        owner.setItemInHand(InteractionHand.MAIN_HAND, pumpkin);
        var against = head.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(against).add(0, .5, 0), Direction.UP, against, false);
        check(pumpkin.useOn(new UseOnContext(owner, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "The real player BlockItem placement failed");
        var source = level.getEntitiesOfClass(IronGolem.class, new AABB(test.absolutePos(feet))).stream()
                .findFirst().orElseThrow(() -> new GameTestAssertException("Vanilla did not spawn the handmade golem"));
        check(source.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner.getUUID()),
                "Accepted vanilla manual placement did not identify its exact creator");

        var automaticFeet = new BlockPos(10, 1, 4);
        var automaticHead = frame(test, automaticFeet);
        var dispenserStack = new ItemStack(Items.CARVED_PUMPKIN);
        check(dispenserStack.useOn(new DirectionalPlaceContext(level, automaticHead, Direction.NORTH,
                dispenserStack, Direction.UP)).consumesAction(), "Automatic pumpkin placement failed");
        var automated = level.getEntitiesOfClass(IronGolem.class, new AABB(test.absolutePos(automaticFeet))).stream()
                .findFirst().orElseThrow(() -> new GameTestAssertException("Vanilla did not spawn the automated golem"));
        check(automated.isPlayerCreated() && !automated.getPersistentData().hasUUID(ArcaneGolem.CREATOR),
                "A dispenser-style placement was attributed to the nearby player");

        var wallet = account(test, owner.getUUID());
        setBalance(wallet, 2 * COST);
        test.succeedWhen(() -> check(source.isRemoved() && automated.isAlive() && wallet.balance() == COST
                && arcaneCount(test, terminal) == 1, "The actual TMU ticker did not convert just the handmade golem"));
    }

    public static final class SpawnHook {
        private final UUID owner;
        private final Consumer<EntityJoinLevelEvent> action;
        private int calls;

        SpawnHook(UUID owner, Consumer<EntityJoinLevelEvent> action) {
            this.owner = owner;
            this.action = action;
        }

        @SubscribeEvent public void joined(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof ArcaneGolem golem
                    && owner.equals(golem.getPersistentData().getUUID(ArcaneGolem.CREATOR))) {
                calls++;
                action.accept(event);
            }
        }
    }

    private static BlockPos frame(GameTestHelper test, BlockPos feet) {
        test.setBlock(feet, Blocks.IRON_BLOCK);
        test.setBlock(feet.above(), Blocks.IRON_BLOCK);
        test.setBlock(feet.above().east(), Blocks.IRON_BLOCK);
        test.setBlock(feet.above().west(), Blocks.IRON_BLOCK);
        return test.absolutePos(feet.above(2));
    }

    private static BlockPos terminal(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, Tmu.TRANSMUTER.get());
        return test.absolutePos(pos);
    }

    private static TmuAccount account(GameTestHelper test, UUID owner) {
        return TmuPlayerData.get(test.getLevel()).account(owner);
    }

    private static void setBalance(TmuAccount account, long exact) {
        var tag = account.save(new CompoundTag());
        tag.putLong("Balance", exact);
        account.load(tag);
    }

    private static IronGolem taggedGolem(GameTestHelper test, Vec3 feet, UUID owner) {
        var golem = EntityType.IRON_GOLEM.create(test.getLevel());
        golem.moveTo(feet.x, feet.y, feet.z);
        golem.setNoAi(true);
        if (owner != null) {
            golem.setPlayerCreated(true);
            golem.getPersistentData().putUUID(ArcaneGolem.CREATOR, owner);
        }
        check(test.getLevel().addFreshEntity(golem), "Could not spawn a test iron golem");
        return golem;
    }

    private static AABB scan(BlockPos terminal) { return new AABB(terminal).inflate(9); }

    private static int arcaneCount(GameTestHelper test, BlockPos terminal) {
        return test.getLevel().getEntitiesOfClass(ArcaneGolem.class, scan(terminal)).size();
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new GameTestAssertException(message);
    }
}
