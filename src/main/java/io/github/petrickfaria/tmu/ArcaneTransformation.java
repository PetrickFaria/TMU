package io.github.petrickfaria.tmu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.level.block.state.pattern.BlockPatternBuilder;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class ArcaneTransformation {
    static final long COST_TMU = 1_000_000;
    private static final long COST_UNITS = COST_TMU * Prices.UNITS_PER_TMU;
    private static final double RADIUS = 7;
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xffb521, 1.1f);
    // Same T pattern and matching order as the vanilla carved-pumpkin block.
    private static final BlockPattern IRON_FRAME =
            BlockPatternBuilder.start().aisle("~^~", "###", "~#~")
                    .where('^', BlockInWorld.hasState(ArcaneTransformation::isPumpkin))
                    .where('#', BlockInWorld.hasState(state -> state.is(Blocks.IRON_BLOCK)))
                    .where('~', BlockInWorld.hasState(BlockState::isAir)).build();
    private static final Map<ServerLevel, Map<BlockPos, BlockEvent.EntityPlaceEvent>> MANUAL_HEADS = new WeakHashMap<>();
    private static final Set<UUID> CONVERTING = new HashSet<>();

    private ArcaneTransformation() {}

    private static boolean isPumpkin(BlockState state) {
        return state.is(Blocks.CARVED_PUMPKIN) || state.is(Blocks.JACK_O_LANTERN);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ArcaneTransformation::placed);
        NeoForge.EVENT_BUS.addListener(ArcaneTransformation::joined);
        NeoForge.EVENT_BUS.addListener(ArcaneTransformation::endTick);
        NeoForge.EVENT_BUS.addListener(ArcaneTransformation::damage);
    }

    public static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || player.connection == null || player instanceof FakePlayer || !isPumpkin(event.getPlacedBlock())
                || event.getBlockSnapshot().getState().is(event.getPlacedBlock().getBlock())) return;
        var frame = IRON_FRAME.find(level, event.getPos());
        if (frame == null || !frame.getBlock(1, 0, 0).getPos().equals(event.getPos())) return;
        // Forge posts placement before it runs onPlace. Vanilla will join the golem at the foot position.
        var feet = frame.getBlock(1, 2, 0).getPos().immutable();
        MANUAL_HEADS.computeIfAbsent(level, ignored -> new HashMap<>()).put(feet, event);
    }

    public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()
                || !(event.getEntity() instanceof IronGolem golem) || golem.getType() != EntityType.IRON_GOLEM
                || !golem.isPlayerCreated()) return;
        var placements = MANUAL_HEADS.get(level);
        if (placements == null) return;
        var placement = placements.remove(golem.blockPosition());
        if (placement != null) {
            golem.getPersistentData().store(ArcaneGolem.CREATOR, UUIDUtil.CODEC, placement.getEntity().getUUID());
        }
    }

    public static void endTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) MANUAL_HEADS.remove(level);
    }

    public static void damage(LivingIncomingDamageEvent event) {
        // Vanilla still rolls melee damage and applies normal armor, enchantments, animation and knockback.
        if (event.getSource().getDirectEntity() instanceof ArcaneGolem
                && event.getSource().getMsgId().equals("mob")) event.setAmount(event.getAmount() * 2);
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
                        && entity.getBoundingBox().getCenter().distanceToSqr(center) <= RADIUS * RADIUS
                        && entity.getPersistentData().read(ArcaneGolem.CREATOR, UUIDUtil.CODEC).isPresent())) {
            convert(level, golem);
        }
    }

    private static void convert(ServerLevel level, IronGolem source) {
        if (!source.isAlive() || !CONVERTING.add(source.getUUID())) return;
        try {
            var creator = source.getPersistentData().read(ArcaneGolem.CREATOR, UUIDUtil.CODEC).orElseThrow();
            var account = TmuPlayerData.get(level).account(creator);
            if (account.balance() < COST_UNITS) return;
            var replacement = ArcaneGolem.from(source, creator);
            if (replacement != null && account.spendIfSuccessful(COST_UNITS, () -> replace(level, source, replacement))) {
                strike(level, replacement.getId(), source.position());
            }
        } finally {
            CONVERTING.remove(source.getUUID());
        }
    }

    private static boolean replace(ServerLevel level, IronGolem source, ArcaneGolem replacement) {
        if (!level.addFreshEntity(replacement) || !replacement.isAlive()) return false;
        if (!source.isAlive()) {
            replacement.discard();
            return false;
        }
        var vehicle = source.getVehicle();
        if (vehicle != null) {
            source.stopRiding();
            replacement.startRiding(vehicle, true, true);
        }
        for (var passenger : source.getPassengers()) passenger.startRiding(replacement, true, true);
        source.discard();
        return true;
    }

    private static void strike(ServerLevel level, int entityId, Vec3 feet) {
        double x = feet.x, y = feet.y, z = feet.z;
        var impact = feet.add(0, 1.55, 0);
        Packets.sendArcaneStrike(level, entityId, impact);
        level.playSound(null, x, impact.y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 2f, 1f);
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            level.sendParticles(GOLD, x + Math.cos(angle) * 1.05, y + .12, z + Math.sin(angle) * 1.05,
                    0, Math.cos(angle), .45, Math.sin(angle), .025);
        }
        level.sendParticles(GOLD, x, y + 1.35, z, 24, .55, .8, .55, .03);
    }
}
