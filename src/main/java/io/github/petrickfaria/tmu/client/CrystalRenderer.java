package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuEntity;
import io.github.petrickfaria.tmu.TmuBlock;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

final class CrystalRenderer implements BlockEntityRenderer<TmuEntity, CrystalRenderer.State> {
    private static final Identifier CRYSTAL = Tmu.id("textures/entity/crystal.png");
    private static final Identifier GLOW = Tmu.id("textures/entity/emission.png");
    private static final Identifier FRONT_GLOW = Tmu.id("textures/entity/front_emission.png");
    private static final Identifier SIDE_GLOW = Tmu.id("textures/entity/side_emission.png");
    private static final Identifier BACK_GLOW = Tmu.id("textures/entity/back_emission.png");
    private static final float RADIUS = .185f;
    private static final float HALF_HEIGHT = .31f;

    static final class State extends BlockEntityRenderState {
        Direction facing;
        float angle;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(TmuEntity machine, State state, float partialTick, Vec3 camera,
                                            ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(machine, state, partialTick, camera, breaking);
        state.facing = machine.getBlockState().getValue(TmuBlock.FACING);
        state.angle = CrystalEffects.motion.angle(partialTick) + (machine.getBlockPos().asLong() % 19) * 12f;
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        collector.submitCustomGeometry(pose, RenderTypes.eyes(GLOW), (base, glow) -> {
            vertex(glow, base, .18f, .719f, .18f, 0, 0, 0, 1, 0, LightCoordsUtil.FULL_BRIGHT);
            vertex(glow, base, .18f, .719f, .82f, 0, 1, 0, 1, 0, LightCoordsUtil.FULL_BRIGHT);
            vertex(glow, base, .82f, .719f, .82f, 1, 1, 0, 1, 0, LightCoordsUtil.FULL_BRIGHT);
            vertex(glow, base, .82f, .719f, .18f, 1, 0, 0, 1, 0, LightCoordsUtil.FULL_BRIGHT);
        });

        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
        pose.translate(-.5, 0, -.5);
        collector.submitCustomGeometry(pose, RenderTypes.eyes(FRONT_GLOW), (facing, front) ->
                sideGlow(front, facing, .972f, .027f, .028f, .027f, 0, -1));
        collector.submitCustomGeometry(pose, RenderTypes.eyes(BACK_GLOW), (facing, back) ->
                sideGlow(back, facing, .028f, .973f, .972f, .973f, 0, 1));
        collector.submitCustomGeometry(pose, RenderTypes.eyes(SIDE_GLOW), (facing, sides) -> {
            sideGlow(sides, facing, .027f, .028f, .027f, .972f, -1, 0);
            sideGlow(sides, facing, .973f, .972f, .973f, .028f, 1, 0);
        });
        pose.popPose();

        pose.pushPose();
        pose.translate(.5, 1.2, .5);
        pose.rotateDegrees(Axis.YP, state.angle);
        // The texture supplies the shading. The emissive pass keeps it independent of world lighting.
        collector.submitCustomGeometry(pose, RenderTypes.eyes(CRYSTAL), this::crystal);
        pose.popPose();
    }

    private void crystal(PoseStack.Pose transform, VertexConsumer crystal) {
        for (int side = 0; side < 4; side++) {
            double start = Math.PI * .5 * side;
            double end = Math.PI * .5 * (side + 1);
            float x1 = (float) Math.cos(start) * RADIUS, z1 = (float) Math.sin(start) * RADIUS;
            float x2 = (float) Math.cos(end) * RADIUS, z2 = (float) Math.sin(end) * RADIUS;
            float nx = (x1 + x2) * 3.2f, nz = (z1 + z2) * 3.2f;
            float u0 = (16 * side + .5f) / 64f, u1 = (16 * (side + 1) - .5f) / 64f;
            crystalVertex(crystal, transform, 0, HALF_HEIGHT, 0, u0, 0, nx, .32f, nz);
            crystalVertex(crystal, transform, x2, 0, z2, u1, .49f, nx, .32f, nz);
            crystalVertex(crystal, transform, x1, 0, z1, u0, .49f, nx, .32f, nz);
            crystalVertex(crystal, transform, x1, 0, z1, u0, .49f, nx, .32f, nz);
            crystalVertex(crystal, transform, x1, 0, z1, u0, .51f, nx, -.32f, nz);
            crystalVertex(crystal, transform, x2, 0, z2, u1, .51f, nx, -.32f, nz);
            crystalVertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz);
            crystalVertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz);
        }
    }

    private void sideGlow(VertexConsumer buffer, PoseStack.Pose pose, float x1, float z1,
                          float x2, float z2, float nx, float nz) {
        vertex(buffer, pose, x1, .625f, z1, .028f, .375f, nx, 0, nz, LightCoordsUtil.FULL_BRIGHT);
        vertex(buffer, pose, x1, .125f, z1, .028f, .875f, nx, 0, nz, LightCoordsUtil.FULL_BRIGHT);
        vertex(buffer, pose, x2, .125f, z2, .972f, .875f, nx, 0, nz, LightCoordsUtil.FULL_BRIGHT);
        vertex(buffer, pose, x2, .625f, z2, .972f, .375f, nx, 0, nz, LightCoordsUtil.FULL_BRIGHT);
    }

    private void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                        float u, float v, float nx, float ny, float nz, int light) {
        buffer.addVertex(pose, x, y, z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private void crystalVertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, float nx, float ny, float nz) {
        buffer.addVertex(pose, x, y, z).setColor(255, 255, 232, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
    }
}
