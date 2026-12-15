package net.gatering.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.gatering.GateConfig;
import net.gatering.entity.PortalEntity;
import net.gatering.item.GateRingItem;
import net.gatering.logic.GateLogic;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

/**
 * 반지를 들고 있으면 우클릭 시 포털이 열릴 자리에 회전하는 금빛 조준 링을 그린다 (서버와 같은 aim 계산).
 * 점선 원 + 안쪽 작은 원 + 다음 포털 번호를 뜻하는 눈금.
 */
public final class AimPreview {
    private AimPreview() {}

    private static final float[] GOLD = {1.0f, 0.62f, 0.12f};
    private static final float[] HOT = {1.0f, 0.88f, 0.5f};

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null || c.world == null || c.currentScreen != null || ctx.matrixStack() == null) return;
        if (GateRingItem.held(c.player).isEmpty() || c.player.isSpectator()) return;
        Vec3d[] a = GateLogic.aim(c.player, GateConfig.PLACE_RANGE);
        Vec3d cam = ctx.camera().getPos();
        float t = c.world.getTime() + ctx.tickDelta();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        m.push();
        m.translate(a[0].x - cam.x, a[0].y - cam.y, a[0].z - cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Vec3d camRel = cam.subtract(a[0]);
        Vec3d[] b = PortalEntity.basis(a[1]);
        double R = GateConfig.PORTAL_RADIUS;
        int dashes = 24;
        double spin = t * 0.08;
        for (int i = 0; i < dashes; i++) {
            double a0 = spin + Math.PI * 2 * i / dashes, a1 = a0 + Math.PI * 2 / dashes * 0.55;
            Vec3d p0 = b[0].multiply(Math.cos(a0) * R).add(b[1].multiply(Math.sin(a0) * R));
            Vec3d p1 = b[0].multiply(Math.cos(a1) * R).add(b[1].multiply(Math.sin(a1) * R));
            Fx.strip(vc, mat, p0, p1, camRel, 0.035, i % 6 == 0 ? HOT : GOLD, 0.7f, 0.7f);
        }
        Fx.softRing(vc, mat, Vec3d.ZERO, a[1], R * 0.25, 0.02, GOLD, 0.5f, 24, 0);
        Fx.glowBall(vc, mat, Vec3d.ZERO, camRel, 0.12, HOT, 0.8f);
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }
}
