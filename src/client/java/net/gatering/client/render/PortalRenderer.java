package net.gatering.client.render;

import net.gatering.GateConfig;
import net.gatering.entity.PortalEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * 포털 (가산 합성).
 *  - 열릴 때: 불꽃 머리가 원을 따라 돌며 테두리를 "깎아" 나가고, 머리에서 불티가 바깥으로 튄다
 *  - 열린 뒤: 서로 반대로 도는 이중 불꽃 테 + 안쪽 은은한 금빛 막 + 천천히 도는 룬 살 + 테에서 접선으로 흩날리는 불티
 *  - 연결 안 된 포털(짝 대기)은 막 없이 테만 숨 쉬듯 깜빡인다
 *  - 닫힐 때: 원이 한 점으로 빠르게 오므라들며 마지막에 절단 섬광
 * 색: 깎기·전투는 금빛, 셔터는 금빛+흰 심, 웨이포인트 관문은 금빛+청록 막.
 */
public class PortalRenderer extends EntityRenderer<PortalEntity> {
    private static final float[] GOLD = {1.0f, 0.6f, 0.1f};
    private static final float[] HOT = {1.0f, 0.88f, 0.5f};
    private static final float[] EMBER = {1.0f, 0.35f, 0.05f};
    private static final float[] TEAL = {0.2f, 0.85f, 0.8f};

