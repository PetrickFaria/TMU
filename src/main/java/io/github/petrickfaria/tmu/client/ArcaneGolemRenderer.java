package io.github.petrickfaria.tmu.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.AABB;
import io.github.petrickfaria.tmu.ArcaneGolem;
import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

final class ArcaneGolemRenderer extends MobRenderer<ArcaneGolem, IronGolemRenderState, IronGolemModel> {
    private static final Identifier BODY = Tmu.id("textures/entity/arcane_golem/body.png");
    private static final RenderType RUNES = RenderTypes.eyes(Tmu.id("textures/entity/arcane_golem/runes.png"));
    private static final RenderType AURA = RenderTypes.entityTranslucentEmissive(Tmu.id("textures/entity/arcane_circle.png"));

    ArcaneGolemRenderer(EntityRendererProvider.Context context) {
        // Bake a separate instance from the vanilla layer so CEM packs can replace its rig and animations.
        super(context, new IronGolemModel(context.bakeLayer(ModelLayers.IRON_GOLEM)), .7f);
        addLayer(new EyesLayer<>(this) {
            @Override public RenderType renderType() { return RUNES; }
        });
    }

    private static final class State extends IronGolemRenderState {
        ArcaneBoltRenderer.Visual strike;
    }

    @Override public IronGolemRenderState createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(IronGolemRenderState state) { return BODY; }

    @Override public void extractRenderState(ArcaneGolem golem, IronGolemRenderState state, float partialTick) {
        super.extractRenderState(golem, state, partialTick);
        state.attackTicksRemaining = Math.max(0, golem.getAttackAnimationTick() - partialTick);
        state.offerFlowerTick = golem.getOfferFlowerTick();
        ((State) state).strike = ArcaneBoltRenderer.visual(golem.getId(), partialTick);
    }

    @Override protected AABB getBoundingBoxForCulling(ArcaneGolem golem) {
        var box = super.getBoundingBoxForCulling(golem);
        return ArcaneBoltRenderer.active(golem.getId()) ? box.expandTowards(0, 11, 0) : box;
    }

    @Override public void submit(IronGolemRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                 CameraRenderState camera) {
        super.submit(state, pose, collector, camera);
        var strike = ((State) state).strike;
        if (strike != null) ArcaneBoltRenderer.submit(strike, state, pose, collector);
        if (state.isInvisible) return;
        float time = state.ageInTicks;
        ring(pose, collector, .05f, 1.08f, time * .7f, .65f);
        ring(pose, collector, 1.58f + (float) Math.sin(time * .08) * .09f, .96f, -time * 1.6f, .29f);
    }

    private static void ring(PoseStack pose, SubmitNodeCollector collector, float y, float r, float angle, float alpha) {
        pose.pushPose();
        pose.translate(0, y, 0);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        collector.submitCustomGeometry(pose, AURA, (face, buffer) -> {
            vertex(buffer, face, -r, -r, 0, 0, alpha);
            vertex(buffer, face, -r, r, 0, 1, alpha);
            vertex(buffer, face, r, r, 1, 1, alpha);
            vertex(buffer, face, r, -r, 1, 0, alpha);
        });
        pose.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float z, float u, float v, float alpha) {
        buffer.addVertex(pose, x, 0, z).setColor(1f, 1f, 1f, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, 1, 0);
    }
}
