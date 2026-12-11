package io.github.petrickfaria.tmu.client;

import com.mojang.math.Vector3f;
import io.github.petrickfaria.tmu.CrystalMotion;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class CrystalEffects {
    private static final int PARTICLES_PER_TICK = 12;
    static CrystalMotion motion = new CrystalMotion();
    private static int remainingParticles;

    private CrystalEffects() {}

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        var minecraft = Minecraft.getInstance();
        remainingParticles = 0;
        if (minecraft.level != null && !minecraft.isPaused()) {
            motion.tick();
            remainingParticles = PARTICLES_PER_TICK;
        }
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        motion = new CrystalMotion();
        remainingParticles = 0;
    }

    public static void emit(Level level, BlockPos pos, BlockState state, TmuEntity machine) {
        float chance = motion.particleRate();
        if (chance == 0 || remainingParticles == 0) return;
        var minecraft = Minecraft.getInstance();
        var setting = minecraft.options.particles().get();
        var camera = minecraft.getCameraEntity();
        if (setting == ParticleStatus.MINIMAL || camera == null
                || camera.distanceToSqr(Vec3.atCenterOf(pos)) > 24 * 24) return;
        if (setting == ParticleStatus.DECREASED) chance *= .45f;
        var random = level.random;
        if (random.nextFloat() >= chance) return;

        remainingParticles--;
        double angle = random.nextDouble() * Math.PI * 2;
        float energy = motion.intensity(1);
        boolean violet = random.nextInt(5) == 0;
        var color = violet ? new Vector3f(.73f, .19f, 1)
                : new Vector3f(1, Mth.lerp(energy, .67f, .9f), Mth.lerp(energy, .14f, .36f));
        var dust = new DustParticleOptions(color, violet ? .55f : .62f);
        double radius = violet ? .41 : .29;
        double height = violet ? .78 : 1.04 + random.nextDouble() * .55;
        level.addParticle(dust, pos.getX() + .5 + Math.cos(angle) * radius, pos.getY() + height,
                pos.getZ() + .5 + Math.sin(angle) * radius, 0, violet ? .008 : .012, 0);
    }
}
