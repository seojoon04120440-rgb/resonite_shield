package net.gatering.client.render;

import net.gatering.item.GateRingItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * 반지를 "손에 든 물건"이 아니라 손가락에 낀 반지로 그린다 (2.3.1).
 * 반지를 든 손 쪽 팔의 손끝, 주먹 앞면에 두 고리가 손가락을 감싸고 천문반이 손등 쪽 앞으로 보인다.
 * 3인칭은 이 FeatureRenderer, 1인칭은 맨팔을 그린 뒤 PlayerEntityRendererMixin(renderArm TAIL) 이 같은 함수를 부른다.
 */
public class GateRingWorn extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    public GateRingWorn(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        PlayerEntityModel<AbstractClientPlayerEntity> model = getContextModel();
        renderOnArm(m, vcp, light, p, model.rightArm, false);
        renderOnArm(m, vcp, light, p, model.leftArm, true);
    }

    /** 이 팔(왼팔이면 leftArm=true)의 손에 반지가 있는가. */
    public static boolean onArm(AbstractClientPlayerEntity p, boolean leftArm) {
        Arm main = p.getMainArm();
        Hand hand = (leftArm ? Arm.LEFT : Arm.RIGHT) == main ? Hand.MAIN_HAND : Hand.OFF_HAND;
        return GateRingItem.isRing(p.getStackInHand(hand));
    }

    public static void renderOnArm(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                                   ModelPart arm, boolean leftArm) {
        if (p.isInvisible() || !onArm(p, leftArm)) return;
        boolean slim = "slim".equals(p.getModel());
        float cx = (slim ? 0.5f : 1.0f) * (leftArm ? 1f : -1f);
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        m.push();
        arm.rotate(m);
        // 팔 모델: y -2(어깨) ~ 10(손끝), z -2 가 앞. 주먹 앞면 손가락 자리
        m.translate(cx / 16f, 9.3f / 16f, -1.55f / 16f);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f));   // 고리 축 = 손가락 방향, 천문반 = 앞
        float s = 0.5f;
        m.scale(s, s, s);
        GateRingMesh.render(m, vcp, light, OverlayTexture.DEFAULT_UV, 0.7f + 0.25f * MathHelper.sin(t * 0.12f), t * 1.5f);
        m.pop();
    }
}
