package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.petrickfaria.tmu.Packets;
import io.github.petrickfaria.tmu.Tmu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Tmu.ID, value = Dist.CLIENT)
public final class ArcaneBoltRenderer {
    private static final int HEIGHT = 10;
    private static final int LIFETIME = 17;
    private static final float FALL_TICKS = 3;
    private static final RenderType CORE = RenderTypes.entitySolid(Tmu.id("textures/entity/crystal.png"));
    private static final RenderType HALO = RenderTypes.lightning();
    private static final ContextKey<List<Visual>> VISIBLE_BOLTS = new ContextKey<>(Tmu.id("arcane_bolts"));
    private static final Map<Integer, Bolt> BOLTS = new HashMap<>();
    private static final int[] CORNER_X = {-1, 1, 1, -1};
    private static final int[] CORNER_Z = {-1, -1, 1, 1};

    private record Bolt(ClientLevel level, long start, Vec3 impact, AABB bounds,
                        List<Vec3> trunk, List<List<Vec3>> forks) {}
    private record Visual(Bolt bolt, float age, float fade) {}

    private ArcaneBoltRenderer() {}

    static void receive(Packets.ArcaneStrike strike) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().identifier().equals(strike.dimension())
                || BOLTS.containsKey(strike.entityId())) return;

        var random = RandomSource.create(strike.seed());
        var trunk = new ArrayList<Vec3>();
        trunk.add(Vec3.ZERO);
        for (int step = 1; step <= HEIGHT; step++) {
            double spread = Math.min(step * .32, 1.2);
            trunk.add(new Vec3((random.nextDouble() * 2 - 1) * spread, step,
                    (random.nextDouble() * 2 - 1) * spread));
        }
        double side = random.nextBoolean() ? 1 : -1;
        var forks = List.of(fork(trunk.get(7), side, .45), fork(trunk.get(4), -side, -.55));
        var impact = strike.impact();
        var bounds = new AABB(impact.add(-3, -.5, -3), impact.add(3, HEIGHT + .5, 3));
        BOLTS.put(strike.entityId(), new Bolt(level, level.getGameTime(), impact, bounds, List.copyOf(trunk), forks));
    }

    private static List<Vec3> fork(Vec3 joint, double side, double depth) {
        return List.of(joint, joint.add(.72 * side, -.9, depth * .6),
                joint.add(.95 * side, -1.55, depth * 1.2), joint.add(1.75 * side, -2.25, depth));
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        BOLTS.values().removeIf(bolt -> bolt.level() != level || level.getGameTime() - bolt.start() >= LIFETIME);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { BOLTS.clear(); }

    @SubscribeEvent public static void extract(ExtractLevelRenderStateEvent event) {
        if (BOLTS.isEmpty()) return;
        var level = event.getLevel();
        float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var visible = new ArrayList<Visual>();
        for (var bolt : BOLTS.values()) {
            if (bolt.level() != level || !event.getFrustum().isVisible(bolt.bounds())) continue;
            float age = level.getGameTime() - bolt.start() + partialTick;
            if (age < LIFETIME) visible.add(new Visual(bolt, age, Mth.clamp((LIFETIME - age) / 6f, 0, 1)));
        }
        if (!visible.isEmpty()) event.getRenderState().setRenderData(VISIBLE_BOLTS, List.copyOf(visible));
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent.AfterEntities event) {
        var bolts = event.getLevelRenderState().getRenderData(VISIBLE_BOLTS);
        if (bolts == null) return;
        var camera = event.getLevelRenderState().cameraRenderState.pos;
        var pose = event.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var core = buffers.getBuffer(CORE);
        for (var visual : bolts) draw(core, pose, camera, visual, false);
        buffers.endBatch(CORE);
        var halo = buffers.getBuffer(HALO);
        for (var visual : bolts) draw(halo, pose, camera, visual, true);
        buffers.endBatch(HALO);
    }

    private static void draw(VertexConsumer buffer, PoseStack pose, Vec3 camera, Visual visual, boolean halo) {
        var bolt = visual.bolt();
        var origin = bolt.impact().subtract(camera);
        float fall = Mth.clamp(visual.age() / FALL_TICKS, 0, 1);
        float pulse = .9f + .1f * Mth.cos(visual.age() * 1.6f);
        float width = (halo ? .22f : .11f) * visual.fade() * pulse;

        pose.pushPose();
        pose.translate(origin.x, origin.y, origin.z);
        var transform = pose.last();
        float first = HEIGHT * (1 - fall);
        for (int i = Mth.floor(first); i < HEIGHT; i++) {
            var lower = bolt.trunk().get(i);
            var upper = bolt.trunk().get(i + 1);
            float progress = Math.max(0, first - i);
            segment(buffer, transform, lower.lerp(upper, progress), upper, width, width, visual.fade(), halo);
        }

        for (var fork : bolt.forks()) {
            if (first > fork.getFirst().y) continue;
            for (int i = 1; i < fork.size(); i++) {
                float startWidth = width * (.55f - (i - 1) * .14f);
                float endWidth = width * (.55f - i * .14f);
                segment(buffer, transform, fork.get(i - 1), fork.get(i), startWidth, endWidth, visual.fade(), halo);
            }
        }
        if (halo && fall == 1 && visual.age() < 7) {
            float flash = (7 - visual.age()) / 4;
            segment(buffer, transform, new Vec3(0, -.26, 0), new Vec3(0, .38, 0),
                    .29f * flash, .12f * flash, flash, true);
        }
        pose.popPose();
    }

    private static void segment(VertexConsumer buffer, PoseStack.Pose pose, Vec3 lower, Vec3 upper,
                                float nearWidth, float farWidth, float fade, boolean halo) {
        for (int side = 0; side < 4; side++) {
            int next = (side + 1) % 4;
            vertex(buffer, pose, lower, nearWidth, side, fade, halo);
            vertex(buffer, pose, upper, farWidth, side, fade, halo);
            vertex(buffer, pose, upper, farWidth, next, fade, halo);
            vertex(buffer, pose, lower, nearWidth, next, fade, halo);
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 point, float width,
                               int corner, float fade, boolean halo) {
        buffer.addVertex(pose, (float) point.x + CORNER_X[corner] * width, (float) point.y,
                (float) point.z + CORNER_Z[corner] * width);
        if (halo) {
            buffer.setColor(1f, .65f, .13f, .30f * fade);
        } else {
            // Sample the centre of a single opaque yellow texel.
            buffer.setColor(255, 255, 255, 255).setUv(34.5f / 64, 16.5f / 32)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, 0, 1, 0);
        }
    }
}
