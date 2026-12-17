package net.skyhawk.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;

/** 1인칭에서 날개 가드: 날개가 앞으로 감싸 들어오는 게 내 눈에도 보이게 (몸 모델과 같은 좌표로 날개만 그림). */
public final class FirstPersonWings {
    private FirstPersonWings() {}

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null || ctx.matrixStack() == null || ctx.camera().isThirdPerson() || p.isInSneakingPose() || p.isInvisible()) return;
        float td = ctx.tickDelta();
        WingGeo.Pose q = WingPoses.pose(p, td);
        if (q == null || q.guard < 0.05 || q.open < 0.5) return;
        Vec3d cam = ctx.camera().getPos();
        Vec3d pos = p.getLerpedPos(td);
        float bodyYaw = MathHelper.lerpAngleDegrees(td, p.prevBodyYaw, p.bodyYaw);
        MatrixStack m = ctx.matrixStack();
        m.push();
        m.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - bodyYaw));
        m.scale(-1f, -1f, 1f);
        m.scale(0.9375f, 0.9375f, 0.9375f);
        m.translate(0, -1.501f, 0);
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        // 1인칭: 시야를 가리지 않게 조금 아래·앞으로 (방패를 든 것처럼 화면 아래쪽을 감쌈)
        m.translate(0, 7, -3);
        int light = WorldRenderer.getLightmapCoordinates(c.world, p.getBlockPos().up());
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        GeoRender.draw(m, imm, light, s -> {
            WingGeo.wing(s, 1, q);
            WingGeo.wing(s, -1, q);
        });
        m.pop();
        imm.draw();
    }
}
