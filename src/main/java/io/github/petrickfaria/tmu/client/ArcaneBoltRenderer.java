package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraftforge.event.TickEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class ArcaneBoltRenderer {
    private static final int LIFETIME = 10;
    private static final Map<Integer, Bolt> BOLTS = new HashMap<>();

    private record Bolt(ClientLevel level, long start, Vec3 impact, List<Vec3> trunk, List<Vec3> fork) {}
    record Visual(Vec3 impact, List<Vec3> trunk, List<Vec3> fork, float fade) {}

    private ArcaneBoltRenderer() {}

    static void receive(Packets.ArcaneStrike strike) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().identifier().equals(strike.dimension())) return;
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
        BOLTS.put(strike.entityId(), new Bolt(level, level.getGameTime(), strike.impact(), trunk, fork));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        BOLTS.values().removeIf(bolt -> bolt.level() != level || level.getGameTime() - bolt.start() >= LIFETIME);
    }

    static boolean active(int entityId) { return BOLTS.containsKey(entityId); }

    static Visual visual(int entityId, float partialTick) {
        var bolt = BOLTS.get(entityId);
        if (bolt == null) return null;
        float age = bolt.level().getGameTime() - bolt.start() + partialTick;
        return new Visual(bolt.impact(), bolt.trunk(), bolt.fork(), Math.clamp((LIFETIME - age) / 6, 0, 1));
    }

    static void submit(Visual bolt, EntityRenderState state, PoseStack pose, SubmitNodeCollector collector) {
        pose.pushPose();
        pose.translate(bolt.impact().x - state.x, bolt.impact().y - state.y, bolt.impact().z - state.z);
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (transform, vertices) -> {
            var matrix = transform.pose();
            strip(vertices, matrix, bolt.trunk(), .16f, .59f, .07f, .31f * bolt.fade());
            strip(vertices, matrix, bolt.trunk(), .057f, .85f, .24f, .96f * bolt.fade());
            strip(vertices, matrix, bolt.fork(), .034f, .71f, .14f, .68f * bolt.fade());
        });
        pose.popPose();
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
        buffer.addVertex(matrix, (float) point.x + x, (float) point.y, (float) point.z + z)
                .setColor(1, green, blue, alpha);
    }
}
