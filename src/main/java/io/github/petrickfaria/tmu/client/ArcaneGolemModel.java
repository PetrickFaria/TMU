package io.github.petrickfaria.tmu.client;

import io.github.petrickfaria.tmu.Tmu;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;

final class ArcaneGolemModel extends EntityModel<IronGolemRenderState> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Tmu.id("arcane_golem"), "main");
    private final IronGolemModel animation;

    ArcaneGolemModel(ModelPart root) {
        super(root);
        animation = new IronGolemModel(root);
    }

    @Override public void setupAnim(IronGolemRenderState state) {
        animation.setupAnim(state);
    }
}
