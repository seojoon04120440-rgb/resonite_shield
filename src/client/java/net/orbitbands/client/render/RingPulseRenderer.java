package net.orbitbands.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.entity.RingPulseEntity;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;

/** 공중 발판·충격파·전환·튕겨냄 파동. 커지면서 사라지는 가산 고리 + (발판은) 실제 고리 메시. */
public class RingPulseRenderer extends EntityRenderer<RingPulseEntity> {

    public RingPulseRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(RingPulseEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        float t = MathHelper.clamp((e.age + td) / e.lifetime(), 0f, 1f);
        float out = 1f - (1f - t) * (1f - t) * (1f - t);
        float fade = (float) Math.pow(1f - t, 1.4);
        int tint = e.getTint();
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        Vec3d axis = Vec3d.fromPolar(e.getAxisPitch(), e.getAxisYaw());
        Vec3d c = Vec3d.ZERO;
        float maxR = e.getMaxRadius();

        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        switch (e.getKind()) {
            case RingPulseEntity.STEP -> {
                double r = 0.35 + maxR * 0.6 * out;
                Fx.softRing(vc, mat, c, axis, r, 0.08, core, 0.9f * fade, 40, 0);
                Fx.annulus(vc, mat, c, axis, r * 0.8, r * 0.8, edge, 0.25f * fade, 0f, 32, 0);
            }
            case RingPulseEntity.SHOCKWAVE -> {
                for (int k = 0; k < 3; k++) {
                    float tk = MathHelper.clamp(t - k * 0.12f, 0f, 1f);
                    float ok = 1f - (1f - tk) * (1f - tk);
                    Vec3d ck = axis.multiply(ok * 3.0 + k * 0.4);
                    Fx.softRing(vc, mat, ck, axis, 0.4 + maxR * ok, 0.2 - k * 0.04, k == 0 ? edge : core,
                            (float) Math.pow(1f - tk, 1.3) * (0.9f - k * 0.2f), 64, 0);
                }
                Fx.annulus(vc, mat, c, axis, 0.5 + maxR * 0.6 * out, 0.5 + maxR * 0.6 * out, core, 0.3f * fade, 0f, 48, 0);
            }
            case RingPulseEntity.SWITCH -> {
                for (int k = 0; k < 2; k++) {
                    double r = 0.3 + maxR * out * (1 - k * 0.35);
                    Fx.softRing(vc, mat, c.add(0, k * 0.25 * out, 0), axis, r, 0.07, k == 0 ? core : edge, 0.85f * fade, 48, 0);
                }
            }
            case RingPulseEntity.SLAM -> {
                // 땅을 따라 퍼지는 번개 고리 두 겹 + 안쪽 섬광 원판 + 사방으로 갈라지는 번개 줄기
                Vec3d camRel = this.dispatcher.camera.getPos().subtract(e.getLerpedPos(td));
                for (int k = 0; k < 2; k++) {
                    float tk = MathHelper.clamp(t * 1.3f - k * 0.18f, 0f, 1f);
                    float ok = 1f - (1f - tk) * (1f - tk) * (1f - tk);
                    Fx.softRing(vc, mat, c.add(0, 0.05 + k * 0.1, 0), axis, 0.4 + maxR * ok, 0.28 - k * 0.1,
                            k == 0 ? edge : core, (float) Math.pow(1f - tk, 1.2) * 0.95f, 72, 0);
                }
                float flash = (float) Math.pow(Math.max(0f, 1f - t * 3f), 2);
                Fx.annulus(vc, mat, c.add(0, 0.06, 0), axis, maxR * 0.55, maxR * 0.55, Fx.WHITE_HOT, 0.6f * flash, 0f, 40, 0);
                Fx.glowBall(vc, mat, c.add(0, 0.8, 0), camRel, 1.4 + 1.6 * out, edge, 0.7f * flash + 0.1f * fade);
                long seed = (long) (e.age / 2) * 977L + e.getId();
                for (int k = 0; k < 10; k++) {
                    double a = Math.PI * 2 * k / 10 + e.getId() * 0.7;
                    double r = (0.5 + maxR * 0.95 * out);
                    Vec3d to = c.add(Math.cos(a) * r, 0.15, Math.sin(a) * r);
                    Fx.lightning(vc, mat, c.add(0, 0.15, 0), to, camRel, 0.45, 0.05, Fx.WHITE_HOT, edge, 0.95f * fade, seed + k, 7);
                }
                // 하늘로 치솟는 번개 몇 줄기 (처음 잠깐)
                if (t < 0.4f) {
                    for (int k = 0; k < 3; k++) {
                        double a = Math.PI * 2 * k / 3 + e.age;
                        Vec3d top = c.add(Math.cos(a) * 1.2, 4.5 + k, Math.sin(a) * 1.2);
                        Fx.lightning(vc, mat, c.add(0, 0.2, 0), top, camRel, 0.6, 0.06, Fx.WHITE_HOT, edge,
                                (1f - t / 0.4f), seed * 5 + k, 9);
                    }
                }
            }
            case RingPulseEntity.PUNCH -> {
                // 주먹 앞으로 겹겹이 튀어 나가는 고리 세 겹 + 번개 꽃
                Vec3d camRel = this.dispatcher.camera.getPos().subtract(e.getLerpedPos(td));
                for (int k = 0; k < 3; k++) {
                    float tk = MathHelper.clamp(t * 1.4f - k * 0.12f, 0f, 1f);
                    float ok = 1f - (1f - tk) * (1f - tk);
                    Vec3d ck = axis.multiply(0.2 + ok * (1.2 + k * 0.6));
                    Fx.softRing(vc, mat, ck, axis, 0.25 + 0.5 * ok * (1 + k * 0.4), 0.09, k == 0 ? Fx.WHITE_HOT : edge,
                            (float) Math.pow(1f - tk, 1.3), 48, 0);
                }
                long seed = (long) e.age * 131L + e.getId();
                Vec3d front = axis.multiply(1.4 * out);
                for (int k = 0; k < 6; k++) {
                    java.util.Random r = new java.util.Random(seed + k);
                    Vec3d to = front.add(axis.multiply(0.6)).add((r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 1.6);
                    Fx.lightning(vc, mat, front.multiply(0.3), to, camRel, 0.25, 0.03, Fx.WHITE_HOT, edge, 0.9f * fade, seed * 3 + k, 5);
                }
                Fx.glowBall(vc, mat, front, camRel, 0.5 + 0.6 * out, edge, 0.8f * fade);
            }
            default -> Fx.softRing(vc, mat, c, axis, 0.2 + maxR * out, 0.06, edge, 0.9f * fade, 32, 0);
        }

        if (e.getKind() == RingPulseEntity.STEP) {
            // 발밑에 잠깐 나타나는 진짜 고리 발판
            float s = (0.38f + 0.12f * out);
            m.push();
            FormationRenderer.drawRing(m, vcp, Vec3d.ZERO, c, axis, e.age * 20f, s, core, 1.1f * fade + 0.2f,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE, 40);
            m.pop();
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public boolean shouldRender(RingPulseEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        // 강하 충격파는 중심이 화면 밖이어도 고리가 화면에 걸친다
        return entity.getKind() == RingPulseEntity.SLAM || super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public Identifier getTexture(RingPulseEntity entity) {
        return RingMesh.BASE;
    }
}