    public PortalRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(PortalEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        float t = e.age + td;
        Vec3d n = e.getNormal();
        Vec3d[] b = PortalEntity.basis(n);
        Vec3d camRel = this.dispatcher.camera.getPos().subtract(e.getLerpedPos(td));
        float open = e.openProgress(td);
        float close = 1f;
        if (e.isClosing()) {
            float ct = MathHelper.clamp((e.age - e.getCloseAge() + td) / GateConfig.CLOSE_TICKS, 0f, 1f);
            close = 1f - ct * ct;
        }
        float R = e.getRadius() * close;
        if (R < 0.02f && !e.isClosing()) return;
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        byte kind = e.getKind();
        boolean linked = e.isLinked() || kind == PortalEntity.CUT || kind == PortalEntity.STEP || kind == PortalEntity.GATE_EXIT
                || kind == PortalEntity.SHUTTER_EXIT;
        float breathe = linked ? 1f : 0.55f + 0.45f * MathHelper.sin(t * 0.35f);

        // 안쪽 막
        if (linked && open >= 1f) {
            float[] film = kind == PortalEntity.GATE || kind == PortalEntity.GATE_EXIT ? TEAL : GOLD;
            Fx.annulus(vc, mat, Vec3d.ZERO, n, R * 0.96, R * 0.96, film, 0.05f * close, 0.2f * close, 40, 0);
            // 룬 살: 천천히 도는 바큇살과 안쪽 고리
            for (int k = 0; k < 8; k++) {
                double a = t * 0.02 + k * Math.PI / 4;
                Vec3d dir = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a)));
                Fx.strip(vc, mat, dir.multiply(R * 0.32), dir.multiply(R * 0.82), camRel, 0.025, GOLD, 0.0f, 0.35f * close);
            }
            Fx.softRing(vc, mat, Vec3d.ZERO, n, R * 0.62, 0.03, GOLD, 0.35f * close, 48, 0);
            Fx.softRing(vc, mat, Vec3d.ZERO, n, R * 0.34, 0.025, HOT, 0.3f * close, 32, 0);
        }

        // 이중 불꽃 테 (열리는 동안은 열린 만큼만)
        double arc = Math.PI * 2 * open;
        drawSparkRim(vc, mat, b, camRel, R, arc, t * 0.22, 64, 0.06, breathe * close, e.getId());
        drawSparkRim(vc, mat, b, camRel, R * 0.93, arc, -t * 0.31 + 1.7, 48, 0.04, 0.8f * breathe * close, e.getId() * 3L);

        // 깎는 머리 + 머리에서 튀는 불티
        if (open < 1f) {
            Vec3d head = b[0].multiply(Math.cos(arc) * R).add(b[1].multiply(Math.sin(arc) * R));
            Fx.glowBall(vc, mat, head, camRel, 0.45, HOT, 0.9f);
            Random r = new Random((long) e.age * 31 + e.getId());
            for (int k = 0; k < 10; k++) {
                Vec3d out = head.add(b[0].multiply((r.nextDouble() - 0.5) * 0.9)).add(b[1].multiply((r.nextDouble() - 0.5) * 0.9))
                        .add(n.multiply((r.nextDouble() - 0.2) * 0.5));
                Fx.strip(vc, mat, head, out, camRel, 0.018, k % 3 == 0 ? HOT : GOLD, 0.9f, 0f);
            }
        }

        // 테에서 접선 방향으로 흩날리는 불티
        if (open >= 1f && !e.isClosing()) {
            for (int k = 0; k < 18; k++) {
                double seed = k * 2.399;
                double phase = (t * 0.07 + k * 0.137) % 1.0;
                double a = seed + t * 0.22 + phase * 0.6;
                Vec3d dir = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a)));
                Vec3d tan = b[0].multiply(-Math.sin(a)).add(b[1].multiply(Math.cos(a)));
                Vec3d p0 = dir.multiply(R + phase * 0.5).add(tan.multiply(phase * 0.6)).add(n.multiply(phase * 0.15 * ((k & 1) == 0 ? 1 : -1)));
                Vec3d p1 = p0.add(tan.multiply(0.18)).add(dir.multiply(0.06));
                float a0 = (float) ((1 - phase) * 0.9) * breathe;
                Fx.strip(vc, mat, p0, p1, camRel, 0.02, phase < 0.3 ? HOT : EMBER, a0, 0f);
            }
        }

        // 닫힘 섬광
        if (e.isClosing()) {
            float ct = MathHelper.clamp((e.age - e.getCloseAge() + td) / GateConfig.CLOSE_TICKS, 0f, 1f);
            Fx.glowBall(vc, mat, Vec3d.ZERO, camRel, 0.4 + 1.2 * ct, HOT, (1f - ct) * 0.9f);
            Fx.strip(vc, mat, b[0].multiply(-e.getRadius() * (1 - ct)), b[0].multiply(e.getRadius() * (1 - ct)), camRel, 0.05, HOT, 0.9f * (1 - ct), 0.9f * (1 - ct));
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    /** 테를 짧은 불꽃 조각들로: 조각마다 길이·밝기가 깜빡이고 전체가 돈다. */
    private static void drawSparkRim(VertexConsumer vc, Matrix4f mat, Vec3d[] b, Vec3d cam, double R, double arc, double spin,
                                     int segs, double hw, float alpha, long seed) {
        int n = Math.max(2, (int) Math.ceil(segs * arc / (Math.PI * 2)));
        for (int i = 0; i < n; i++) {
            double a0 = arc * i / n, a1 = arc * (i + 0.8) / n;
            double flick = 0.55 + 0.45 * Math.sin(spin * 7 + i * 1.7 + seed);
            double r0 = R * (1 + 0.03 * Math.sin(spin * 5 + i)), r1 = R * (1 + 0.03 * Math.sin(spin * 5 + i + 1));
            Vec3d p0 = b[0].multiply(Math.cos(a0 + spin) * r0).add(b[1].multiply(Math.sin(a0 + spin) * r0));
            Vec3d p1 = b[0].multiply(Math.cos(a1 + spin) * r1).add(b[1].multiply(Math.sin(a1 + spin) * r1));
            float a = (float) (alpha * flick);
            Fx.strip(vc, mat, p0, p1, cam, hw * 3.0, GOLD, a * 0.35f, a * 0.35f);
            Fx.strip(vc, mat, p0, p1, cam, hw, (i % 4 == 0) ? HOT : GOLD, a, a);
        }
    }

    @Override
    public boolean shouldRender(PortalEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(PortalEntity entity) {
        return GateRingMesh.BASE;
    }
}
