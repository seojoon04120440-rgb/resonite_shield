package net.resonite.shield.client.render;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.RotationAxis;
import net.resonite.shield.client.ResoniteShieldClient;

/**
 * 손에 들지 않은 방패를 등에 멘 모습. 인벤토리 상태는 서버가 S2C_STOWED 로 알려 준다
 * (다른 플레이어의 인벤토리는 클라이언트가 모르기 때문).
 */
public class ShieldBackFeatureRenderer extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    public ShieldBackFeatureRenderer(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context) {
        super(context);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                       AbstractClientPlayerEntity player, float limbAngle, float limbDistance, float tickDelta,
                       float animationProgress, float headYaw, float headPitch) {
        if (player.isInvisible() || !ResoniteShieldClient.STOWED_PLAYERS.contains(player.getId())) return;

        boolean chestplate = !player.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        matrices.push();
        this.getContextModel().body.rotate(matrices);
        // 몸 모델 공간: +Y 가 아래, +Z 가 등 쪽. 등 가운데에 앞면이 바깥을 보게 붙인다.
        matrices.translate(0.0, 0.40, chestplate ? 0.31 : 0.25);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-12f)); // 살짝 비스듬히
        matrices.scale(0.72f, 0.72f, 0.72f);
        ShieldMesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, 0.45f, true);
        matrices.pop();
    }
}
