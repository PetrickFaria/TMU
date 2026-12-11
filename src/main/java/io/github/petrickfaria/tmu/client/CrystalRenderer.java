package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuEntity;
import io.github.petrickfaria.tmu.TmuBlock;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class CrystalRenderer implements BlockEntityRenderer<TmuEntity> {
    private static final ResourceLocation CRYSTAL = Tmu.id("textures/entity/crystal.png");
    private static final ResourceLocation GLOW = Tmu.id("textures/entity/emission.png");
    private static final ResourceLocation FRONT_GLOW = Tmu.id("textures/entity/front_emission.png");
    private static final ResourceLocation SIDE_GLOW = Tmu.id("textures/entity/side_emission.png");
    private static final ResourceLocation BACK_GLOW = Tmu.id("textures/entity/back_emission.png");
    private static final float RADIUS = .185f;
    private static final float HALF_HEIGHT = .31f;

    @Override public void render(TmuEntity machine, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        if (machine.getLevel() == null) return;
        double time = machine.getLevel().getGameTime() % 3600L + partialTick;
        double phase = machine.getBlockPos().asLong() % 19;
        VertexConsumer glow = buffers.getBuffer(RenderType.entityCutoutNoCull(GLOW));
        var base = pose.last();
        vertex(glow, base, .18f, .719f, .18f, 0, 0, 0, 1, 0, LightTexture.FULL_BRIGHT);
        vertex(glow, base, .18f, .719f, .82f, 0, 1, 0, 1, 0, LightTexture.FULL_BRIGHT);
        vertex(glow, base, .82f, .719f, .82f, 1, 1, 0, 1, 0, LightTexture.FULL_BRIGHT);
        vertex(glow, base, .82f, .719f, .18f, 1, 0, 0, 1, 0, LightTexture.FULL_BRIGHT);

        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Vector3f.YP.rotationDegrees(180 - machine.getBlockState().getValue(TmuBlock.FACING).toYRot()));
        pose.translate(-.5, 0, -.5);
        var facing = pose.last();
        var front = buffers.getBuffer(RenderType.entityCutoutNoCull(FRONT_GLOW));
        sideGlow(front, facing, .972f, .027f, .028f, .027f, 0, -1);
        var back = buffers.getBuffer(RenderType.entityCutoutNoCull(BACK_GLOW));
        sideGlow(back, facing, .028f, .973f, .972f, .973f, 0, 1);
        var sides = buffers.getBuffer(RenderType.entityCutoutNoCull(SIDE_GLOW));
        sideGlow(sides, facing, .027f, .028f, .027f, .972f, -1, 0);
        sideGlow(sides, facing, .973f, .972f, .973f, .028f, 1, 0);
        pose.popPose();

        var motion = CrystalEffects.motion;
        float energy = motion.intensity(partialTick);
        var tint = new Vector3f(Mth.lerp(energy, .28f, 1), Mth.lerp(energy, .15f, 1),
                Mth.lerp(energy * energy, .06f, .91f));
        int crystalLight = LightTexture.pack(Mth.floor(Mth.lerp(energy, LightTexture.block(light), 15)),
                Mth.floor(Mth.lerp(energy, LightTexture.sky(light), 15)));
        pose.pushPose();
        pose.translate(.5, 1.2 + Math.sin(time * Math.PI / 30 + phase) * .048 * energy, .5);
        pose.mulPose(Vector3f.YP.rotationDegrees(motion.angle(partialTick) + (float) phase * 12));
        VertexConsumer crystal = buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL));
        for (int side = 0; side < 4; side++) {
            double start = Math.PI * .5 * side;
            double end = Math.PI * .5 * (side + 1);
            float x1 = (float) Math.cos(start) * RADIUS, z1 = (float) Math.sin(start) * RADIUS;
            float x2 = (float) Math.cos(end) * RADIUS, z2 = (float) Math.sin(end) * RADIUS;
            float nx = (x1 + x2) * 3.2f, nz = (z1 + z2) * 3.2f;
            float u0 = (16 * side + .5f) / 64f, u1 = (16 * (side + 1) - .5f) / 64f;
            var transform = pose.last();
            crystalVertex(crystal, transform, 0, HALF_HEIGHT, 0, u0, 0, nx, .32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, x1, 0, z1, u0, .49f, nx, .32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, x2, 0, z2, u1, .49f, nx, .32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, x2, 0, z2, u1, .49f, nx, .32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, x2, 0, z2, u1, .51f, nx, -.32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, x1, 0, z1, u0, .51f, nx, -.32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz, crystalLight, tint);
            crystalVertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz, crystalLight, tint);
        }
        pose.popPose();
    }

    private void sideGlow(VertexConsumer buffer, PoseStack.Pose pose, float x1, float z1,
                          float x2, float z2, float nx, float nz) {
        vertex(buffer, pose, x1, .625f, z1, .028f, .375f, nx, 0, nz, LightTexture.FULL_BRIGHT);
        vertex(buffer, pose, x1, .125f, z1, .028f, .875f, nx, 0, nz, LightTexture.FULL_BRIGHT);
        vertex(buffer, pose, x2, .125f, z2, .972f, .875f, nx, 0, nz, LightTexture.FULL_BRIGHT);
        vertex(buffer, pose, x2, .625f, z2, .972f, .375f, nx, 0, nz, LightTexture.FULL_BRIGHT);
    }

    private void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                        float u, float v, float nx, float ny, float nz, int light) {
        buffer.vertex(pose.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }

    private void crystalVertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, float nx, float ny, float nz, int light, Vector3f tint) {
        buffer.vertex(pose.pose(), x, y, z).color(tint.x(), tint.y(), tint.z(), 1).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }
}
