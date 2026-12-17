package io.github.petrickfaria.tmu;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.UUID;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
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
import net.minecraftforge.event.PlayLevelSoundEvent;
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
    public static void arcaneTexturesCoverEveryModelFace(GameTestHelper test) throws IOException {
        var body = readTexture("body");
        var runes = readTexture("runes");
        check(body.getWidth() == 128 && body.getHeight() == 128
                && runes.getWidth() == 128 && runes.getHeight() == 128, "Unexpected Arcane texture dimensions");

        // Box origins and dimensions in the IronGolemModel layer definition.
        int[][] boxes = {{0, 0, 8, 10, 8}, {24, 0, 2, 4, 2}, {0, 40, 18, 12, 11}, {0, 70, 9, 5, 6},
                {60, 21, 4, 30, 6}, {60, 58, 4, 30, 6}, {37, 0, 6, 16, 5}, {60, 0, 6, 16, 5}};
        for (var box : boxes) {
            int u = box[0], v = box[1], width = box[2], height = box[3], depth = box[4];
            check(opaque(body, u + depth, v, 2 * width, depth)
                            && opaque(body, u, v + depth, 2 * (width + depth), height),
                    "Arcane body has a transparent pixel on a mapped face");
        }
        for (var image : new BufferedImage[]{body, runes}) {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int pixel = image.getRGB(x, y);
                    int red = (pixel >>> 16) & 255, green = (pixel >>> 8) & 255, blue = pixel & 255;
                    check((pixel >>> 24) == 0 || (red >= green && green >= blue && blue < 245),
                            "Arcane texture has a visible non-gold pixel at " + x + "," + y);
                }
            }
        }
        test.succeed();
    }

    private static BufferedImage readTexture(String name) throws IOException {
        try (var stream = TmuArcaneGameTests.class.getResourceAsStream(
                "/assets/tmu/textures/entity/arcane_golem/" + name + ".png")) {
            if (stream == null) throw new IOException("Missing Arcane texture " + name);
            return ImageIO.read(stream);
        }
    }

    private static boolean opaque(BufferedImage image, int x, int y, int width, int height) {
        for (int row = y; row < y + height; row++) {
            for (int column = x; column < x + width; column++) {
                if (image.getRGB(column, row) >>> 24 != 255) return false;
            }
        }
        return true;
    }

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
        check(arcane.getMaxHealth() == 500 && arcane.getHealth() == 500
                && arcane.getCustomName().equals(Component.literal("Guardião"))
                && arcane.getYRot() == 37 && arcane.getXRot() == 13 && arcane.position().equals(originalPos)
                && arcane.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner),
                "Transformation lost health, owner, name, position or orientation");
        var tag = new CompoundTag();
        check(arcane.save(tag), "Arcane golem was excluded from saves");
        var reloaded = EntityType.loadEntityRecursive(tag, level, entity -> entity);
        check(reloaded instanceof ArcaneGolem saved && saved.getMaxHealth() == 500
                && saved.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner),
                "Arcane golem or ownership did not survive entity save");

        var target = EntityType.ZOMBIE.create(level);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.setHealth(200);
        var vanilla = EntityType.IRON_GOLEM.create(level);
        check(vanilla.getMaxHealth() == 100 && arcane.getAttributeValue(Attributes.ATTACK_DAMAGE)
                == vanilla.getAttributeValue(Attributes.ATTACK_DAMAGE), "Vanilla or the underlying attack attribute changed");
        for (long seed : new long[]{7, 23, 131}) {
            vanilla.getRandom().setSeed(seed);
            arcane.getRandom().setSeed(seed);
            target.invulnerableTime = 0;
            target.setHealth(200);
            check(vanilla.doHurtTarget(target), "Vanilla melee attack failed");
            float damage = 200 - target.getHealth();
            target.invulnerableTime = 0;
            target.setHealth(200);
            check(arcane.doHurtTarget(target) && 200 - target.getHealth() == damage * 2
                    && arcane.getAttackAnimationTick() == vanilla.getAttackAnimationTick(),
                    "Arcane damage or attack animation diverged from the vanilla roll");
        }
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void woundedLegacyArcaneKeepsItsHealthPercentage(GameTestHelper test) {
        var level = test.getLevel();
        var legacy = Tmu.ARCANE_GOLEM.get().create(level);
        legacy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        legacy.setHealth(370);
        var owner = UUID.randomUUID();
        legacy.getPersistentData().putUUID(ArcaneGolem.CREATOR, owner);
        var oldSave = new CompoundTag();
        check(legacy.save(oldSave), "Could not save the 1.7.0 Arcane Golem fixture");
        var migrated = (ArcaneGolem) EntityType.loadEntityRecursive(oldSave, level, entity -> entity);
        check(migrated.getMaxHealth() == 500 && migrated.getHealth() == 185 && !migrated.isNoAi()
                && migrated.getPersistentData().getUUID(ArcaneGolem.CREATOR).equals(owner),
                "The migration did not preserve health percentage, AI or creator");
        var newSave = new CompoundTag();
        check(migrated.save(newSave), "Could not save the migrated golem");
        var reloaded = (ArcaneGolem) EntityType.loadEntityRecursive(newSave, level, entity -> entity);
        check(reloaded.getMaxHealth() == 500 && reloaded.getHealth() == 185,
                "Loading the migrated entity applied the conversion again");
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void radiusUsesThePhysicalCenter(GameTestHelper test) {
        var terminal = terminal(test, TERMINAL);
        var center = Vec3.atCenterOf(terminal);
        var owner = UUID.randomUUID();
        var wallet = account(test, owner);
        setBalance(wallet, 8 * COST);
        var five = taggedGolem(test, center.add(3, 4, 0), owner);
        var six = taggedGolem(test, center.add(0, 0, -6), owner);
        var seven = taggedGolem(test, center.add(-7, 0, 0), owner);
        var above = taggedGolem(test, center.add(0, 7, 0), owner);
        var diagonalOutside = taggedGolem(test, center.add(-5, 0, 5), owner);
        var heightOutside = taggedGolem(test, center.add(0, 4, 6), owner);
        var slightlyOutside = taggedGolem(test, center.add(0, 0, 7.01), owner);
        ArcaneTransformation.convertNearby(test.getLevel(), terminal);
        check(five.isRemoved() && six.isRemoved() && seven.isRemoved() && above.isRemoved()
                && diagonalOutside.isAlive() && heightOutside.isAlive() && slightlyOutside.isAlive()
                && wallet.balance() == 4 * COST, "The physical-center radius did not match the closed 7-block sphere");
        test.succeed();
    }

    @GameTest(template = "arcane_arena")
    public static void magicalStrikePlaysOnceAndLeavesTheWorldIntact(GameTestHelper test) {
        var level = test.getLevel();
        var terminal = terminal(test, TERMINAL);
        var owner = UUID.randomUUID();
        setBalance(account(test, owner), COST);
        var source = taggedGolem(test, Vec3.atCenterOf(terminal).add(0, 0, -3), owner);
        var impact = source.position().add(0, 1.55, 0);
        var wool = TERMINAL.north(3).below();
        test.setBlock(wool, Blocks.WHITE_WOOL);
        var cow = EntityType.COW.create(level);
        cow.moveTo(impact.x + 1, impact.y, impact.z);
        cow.setNoAi(true);
        check(level.addFreshEntity(cow), "Could not place the bystander");
        var sound = new ThunderHook(test, impact);
        MinecraftForge.EVENT_BUS.register(sound);
        try {
            ArcaneTransformation.convertNearby(level, terminal);
            ArcaneTransformation.convertNearby(level, terminal);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(sound);
        }
        check(sound.calls == 1 && source.isRemoved(), "Transformation did not play exactly one vanilla thunder sound");
        var packet = new Packets.ArcaneStrike(level.dimension().location(), impact, 42);
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            packet.write(buffer);
            check(Packets.ArcaneStrike.read(buffer).equals(packet) && !buffer.isReadable(),
                    "Bolt impact, dimension or path seed were lost in transit");
        } finally {
            buffer.release();
        }
        test.runAfterDelay(12, () -> {
            check(cow.getHealth() == cow.getMaxHealth() && !cow.isOnFire()
                    && level.getBlockState(test.absolutePos(wool)).is(Blocks.WHITE_WOOL)
                    && level.getEntitiesOfClass(LightningBolt.class, scan(terminal)).isEmpty(),
                    "The cosmetic strike damaged a bystander or modified the test terrain");
            test.succeed();
        });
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

    private static IronGolem taggedGolem(GameTestHelper test, Vec3 center, UUID owner) {
        var golem = EntityType.IRON_GOLEM.create(test.getLevel());
        golem.moveTo(center.x, center.y - golem.getBbHeight() / 2.0, center.z);
        golem.setNoAi(true);
        if (owner != null) {
            golem.setPlayerCreated(true);
            golem.getPersistentData().putUUID(ArcaneGolem.CREATOR, owner);
        }
        check(test.getLevel().addFreshEntity(golem), "Could not spawn a test iron golem");
        return golem;
    }

    public static final class ThunderHook {
        private final GameTestHelper test;
        private final Vec3 impact;
        private int calls;

        ThunderHook(GameTestHelper test, Vec3 impact) {
            this.test = test;
            this.impact = impact;
        }

        @SubscribeEvent public void sound(PlayLevelSoundEvent.AtPosition event) {
            if (event.getLevel() == test.getLevel() && event.getSound() == SoundEvents.LIGHTNING_BOLT_THUNDER
                    && event.getPosition().equals(impact)) calls++;
        }
    }

    private static AABB scan(BlockPos terminal) { return new AABB(terminal).inflate(9); }

    private static int arcaneCount(GameTestHelper test, BlockPos terminal) {
        return test.getLevel().getEntitiesOfClass(ArcaneGolem.class, scan(terminal)).size();
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new GameTestAssertException(message);
    }
}
