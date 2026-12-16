package net.tremor.client.render;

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
import net.tremor.entity.TremorWaveEntity;
import org.joml.Matrix4f;

/**
 * 진동 충격파 (가산 합성).
 *  BLAST: 진행 방향을 축으로 겹겹이 뒤로 늘어선 고리 4장(뒤로 갈수록 커지고 옅어짐 = 공간이 일그러지는 잔상) + 가장자리 아크
 *  MEGA : 앞쪽 큰 고리 벽 여러 장 + 바깥으로 갈라지는 아크 + 가운데 굴절 원판
 *  BURST: 수평으로 퍼지는 고리 세 겹 + 구형 껍질 고리
 * 오버클럭: 고리가 푸른빛/금빛으로 번갈아, 아크도 두 색.
 */
public class TremorWaveRenderer extends EntityRenderer<TremorWaveEntity> {
    public TremorWaveRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(TremorWaveEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        float t = e.age + td;
        float life = MathHelper.clamp(t / Math.max(1, e.lifetime()), 0f, 1f);
        boolean oc = e.isOverclocked();
        float[] a = oc ? GauntletWorn.BLUE : GauntletWorn.CYAN, b = oc ? GauntletWorn.GOLD : new float[]{0.85f, 0.95f, 1f};
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Vec3d cam = this.dispatcher.camera.getPos().subtract(e.getLerpedPos(td));
        Vec3d dir = e.getDir();
        float size = e.currentSize(t);
        long seed = (long) e.age * 977 + e.getId();
        java.util.Random r = new java.util.Random(seed);

        switch (e.getKind()) {
            case TremorWaveEntity.BLAST -> {
                float fade = 1f - life * 0.6f;
                for (int i = 0; i < 4; i++) {
                    Vec3d c = dir.multiply(-i * 0.45);
                    double rr = size * (0.55 + i * 0.22) * (1 + 0.08 * Math.sin(t * 2 + i));
                    Fx.softRing(vc, mat, c, dir, rr, 0.07 + i * 0.03, (i & 1) == 0 ? a : b, (0.85f - i * 0.18f) * fade, 36, t * 0.6 + i);
                }
                Fx.annulus(vc, mat, Vec3d.ZERO, dir, size * 0.5, size * 0.5, a, 0.18f * fade, 0f, 24, 0);
                for (int k = 0; k < 3; k++) {
                    double ang = r.nextDouble() * Math.PI * 2;
                    Vec3d[] bs = basis(dir);
                    Vec3d p0 = bs[0].multiply(Math.cos(ang) * size * 0.6).add(bs[1].multiply(Math.sin(ang) * size * 0.6));
                    Vec3d p1 = p0.multiply(1.8).add(dir.multiply(-0.8));
                    Fx.lightning(vc, mat, p0, p1, cam, 0.15, 0.02, Fx.WHITE_HOT, (k & 1) == 0 ? a : b, 0.85f * fade, seed + k, 4);
                }
            }
            case TremorWaveEntity.MEGA -> {
                float fade = 1f - life * life;
                for (int i = 0; i < 5; i++) {
                    Vec3d c = dir.multiply(-i * 0.35);
                    double rr = size * (1 - i * 0.12) * (1 + 0.05 * Math.sin(t * 1.5 + i));
                    Fx.softRing(vc, mat, c, dir, rr, 0.12 + i * 0.04, (i & 1) == 0 ? a : b, (0.8f - i * 0.12f) * fade, 56, t * 0.3 + i);
                }
                Fx.annulus(vc, mat, Vec3d.ZERO, dir, size * 0.95, size * 0.95, a, 0.04f * fade, 0.2f * fade, 40, 0);
                Vec3d[] bs = basis(dir);
                for (int k = 0; k < 5 + e.getStage() * 2; k++) {
                    double ang = r.nextDouble() * Math.PI * 2;
                    Vec3d p0 = bs[0].multiply(Math.cos(ang) * size).add(bs[1].multiply(Math.sin(ang) * size));
                    Vec3d p1 = p0.multiply(1.35).add(dir.multiply(-1.2));
                    Fx.lightning(vc, mat, p0, p1, cam, 0.3, 0.03, Fx.WHITE_HOT, (k & 1) == 0 ? a : b, 0.9f * fade, seed * 3 + k, 5);
                }
            }
            default -> {
                float fade = (1f - life) * (1f - life);
                Vec3d up = new Vec3d(0, 1, 0);
                for (int i = 0; i < 3; i++) {
                    double rr = size * (1 - i * 0.22);
                    Fx.softRing(vc, mat, new Vec3d(0, 0.05 + i * 0.12, 0), up, rr, 0.25 - i * 0.05, (i & 1) == 0 ? a : b, 0.9f * fade, 64, 0);
                }
                Fx.softRing(vc, mat, Vec3d.ZERO, cam.lengthSquared() < 1.0E-6 ? up : cam.normalize(), size * 0.55, 0.18, b, 0.6f * fade, 48, 0);
                Fx.glowBall(vc, mat, new Vec3d(0, 0.5, 0), cam, 0.8 + size * 0.2, a, 0.5f * fade);
                for (int k = 0; k < 8; k++) {
                    double ang = Math.PI * 2 * k / 8 + e.getId();
                    Vec3d to = new Vec3d(Math.cos(ang) * size, 0.15, Math.sin(ang) * size);
                    Fx.lightning(vc, mat, new Vec3d(0, 0.2, 0), to, cam, 0.4, 0.035, Fx.WHITE_HOT, (k & 1) == 0 ? a : b, 0.9f * fade, seed + k, 6);
                }
            }
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    private static Vec3d[] basis(Vec3d n) {
        Vec3d ref = Math.abs(n.y) < 0.95 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0);
        Vec3d r = ref.crossProduct(n).normalize();
        return new Vec3d[]{r, n.crossProduct(r).normalize()};
    }

    @Override
    public boolean shouldRender(TremorWaveEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(TremorWaveEntity entity) {
        return GauntletMesh.BASE;
    }
}
