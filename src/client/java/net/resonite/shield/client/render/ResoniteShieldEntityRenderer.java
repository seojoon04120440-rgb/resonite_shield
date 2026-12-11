package net.resonite.shield.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.resonite.shield.entity.ResoniteShieldEntity;

import java.util.List;

/** 날아가는 방패: 진행 방향으로 눕혀서 빠르게 회전 + 뒤에 가산 합성 에너지 리본. */
public class ResoniteShieldEntityRenderer extends EntityRenderer<ResoniteShieldEntity> {
    /** 방패 단면의 두께 중심(px) – 회전축을 여기에 맞춰야 흔들리지 않는다. */
    private static final float MESH_CENTER_Z = 1.5f / 16f;

    public ResoniteShieldEntityRenderer(EntityRendererFactory.Context context) {
        super(context);
        this.shadowRadius = 0.3f;
        this.shadowOpacity = 0.6f;
    }

    @Override
    public void render(ResoniteShieldEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        EnergyRibbonRenderer.render(entity, tickDelta, matrices, vertexConsumers, this.dispatcher.camera.getPos());

        // 진행 방향: 잔상 경로의 첫 두 점
        List<Vec3d> path = entity.getTrailPoints(tickDelta);
        Vec3d dir = path.size() >= 2 ? path.get(0).subtract(path.get(1)) : entity.getVelocity();
        if (dir.lengthSquared() < 1.0E-6) dir = entity.getVelocity();
        double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float heading = (float) Math.atan2(dir.x, dir.z);
        float climb = (float) Math.atan2(dir.y, Math.max(horiz, 1.0E-4));

        matrices.push();
        matrices.translate(0.0, ResoniteShieldEntity.CENTER_Y, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(heading));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(-climb * 0.7f));
        // 앞면이 위를 보게 눕히고 진행 방향으로 살짝 기울인다 (원반 던지기 자세)
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f + 14f));
        float spin = (entity.age + tickDelta) * (entity.isReturning() ? -46f : 46f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spin));
        matrices.scale(0.9f, 0.9f, 0.9f);
        matrices.translate(0.0, 0.0, -MESH_CENTER_Z);

        ShieldMesh.render(matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV, 1.0f, true);
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    public Identifier getTexture(ResoniteShieldEntity entity) {
        return ShieldMesh.FRONT;
    }
}
