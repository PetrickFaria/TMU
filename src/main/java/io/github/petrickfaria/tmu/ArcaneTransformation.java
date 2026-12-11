package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import com.mojang.math.Vector3f;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.level.block.state.pattern.BlockPatternBuilder;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ArcaneTransformation {
    static final long COST_TMU = 1_000_000;
    private static final long COST_UNITS = COST_TMU * Prices.UNITS_PER_TMU;
    private static final double RADIUS = 7;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, .71f, .13f), 1.1f);
    private static final DustParticleOptions BEAM = new DustParticleOptions(new Vector3f(1, .89f, .39f), 1.25f);
    // Same T pattern and matching order as the vanilla carved-pumpkin block.
    private static final BlockPattern IRON_FRAME =
            BlockPatternBuilder.start().aisle("~^~", "###", "~#~")
                    .where('^', BlockInWorld.hasState(ArcaneTransformation::isPumpkin))
                    .where('#', BlockInWorld.hasState(state -> state.is(Blocks.IRON_BLOCK)))
                    .where('~', BlockInWorld.hasState(state -> state.getMaterial() == Material.AIR)).build();
    private static final Map<ServerLevel, Map<BlockPos, BlockEvent.EntityPlaceEvent>> MANUAL_HEADS = new WeakHashMap<>();
    private static final Set<UUID> CONVERTING = new HashSet<>();

    private ArcaneTransformation() {}

    private static boolean isPumpkin(BlockState state) {
        return state.is(Blocks.CARVED_PUMPKIN) || state.is(Blocks.JACK_O_LANTERN);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer || !isPumpkin(event.getPlacedBlock())
                || event.getBlockSnapshot().getReplacedBlock().is(event.getPlacedBlock().getBlock())) return;
        var frame = IRON_FRAME.find(level, event.getPos());
        if (frame == null || !frame.getBlock(1, 0, 0).getPos().equals(event.getPos())) return;
        // Forge posts placement before it runs onPlace. Vanilla will join the golem at the foot position.
        var feet = frame.getBlock(1, 2, 0).getPos().immutable();
        MANUAL_HEADS.computeIfAbsent(level, ignored -> new HashMap<>()).put(feet, event);
    }

    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()
                || !(event.getEntity() instanceof IronGolem golem) || golem.getType() != EntityType.IRON_GOLEM
                || !golem.isPlayerCreated()) return;
        var placements = MANUAL_HEADS.get(level);
        if (placements == null) return;
        var placement = placements.remove(golem.blockPosition());
        if (placement != null && !placement.isCanceled()) {
            golem.getPersistentData().putUUID(ArcaneGolem.CREATOR, placement.getEntity().getUUID());
        }
    }

    @SubscribeEvent
    public static void endTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) MANUAL_HEADS.remove(level);
    }

    @SubscribeEvent
    public static void damage(LivingHurtEvent event) {
        // Vanilla still rolls melee damage and applies normal armor, enchantments, animation and knockback.
        if (event.getSource().getDirectEntity() instanceof ArcaneGolem
                && event.getSource().getMsgId().equals("mob")) event.setAmount(event.getAmount() * 5);
    }

    static void tick(Level level, BlockPos pos, BlockState state, TmuEntity terminal) {
        if (level instanceof ServerLevel server && Math.floorMod(level.getGameTime() + pos.asLong(), 5) == 0) {
            convertNearby(server, pos);
        }
    }

    static void convertNearby(ServerLevel level, BlockPos pos) {
        var center = Vec3.atCenterOf(pos);
        // The entity AABB query excludes touching edges. Let the distance check include exactly seven blocks.
        for (var golem : level.getEntitiesOfClass(IronGolem.class, new AABB(center, center).inflate(RADIUS + .01),
                entity -> entity.getType() == EntityType.IRON_GOLEM && entity.isAlive() && entity.isPlayerCreated()
                        && entity.position().distanceToSqr(center) <= RADIUS * RADIUS
                        && entity.getPersistentData().hasUUID(ArcaneGolem.CREATOR))) {
            convert(level, golem);
        }
    }

    private static void convert(ServerLevel level, IronGolem source) {
        if (!source.isAlive() || !CONVERTING.add(source.getUUID())) return;
        try {
            var creator = source.getPersistentData().getUUID(ArcaneGolem.CREATOR);
            var account = TmuPlayerData.get(level).account(creator);
            if (account.spendIfSuccessful(COST_UNITS, () -> replace(level, source, creator))) {
                strike(level, source.position());
            }
        } finally {
            CONVERTING.remove(source.getUUID());
        }
    }

    private static boolean replace(ServerLevel level, IronGolem source, UUID creator) {
        var replacement = ArcaneGolem.from(source, creator);
        if (replacement == null || !level.addFreshEntity(replacement) || !replacement.isAlive()) return false;
        if (!source.isAlive()) {
            replacement.discard();
            return false;
        }
        var vehicle = source.getVehicle();
        if (vehicle != null) {
            source.stopRiding();
            replacement.startRiding(vehicle, true);
        }
        for (var passenger : source.getPassengers()) passenger.startRiding(replacement, true);
        source.discard();
        return true;
    }

    private static void strike(ServerLevel level, Vec3 feet) {
        double x = feet.x, y = feet.y, z = feet.z;
        for (int i = 0; i < 25; i++) {
            double t = i / 24.0;
            double zig = Math.sin(t * Math.PI * 7) * .32 * Math.sin(t * Math.PI);
            level.sendParticles(BEAM, x + zig, y + 1.55 + (1 - t) * 5.5, z - zig * .6, 0, 0, 0, 0, 0);
        }
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            level.sendParticles(GOLD, x + Math.cos(angle) * 1.05, y + .12, z + Math.sin(angle) * 1.05,
                    0, Math.cos(angle), .45, Math.sin(angle), .025);
        }
        level.sendParticles(GOLD, x, y + 1.35, z, 24, .55, .8, .55, .03);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, .75f, 1.4f);
    }
}
