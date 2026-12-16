package net.kraken.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.kraken.client.sim.RigSim;
import net.kraken.client.sim.RigSims;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

/** 월드 렌더: 시뮬레이션된 모든 플레이어의 촉수 4개 (+ 강화형 잔상). 1인칭 내 촉수는 카메라 근처 뿌리 마디를 생략. */
public final class RigRenderer {
    private RigRenderer() {}

    private static final float[] EYE = {1.0f, 0.16f, 0.1f};
    private static final float[] EYE_R = {0.3f, 0.85f, 1.0f};
    private static final float[] AMBER = {0.35f, 0.8f, 1.0f};

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null || ctx.matrixStack() == null || RigSims.all().isEmpty()) return;
        float td = ctx.tickDelta();
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);

        for (RigSim s : RigSims.all()) {
            if (!s.initialized) continue;
            Entity e = c.world.getEntityById(s.ownerId);
            if (!(e instanceof AbstractClientPlayerEntity pl) || pl.isInvisible()) continue;
            if (e.squaredDistanceTo(cam) > 128 * 128) continue;
            boolean fp = pl == c.player && c.options.getPerspective().isFirstPerson();
            double r0 = 0.11 * (s.reinforced ? 1.06 : 1.0), r1 = 0.062 * (s.reinforced ? 1.06 : 1.0);
            // 접힌 상태에서는 소켓 밖으로 나온 짧은 마디 + 집게만, 펼칠수록 마디가 하나씩 밀려 나온다
            float ext = net.minecraft.util.math.MathHelper.lerp(td, s.extPrev, s.ext);
            int count = Math.max(4, Math.min(RigSim.N, Math.round(4 + (RigSim.N - 4) * (ext - 0.22f) / 0.78f)));
            for (int i = 0; i < RigSim.T; i++) {
                Vec3d[] pts = new Vec3d[count];
                for (int j = 0; j < count; j++) pts[j] = s.node(i, j, td);
                TentacleMesh.chain(m, imm, pts, r0, r1, p -> WorldRenderer.getLightmapCoordinates(c.world, BlockPos.ofFloored(p)),
                        fp ? 5 : 0, s.reinforced, s.clawOpen(i, td), s.spin[i] * 0.2f + i * 0.7f, s.reinforced ? EYE_R : EYE);
            }

        }
        imm.draw();
        // 강화형 잔상
        VertexConsumer glow = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        for (RigSim s : RigSims.all()) {
            if (!s.reinforced) continue;
            for (int i = 0; i < RigSim.T; i++) {
                if (!s.trailOn[i]) continue;
                Vec3d[] tr = s.trail[i];
                for (int k = 0; k + 1 < tr.length && tr[k + 1] != null; k++) {
                    float a0 = 0.6f * (1 - k / (float) tr.length), a1 = 0.6f * (1 - (k + 1) / (float) tr.length);
                    Fx.strip(glow, mat, tr[k], tr[k + 1], cam, 0.12 * (1 - k / 7.0), AMBER, a0, a1);
                }
            }
        }
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
        m.pop();
    }
}
