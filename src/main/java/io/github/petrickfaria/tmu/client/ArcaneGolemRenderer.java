package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import io.github.petrickfaria.tmu.ArcaneGolem;
import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class ArcaneGolemRenderer extends MobRenderer<ArcaneGolem, ArcaneGolemModel> {
    private static final ResourceLocation BODY = Tmu.id("textures/entity/arcane_golem/body.png");
    private static final RenderType RUNES = RenderType.eyes(Tmu.id("textures/entity/arcane_golem/runes.png"));
    private static final RenderType AURA = RenderType.entityTranslucentEmissive(Tmu.id("textures/entity/arcane_circle.png"));

    ArcaneGolemRenderer(EntityRendererProvider.Context context) {
        super(context, new ArcaneGolemModel(context.bakeLayer(ArcaneGolemModel.LAYER)), .7f);
        addLayer(new EyesLayer<>(this) {
            @Override public RenderType renderType() { return RUNES; }
        });
    }

    @Override public ResourceLocation getTextureLocation(ArcaneGolem golem) { return BODY; }

    @Override public void render(ArcaneGolem golem, float yaw, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        super.render(golem, yaw, partialTick, pose, buffers, light);
        if (golem.isInvisible()) return;
        float time = golem.tickCount + partialTick;
        var buffer = buffers.getBuffer(AURA);
        ring(pose, buffer, .05f, 1.08f, time * .7f, .65f);
        ring(pose, buffer, 1.58f + (float) Math.sin(time * .08) * .09f, .96f, -time * 1.6f, .29f);
    }

    private static void ring(PoseStack pose, VertexConsumer buffer, float y, float r, float angle, float alpha) {
        pose.pushPose();
        pose.translate(0, y, 0);
        pose.mulPose(Vector3f.YP.rotationDegrees(angle));
        var face = pose.last();
        vertex(buffer, face, -r, -r, 0, 0, alpha);
        vertex(buffer, face, -r, r, 0, 1, alpha);
        vertex(buffer, face, r, r, 1, 1, alpha);
        vertex(buffer, face, r, -r, 1, 0, alpha);
        pose.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float z, float u, float v, float alpha) {
        buffer.vertex(pose.pose(), x, 0, z).color(1f, 1f, 1f, alpha).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0, 1, 0).endVertex();
    }
}
