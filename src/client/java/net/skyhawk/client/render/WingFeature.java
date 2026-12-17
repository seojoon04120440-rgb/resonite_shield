package net.skyhawk.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;

/**
 * 3인칭: 등 팩·하네스 + 기계 날개 + 분사 불꽃. 몸통 모델을 따라 움직인다.
 * 팩은 한 번 구운 것, 날개는 자세가 바뀔 때만 다시 굽고, 불꽃만 매 프레임. 32블록 밖은 잔 부품 생략.
 */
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
        boolean lod = MinecraftClient.getInstance().gameRenderer.getCamera().getPos().squaredDistanceTo(p.getPos()) > 32 * 32;
        m.push();
        getContextModel().body.rotate(m);
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        GeoRender.draw(m, vcp, light, OverlayTexture.DEFAULT_UV, WingCache.pack(lod));
        if (pose.open >= 0.02) GeoRender.draw(m, vcp, light, OverlayTexture.DEFAULT_UV, WingCache.wings(p.getId(), pose, lod));
        if (pose.thrust >= 0.02) GeoRender.draw(m, vcp, light, s -> WingGeo.flames(s, pose));
        m.pop();
    }
}
