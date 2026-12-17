package net.skyhawk.client.render;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;

/** 3인칭: 등 팩·하네스 + 기계 날개 + 분사 불꽃. 몸통 모델을 따라 움직인다 (활공 자세면 몸과 함께 눕는다). */
public class WingFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public WingFeature(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        if (p.isInvisible()) return;
        WingGeo.Pose pose = WingPoses.pose(p, td);
        if (pose == null) return;
        m.push();
        getContextModel().body.rotate(m);
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        GeoRender.draw(m, vcp, light, s -> {
            WingGeo.all(s, pose, true);
            WingGeo.flames(s, pose);
        });
        m.pop();
    }
}
