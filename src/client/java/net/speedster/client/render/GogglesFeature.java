package net.speedster.client.render;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.speedster.item.GogglesItem;

/** 3인칭: 머리 슬롯의 방풍 고글을 얼굴에 3D 로 (머리 움직임을 그대로 따라감). */
public class GogglesFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public GogglesFeature(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        if (p.isInvisible() || !GogglesItem.wearing(p)) return;
        m.push();
        getContextModel().head.rotate(m);
        GogglesMesh.render(m, vcp, light);
        m.pop();
    }
}
