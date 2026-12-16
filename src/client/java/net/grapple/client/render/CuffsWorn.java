package net.grapple.client.render;

import net.grapple.client.GrappleClientState;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.item.GrappleCuffsItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

/**
 * 커프를 양 손목에 낀 모습 (주 손이든 보조 손이든 커프를 들면 양팔 모두).
 * 3인칭 FeatureRenderer + 1인칭 맨팔(PlayerEntityRendererMixin 에서 호출).
 * 그 팔의 줄이 날아가거나 되감길 때 스풀이 빠르게 돈다.
 */
public class CuffsWorn extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public CuffsWorn(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        renderOnArm(m, vcp, light, p, getContextModel().rightArm, false);
        renderOnArm(m, vcp, light, p, getContextModel().leftArm, true);
    }

    public static void renderOnArm(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                                   ModelPart arm, boolean leftArm) {
        if (p.isInvisible() || GrappleCuffsItem.held(p).isEmpty()) return;
        boolean slim = "slim".equals(p.getModel());
        boolean armor = !p.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        float cx = (slim ? 0.5f : 1.0f) * (leftArm ? 1f : -1f);
        MinecraftClient c = MinecraftClient.getInstance();
        float td = c.getTickDelta();
        int armId = leftArm ? GrappleLineEntity.ARM_LEFT : GrappleLineEntity.ARM_RIGHT;
        float spin = GrappleClientState.spoolAngle(p, armId, td);
        float t = c.world == null ? 0 : c.world.getTime() + td;

        m.push();
        arm.rotate(m);
        m.translate(cx / 16f, 0, 0);
        float k = (slim ? 0.86f : 1f) * (armor ? 1.1f : 1f);
        m.scale(k, 1, k);
        CuffMesh.render(m, vcp, light, OverlayTexture.DEFAULT_UV, !leftArm, spin, 0.55f + 0.2f * MathHelper.sin(t * 0.15f));
        m.pop();
    }

    @SuppressWarnings("unused")
    private static Arm armOf(boolean left) {
        return left ? Arm.LEFT : Arm.RIGHT;
    }
}
