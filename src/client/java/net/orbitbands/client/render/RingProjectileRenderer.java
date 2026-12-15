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
import net.orbitbands.entity.RingProjectileEntity;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * 날아가는 고리: 원반처럼 비스듬히 누워 빠르게 회전 + 뒤에 가산 합성 에너지 리본 (나선 한 가닥 + 심선).
 * 색은 고리의 금빛/푸른빛을 따라간다.
 */
public class RingProjectileRenderer extends EntityRenderer<RingProjectileEntity> {

    public RingProjectileRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.15f;
    }

    @Override
    public void render(RingProjectileEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        List<Vec3d> path = e.getTrailPoints(td);
        int tint = e.getTint();
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        Vec3d cam = this.dispatcher.camera.getPos();
        Vec3d origin = e.getLerpedPos(td);
        float time = e.age + td;

        // ── 잔상 리본 ──
        if (path.size() >= 3) {
            VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
            Matrix4f mat = m.peek().getPositionMatrix();
            Vec3d camRel = cam.subtract(origin);
            int n = path.size();
            Vec3d prev = null;
            float prevA = 0;
            for (int i = 0; i < n; i++) {
                Vec3d t = i == 0 ? path.get(0).subtract(path.get(1)) : path.get(i - 1).subtract(path.get(i));
                if (t.lengthSquared() < 1.0E-8) t = new Vec3d(0, 0, 1);
                Vec3d[] b = Fx.basis(t);
                float f = i / (float) (n - 1);
                double ph = time * 0.7 + i * 0.6 + e.getId();
                double r = 0.18 * (1 - 0.4 * f);
                Vec3d c = path.get(i).subtract(origin).add(b[0].multiply(Math.cos(ph) * r)).add(b[1].multiply(Math.sin(ph) * r));
                float a = (float) Math.pow(1 - f, 1.5) * 0.8f * Math.min(1f, f * 6f + 0.3f);
                if (prev != null) {
                    Fx.strip(vc, mat, prev, c, camRel, 0.12 * (1 - 0.7 * f), core, prevA, a);
                    Fx.strip(vc, mat, path.get(i - 1).subtract(origin), path.get(i).subtract(origin), camRel, 0.05, edge, prevA * 0.7f, a * 0.7f);
                }
                prev = c;
                prevA = a;
            }
        }

        // ── 고리 몸체 ──
        Vec3d v = path.size() >= 2 ? path.get(0).subtract(path.get(1)) : e.getVelocity();
        if (v.lengthSquared() < 1.0E-6) v = new Vec3d(0, 0, 1);
        v = v.normalize();
        Vec3d side = v.crossProduct(new Vec3d(0, 1, 0));
        side = side.lengthSquared() < 1.0E-4 ? new Vec3d(1, 0, 0) : side.normalize();
        double tilt = (e.getId() % 2 == 0 ? 1 : -1) * 0.55;
        Vec3d axis = new Vec3d(0, 1, 0).multiply(Math.cos(tilt)).add(side.multiply(Math.sin(tilt))).normalize();

        m.push();
        m.translate(0, RingProjectileEntity.CENTER_Y, 0);
        m.multiply(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f((float) axis.x, (float) axis.y, (float) axis.z)));
        m.multiply(new Quaternionf().rotationZ(time * 52f * MathHelper.RADIANS_PER_DEGREE * (e.isReturning() ? -1 : 1)));
        float s = e.isVolley() ? 0.32f : 0.27f;
        m.scale(s, s, s);
        RingMesh.render(m, vcp, LightmapTextureManager.MAX_LIGHT_COORDINATE, core, 1.1f, 40);
        m.pop();

        // 고리 둘레의 빛 테
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Fx.softRing(vc, mat, new Vec3d(0, RingProjectileEntity.CENTER_Y, 0), axis, s * 1.05, 0.05, edge, 0.45f, 32, time * 0.3);
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public Identifier getTexture(RingProjectileEntity entity) {
        return RingMesh.BASE;
    }
}
