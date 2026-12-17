package net.speedster.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.speedster.client.SpeedsterClientState;
import org.joml.Matrix4f;

import java.util.Deque;
import java.util.Map;

/**
 * 월드 연출:
 *  - 잔상: 블리츠 중 달린 자리마다 반투명 은빛 플레이어 실루엣 (최근일수록 진하게, 0.6초 뒤 사라짐)
 *  - 딜레이 타격 표식: 맞은 횟수만큼 겹겹이 도는 은빛 충격 고리
 */
public final class BlitzWorldRenderer {
    private BlitzWorldRenderer() {}

    private static final float[] SILVER = {0.78f, 0.86f, 1f};

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null || ctx.matrixStack() == null) return;
        if (SpeedsterClientState.TRAILS.isEmpty() && SpeedsterClientState.MARKS.isEmpty()) return;
        float td = ctx.tickDelta();
        long now = c.world.getTime();
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();

        for (Map.Entry<Integer, Deque<SpeedsterClientState.Snap>> en : SpeedsterClientState.TRAILS.entrySet()) {
            Entity e = c.world.getEntityById(en.getKey());
            if (!(e instanceof AbstractClientPlayerEntity pl) || pl.isInvisible()) continue;
            EntityRenderer<? super AbstractClientPlayerEntity> r = c.getEntityRenderDispatcher().getRenderer(pl);
            if (!(r instanceof PlayerEntityRenderer pr)) continue;
            PlayerEntityModel<AbstractClientPlayerEntity> model = pr.getModel();
            VertexConsumer vc = imm.getBuffer(RenderLayer.getEntityTranslucent(pl.getSkinTexture()));
            int k = 0;
            for (SpeedsterClientState.Snap s : en.getValue()) {
                k++;
                if (k == 1) continue;   // 가장 최근 것은 본인과 겹침
                if (s.pos().squaredDistanceTo(cam) < 1.4 * 1.4) continue;
                float age = (now - s.time()) + td;
                float a = Math.max(0f, 0.42f * (1f - age / 12f)) * (1f - k / 10f);
                if (a <= 0.01f) continue;
                m.push();
                m.translate(s.pos().x - cam.x, s.pos().y - cam.y, s.pos().z - cam.z);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f - s.bodyYaw()));
                m.scale(-1f, -1f, 1f);
                m.scale(0.9375f, 0.9375f, 0.9375f);
                m.translate(0, -1.501f, 0);
                model.sneaking = false;
                model.riding = false;
                model.handSwingProgress = 0;
                model.animateModel(pl, s.limbAngle(), s.limbDist(), 0f);
                model.setAngles(pl, s.limbAngle(), s.limbDist(), s.age(), s.headYaw() - s.bodyYaw(), s.pitch());
                model.render(m, vc, 0xF000F0, OverlayTexture.DEFAULT_UV, 0.72f, 0.82f, 1f, a);
                m.pop();
            }
        }
        imm.draw();

        if (!SpeedsterClientState.MARKS.isEmpty()) {
            m.push();
            m.translate(-cam.x, -cam.y, -cam.z);
            Matrix4f mat = m.peek().getPositionMatrix();
            VertexConsumer glow = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
            float t = now + td;
            for (Map.Entry<Integer, Integer> en : SpeedsterClientState.MARKS.entrySet()) {
                Entity e = c.world.getEntityById(en.getKey());
                if (!(e instanceof LivingEntity le)) continue;
                Vec3d base = le.getLerpedPos(td);
                int hits = Math.min(6, en.getValue());
                double r = le.getWidth() * 0.75 + 0.25;
                for (int i = 0; i < hits; i++) {
                    double y = le.getHeight() * (0.2 + 0.6 * (i + 0.5) / hits);
                    Vec3d axis = new Vec3d(Math.sin(t * 0.05 + i * 1.7) * 0.35, 1, Math.cos(t * 0.04 + i * 2.3) * 0.35).normalize();
                    double pulse = 1 + 0.06 * Math.sin(t * 0.3 + i);
                    Fx.softRing(glow, mat, base.add(0, y, 0), axis, r * pulse, 0.05, SILVER, 0.75f, 28, t * 0.1 + i);
                }
                Fx.glowBall(glow, mat, base.add(0, le.getHeight() * 0.5, 0), cam, 0.35 + 0.08 * hits, SILVER, 0.25f);
            }
            imm.draw(ModRenderLayers.ENERGY_RIBBON);
            m.pop();
        }
    }
}
