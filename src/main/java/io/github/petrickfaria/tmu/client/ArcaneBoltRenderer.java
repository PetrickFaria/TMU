package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class ArcaneBoltRenderer {
    private static final int LIFETIME = 10;
    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static final RenderType LIGHTNING = BoltStyle.create();

    private record Bolt(ClientLevel level, long start, Vec3 impact, List<Vec3> trunk, List<Vec3> fork) {}

    private static final class BoltStyle extends RenderStateShard {
        private BoltStyle() { super("tmu_arcane_bolt", () -> {}, () -> {}); }

        static RenderType create() {
            // Blend the gold over the sky so the bolt retains its hue in daylight.
            var state = RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setOutputState(WEATHER_TARGET)
                    .createCompositeState(false);
            return RenderType.create("tmu_arcane_bolt", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 256, false, true, state);
        }
    }

    private ArcaneBoltRenderer() {}

    static void receive(Packets.ArcaneStrike strike) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(strike.dimension())) return;
        var random = RandomSource.create(strike.seed());
        var trunk = new ArrayList<Vec3>();
        for (int step = 0; step <= 10; step++) {
            double y = step;
            double width = Math.min(step * .17, .63);
            trunk.add(new Vec3((random.nextDouble() * 2 - 1) * width, y,
                    (random.nextDouble() * 2 - 1) * width));
        }
        var joint = trunk.get(5);
        double side = random.nextBoolean() ? 1 : -1;
        var fork = List.of(joint, joint.add(.78 * side, 1.35, -.37), joint.add(1.48 * side, 2.8, -.61));
        BOLTS.add(new Bolt(level, level.getGameTime(), strike.impact(), trunk, fork));
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BOLTS.isEmpty()) return;
        var minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        BOLTS.removeIf(bolt -> bolt.level() != level || level.getGameTime() - bolt.start() >= LIFETIME);
        if (BOLTS.isEmpty()) return;
        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        var buffers = minecraft.renderBuffers().bufferSource();
        var vertices = buffers.getBuffer(LIGHTNING);
        for (var bolt : BOLTS) {
            float age = level.getGameTime() - bolt.start() + event.getPartialTick();
            float fade = Math.min(1, (LIFETIME - age) / 6);
            var offset = bolt.impact().subtract(camera);
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            var matrix = pose.last().pose();
            strip(vertices, matrix, bolt.trunk(), .16f, .59f, .07f, .31f * fade);
            strip(vertices, matrix, bolt.trunk(), .057f, .85f, .24f, .96f * fade);
            strip(vertices, matrix, bolt.fork(), .034f, .71f, .14f, .68f * fade);
            pose.popPose();
        }
        buffers.endBatch(LIGHTNING);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { BOLTS.clear(); }

    private static void strip(VertexConsumer buffer, Matrix4f matrix, List<Vec3> points,
                              float width, float green, float blue, float alpha) {
        for (int i = 1; i < points.size(); i++) {
            var lower = points.get(i - 1);
            var upper = points.get(i);
            // Crossed vertical ribbons keep the bolt legible from any horizontal angle.
            quad(buffer, matrix, lower, upper, width, 0, green, blue, alpha);
            quad(buffer, matrix, lower, upper, 0, width, green, blue, alpha);
        }
    }

    private static void quad(VertexConsumer buffer, Matrix4f matrix, Vec3 lower, Vec3 upper,
                             float x, float z, float green, float blue, float alpha) {
        vertex(buffer, matrix, lower, -x, -z, green, blue, alpha);
        vertex(buffer, matrix, lower, x, z, green, blue, alpha);
        vertex(buffer, matrix, upper, x, z, green, blue, alpha);
        vertex(buffer, matrix, upper, -x, -z, green, blue, alpha);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, Vec3 point,
                               float x, float z, float green, float blue, float alpha) {
        buffer.vertex(matrix, (float) point.x + x, (float) point.y, (float) point.z + z)
                .color(1, green, blue, alpha).endVertex();
    }
}
