package io.github.petrickfaria.tmu;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Tmu.ID)
@PrefixGameTestTemplate(false)
public final class TmuBalanceGameTests {
    private static final ResourceLocation STAIRS = new ResourceLocation("minecraft", "acacia_stairs");
    private static final ResourceLocation DIRT = new ResourceLocation("minecraft", "dirt");

    private TmuBalanceGameTests() {}

    @GameTest(template = "empty")
    public static void crystalBandsDoNotJumpAtThresholds(GameTestHelper test) {
        for (int band = 1; band <= 5; band++) {
            long cutoff = 200_000L * band;
            long below = band == 5 ? cutoff - 1 : cutoff;
            long above = below + 1;
            var first = new CrystalMotion();
            var second = new CrystalMotion();
            first.setBalance(below);
            second.setBalance(above);
            for (int i = 0; i < 50; i++) {
                first.tick();
                second.tick();
            }
            check(CrystalMotion.stage(below) == band && CrystalMotion.stage(above) == band + 1
                    && second.intensity(1) > first.intensity(1)
                    && second.intensity(1) - first.intensity(1) < .00001,
                    "Crystal had the wrong band or a visual jump at " + cutoff);
        }
        check(CrystalMotion.stage(0) == 0 && CrystalMotion.stage(1) == 1 && CrystalMotion.stage(Long.MAX_VALUE) == 6,
                "Crystal did not cover exactly the intended stages");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void wholeTmuReturns(GameTestHelper test) {
        int[][] cases = {{4, 3}, {10, 8}, {50, 38}, {105, 79}, {255, 191}, {1025, 769}, {4095, 3071}, {8190, 6143}};
        for (int[] pair : cases) {
            long exact = Prices.redemption(marked(STAIRS, 1), pair[0] * 16L);
            check(exact == pair[0] * 12L && Prices.wholeTmu(exact) == pair[1],
                    "Incorrect 75% half-up result for " + pair[0]);
        }
        check(Prices.wholeTmu(Long.MAX_VALUE) == Long.MAX_VALUE / 16 + 1, "Whole TMU overflowed near its limit");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void wholeBalanceSurvivesSplitStacksAndReload(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        var first = terminal(test, pos);
        var second = terminal(test, pos.east(2));
        var player = test.makeMockPlayer();
        var other = test.makeMockPlayer();
        player.setPos(first.getBlockPos().getX() + .5, first.getBlockPos().getY(), first.getBlockPos().getZ() + .5);
        var account = first.openAccount(player);
        var main = (TmuMenu) first.createMenu(1, player.getInventory(), player);
        var alternate = (TmuMenu) second.createMenu(2, player.getInventory(), player);

        var changes = new ArrayList<Long>();
        var stackAccount = new TmuAccount(() -> {}, changes::add);
        check(stackAccount.deposit(marked(STAIRS, 4)) && stackAccount.wholeBalance() == 30
                && changes.equals(List.of(30L)), "Whole stack was rounded per item");
        long[] balances = {8, 15, 23, 30};
        var stack = marked(STAIRS, 4);
        for (int i = 0; i < balances.length; i++) {
            if (i % 2 == 0) {
                main.setCarried(stack.split(1));
                main.clicked(0, 0, ClickType.PICKUP, player);
            } else {
                player.getInventory().setItem(9, stack.split(1));
                alternate.clicked(TmuMenu.PLAYER_START, 0, ClickType.QUICK_MOVE, player);
            }
            check(account.wholeBalance() == balances[i], "Split returns diverged between two terminals");
        }
        check(account.balance() == stackAccount.balance() && account == second.openAccount(player)
                && second.openAccount(other).wholeBalance() == 0, "Deposit altered another UUID or depended on the block");

        var data = new TmuPlayerData();
        var id = UUID.randomUUID();
        var small = data.account(id);
        var wornTool = new ItemStack(Items.STONE_PICKAXE);
        long fullValue = Prices.redemption(wornTool);
        int durability = wornTool.getMaxDamage();
        int remaining = (int) ((2 * durability + fullValue / 4 - 1) / (fullValue / 4));
        wornTool.setDamageValue(durability - remaining);
        var generatedTool = TmuAccount.generatedStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(wornTool.getItem()));
        generatedTool.setDamageValue(wornTool.getDamageValue());
        check(small.deposit(generatedTool.copy()) && small.balance() == 6 && small.wholeBalance() == 0,
                "Sub-TMU value did not settle as zero with a retained remainder");
        var reloaded = TmuPlayerData.load(data.save(new CompoundTag())).account(id);
        check(reloaded.deposit(wornTool.copy()) && reloaded.wholeBalance() == 1
                && reloaded.balance() == 14, "Reload or mixed provenance lost the rounding remainder");
        check(reloaded.deposit(new ItemStack(Items.DIRT)) && reloaded.produce(DIRT, 0) == 1
                && reloaded.balance() == 14 && reloaded.wholeBalance() == 1, "Purchase lost the fractional remainder");
        check(reloaded.produce(DIRT, 0) == 0, "Rounded public balance bypassed exact affordability");

        changes.clear();
        var tracked = new TmuAccount(() -> {}, changes::add);
        check(tracked.deposit(generatedTool.copy()) && changes.isEmpty(), "Hidden residue sent a redundant visual update");
        tracked.deposit(wornTool.copy());
        tracked.deposit(new ItemStack(Items.DIRT));
        tracked.produce(DIRT, 0);
        check(changes.equals(List.of(1L, 2L, 1L)), "Balance updates did not follow deposits and purchases");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void crystalMotionAndBalanceMessage(GameTestHelper test) {
        var motion = new CrystalMotion();
        var still = new CrystalMotion();
        float previousIntensity = -1;
        float previousRate = -1;
        for (long balance : new long[]{0, 1000, 10000, 50000, 100000, 250000, 500000, 750000, 1000000}) {
            motion.setBalance(balance);
            for (int tick = 0; tick < 50; tick++) motion.tick();
            float intensity = motion.intensity(1);
            float rate = motion.particleRate();
            check(intensity > previousIntensity && rate > previousRate && rate <= .5f, "Crystal progression is not monotonic");
            if (balance == 0) check(intensity == 0 && rate == 0 && motion.angle(1) == 0, "Empty crystal is active");
            previousIntensity = intensity;
            previousRate = rate;
        }
        motion.setBalance(Long.MAX_VALUE);
        for (int tick = 0; tick < 50; tick++) {
            motion.tick();
            still.tick();
            check(motion.intensity(1) == 1 && motion.particleRate() == .5f
                    && Math.abs(Mth.wrapDegrees(motion.angle(1) - motion.angle(.5f)) - 22.5f) < .001f,
                    "Crystal above the cap was stronger, or angle interpolation jumped");
        }
        check(still.intensity(1) == 0 && still.angle(1) == 0 && still.particleRate() == 0,
                "Another observer inherited the first observer's crystal");
        motion.setBalance(0);
        check(motion.particleRate() == 0 && motion.intensity(1) == 1, "Emissions did not stop or crystal faded instantly");
        for (int tick = 0; tick < 50; tick++) {
            motion.tick();
            float delta = Mth.wrapDegrees(motion.angle(1) - motion.angle(0));
            check(delta >= 0 && delta <= 45, "Spending caused a reverse spin or phase reset");
        }
        float stopped = motion.angle(1);
        motion.tick();
        check(motion.intensity(1) == 0 && motion.angle(1) == stopped, "Crystal did not come to a full stop");

        var packet = new Packets.Balance(1_000_000);
        var buffer = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            packet.write(buffer);
            check(Packets.Balance.read(buffer).equals(packet) && !buffer.isReadable(), "Whole balance failed to round-trip");
        } finally {
            buffer.release();
        }
        test.succeed();
    }

    private static TmuEntity terminal(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, Tmu.TRANSMUTER.get());
        return (TmuEntity) test.getLevel().getBlockEntity(test.absolutePos(pos));
    }

    private static ItemStack marked(ResourceLocation id, int quantity) {
        var stack = TmuAccount.generatedStack(id);
        stack.setCount(quantity);
        return stack;
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new GameTestAssertException(message);
    }
}
