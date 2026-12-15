package net.tempestmaul.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.tempestmaul.entity.MaulEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Iterator;

/**
 * 던진 폭풍추.
 *  - 날아갈 때: 머리를 축으로 빙글빙글 공중제비를 돌며, 뒤로 푸른 가산 리본 잔상 + 리본을 타고 흐르는 번개
 *  - 돌아올 때: 머리를 앞세우고 자루 방향으로 회전하며 날아온다
 *  - 박혔을 때: 머리가 묻히고 자루가 선다. 박히는 순간 부르르 떨다 멈추고, 가끔 지직거린다
 * 머리 주변에는 늘 작은 번개가 튄다 (2틱마다 모양이 바뀜).
 */
public class MaulEntityRenderer extends EntityRenderer<MaulEntity> {
    private static final float[] CORE = {0.42f, 0.78f, 1.0f};
    private static final float[] EDGE = {0.6f, 0.55f, 1.0f};

    public MaulEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(MaulEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        float t = e.age + td;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d cam = this.dispatcher.camera.getPos();
        Vec3d camRel = cam.subtract(origin);
        float half = e.getHeight() * 0.5f;
        Vec3d headCenter;

        m.push();
        m.translate(0, half, 0);
        byte state = e.getState();
        if (state == MaulEntity.PLANTED) {
            float wobble = (float) (Math.exp(-(e.clientStateAge + td) * 0.25) * Math.sin((e.clientStateAge + td) * 2.2) * 9.0);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getPlantYaw()));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(e.getPlantTilt() + wobble));
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180f));
            m.translate(0, -MaulMesh.HEAD_Y / 16f + 0.12f, 0);
            headCenter = Vec3d.ZERO;
        } else {
            Vec3d v = e.getVelocity();
            if (v.lengthSquared() < 1.0E-6) v = new Vec3d(0, 0, 1);
            Vec3d dir = v.normalize();
            if (state == MaulEntity.RETURNING) {
                // 머리(+Y 끝)를 진행 방향으로, 자루 축으로 회전
                m.multiply(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f((float) dir.x, (float) dir.y, (float) dir.z)));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * 40f));
                m.translate(0, -MaulMesh.HEAD_Y / 16f, 0);
            } else {
                // 공중제비: 진행 방향을 앞으로 두고 옆축으로 돈다. 회전 중심은 머리 쪽
                float yawDeg = (float) (MathHelper.atan2(dir.x, dir.z) * MathHelper.DEGREES_PER_RADIAN);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yawDeg));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t * 48f));
                m.translate(0, -10f / 16f, 0);
            }
            headCenter = Vec3d.ZERO;
        }
        MaulMesh.render(m, vcp, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV,
                state == MaulEntity.PLANTED ? 0.7f + 0.2f * MathHelper.sin(t * 0.2f) : 1.25f);
        m.pop();

        // ── 가산 합성 연출 ──
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Vec3d c = new Vec3d(0, half, 0);
        if (state != MaulEntity.PLANTED) {
            // 리본 잔상 (월드 위치 기록 → 원점 기준)
            Vec3d prev = c;
            int i = 0, n = e.trail.size();
            Iterator<Vec3d> it = e.trail.iterator();
            while (it.hasNext()) {
                Vec3d p = it.next().subtract(origin);
                float fa = 1f - i / (float) Math.max(1, n), fb = 1f - (i + 1) / (float) Math.max(1, n);
                Fx.strip(vc, mat, prev, p, camRel, 0.34 * fa + 0.04, CORE, 0.55f * fa, 0.55f * fb);
                Fx.strip(vc, mat, prev, p, camRel, 0.1 * fa + 0.02, Fx.WHITE_HOT, 0.7f * fa, 0.7f * fb);
                if (i < 6 && i % 2 == 0) {
                    Fx.lightning(vc, mat, prev, p, camRel, 0.25, 0.025, Fx.WHITE_HOT, EDGE, 0.8f * fa, (long) (e.age / 2) * 17 + i, 4);
                }
                prev = p;
                i++;
            }
            Fx.glowBall(vc, mat, c, camRel, 0.75, CORE, 0.45f);
        } else {
            Fx.softRing(vc, mat, new Vec3d(0, 0.05, 0), new Vec3d(0, 1, 0), 0.9 + 0.1 * Math.sin(t * 0.3), 0.08, CORE, 0.45f, 40, 0);
        }
        // 머리에서 튀는 잔번개
        long seed = (long) (e.age / 2) * 7919L + e.getId();
        java.util.Random r = new java.util.Random(seed);
        int sparks = state == MaulEntity.PLANTED ? (r.nextFloat() < 0.35f ? 2 : 0) : 3;
        Vec3d hc = state == MaulEntity.PLANTED ? new Vec3d(0, 0.15, 0) : c;
        for (int k = 0; k < sparks; k++) {
            Vec3d to = hc.add((r.nextDouble() - 0.5) * 1.4, (r.nextDouble() - 0.3) * 1.2, (r.nextDouble() - 0.5) * 1.4);
            Fx.lightning(vc, mat, hc, to, camRel, 0.18, 0.02, Fx.WHITE_HOT, EDGE, 0.9f, seed * 3 + k, 4);
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public boolean shouldRender(MaulEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(MaulEntity entity) {
        return MaulMesh.BASE;
    }
}
