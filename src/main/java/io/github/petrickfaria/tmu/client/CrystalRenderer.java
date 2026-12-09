package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.petrickfaria.tmu.Tmu;
import io.github.petrickfaria.tmu.TmuEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class CrystalRenderer implements BlockEntityRenderer<TmuEntity> {
    private static final ResourceLocation CRYSTAL = Tmu.id("textures/entity/crystal.png");
    private static final ResourceLocation GLOW = Tmu.id("textures/entity/emission.png");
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
        pose.translate(.5, 1.2 + Math.sin(time * Math.PI / 30 + phase) * .048, .5);
        pose.mulPose(Vector3f.YP.rotationDegrees((float) (time * 1.5 + phase * 12)));
        VertexConsumer crystal = buffers.getBuffer(RenderType.entityCutoutNoCull(CRYSTAL));
        for (int side = 0; side < 4; side++) {
            double start = Math.PI * .5 * side;
            double end = Math.PI * .5 * (side + 1);
            float x1 = (float) Math.cos(start) * RADIUS, z1 = (float) Math.sin(start) * RADIUS;
            float x2 = (float) Math.cos(end) * RADIUS, z2 = (float) Math.sin(end) * RADIUS;
            float nx = (x1 + x2) * 3.2f, nz = (z1 + z2) * 3.2f;
            float u0 = (16 * side + .5f) / 64f, u1 = (16 * (side + 1) - .5f) / 64f;
            var transform = pose.last();
            vertex(crystal, transform, 0, HALF_HEIGHT, 0, u0, 0, nx, .32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, x1, 0, z1, u0, .49f, nx, .32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, x2, 0, z2, u1, .49f, nx, .32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, x2, 0, z2, u1, .49f, nx, .32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, x2, 0, z2, u1, .51f, nx, -.32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, x1, 0, z1, u0, .51f, nx, -.32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz, LightTexture.FULL_BRIGHT);
            vertex(crystal, transform, 0, -HALF_HEIGHT, 0, u0, 1, nx, -.32f, nz, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                        float u, float v, float nx, float ny, float nz, int light) {
        buffer.vertex(pose.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), nx, ny, nz).endVertex();
    }
}
