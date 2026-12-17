package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.ArcaneGolem;
import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;

final class ArcaneGolemModel extends HierarchicalModel<ArcaneGolem> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Tmu.id("arcane_golem"), "main");
    private final IronGolemModel<ArcaneGolem> animation;

    ArcaneGolemModel(ModelPart root) {
        animation = new IronGolemModel<>(root);
    }

    @Override public ModelPart root() {
        return animation.root();
    }

    @Override public void prepareMobModel(ArcaneGolem golem, float limbSwing, float limbSwingAmount, float partialTick) {
        animation.prepareMobModel(golem, limbSwing, limbSwingAmount, partialTick);
    }

    @Override public void setupAnim(ArcaneGolem golem, float limbSwing, float limbSwingAmount, float ageInTicks,
                                    float netHeadYaw, float headPitch) {
        animation.setupAnim(golem, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
    }
}
