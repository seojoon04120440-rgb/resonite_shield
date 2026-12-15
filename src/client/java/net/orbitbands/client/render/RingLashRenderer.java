package net.orbitbands.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.BandsConfig;
import net.orbitbands.entity.RingLashEntity;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;

/**
 * 번개 사슬 휩쓸기.
 *  - 손에서 뻗은 사슬은 끝으로 갈수록 늦게 따라와 활처럼 휜다 (채찍처럼)
 *  - 고리 다섯 개 사이를 지그재그 번개가 잇고, 2틱마다 모양이 바뀐다
 *  - 지나간 자리에는 부채꼴 잔광이 남았다가 사라진다
 */
public class RingLashRenderer extends EntityRenderer<RingLashEntity> {
    private static final float LAG = 1.8f;   // 사슬 끝이 손보다 늦게 따라오는 정도 (틱)

    public RingLashRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(RingLashEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        Entity owner = e.getOwner();
        if (owner == null) return;
        float t = e.age + td;
        float reach = RingLashEntity.reachAt(t);
        if (reach <= 0.001f) return;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d cam = this.dispatcher.camera.getPos();
        Vec3d camRel = cam.subtract(origin);
        Vec3d chest = RingLashEntity.originOf(owner, owner.getLerpedPos(td));
        float[] core = Targets.core(OrbitBandsItem.TINT_AZURE), edge = Targets.edge(OrbitBandsItem.TINT_AZURE);
        float pitch = e.getLashPitch();
        double len = BandsConfig.LASH_RANGE * reach;

        int samples = 20;
        Vec3d[] pts = new Vec3d[samples + 1];
        for (int i = 0; i <= samples; i++) {
            float f = i / (float) samples;
            Vec3d dir = RingLashEntity.dirOf(e.angleAt(t - f * LAG), pitch);
            pts[i] = chest.add(dir.multiply(len * f)).subtract(origin);
        }

        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();

        // 부채꼴 잔광 (지나간 자리)
        int trail = 8;
        for (int j = 0; j < trail; j++) {
            float t0 = t - LAG - j * 0.45f, t1 = t - LAG - (j + 1) * 0.45f;
            if (t1 < BandsConfig.LASH_EXTEND_TICKS) break;
            Vec3d d0 = RingLashEntity.dirOf(e.angleAt(t0), pitch), d1 = RingLashEntity.dirOf(e.angleAt(t1), pitch);
            Vec3d c = chest.subtract(origin);
            float a0 = 0.32f * (1f - j / (float) trail), a1 = 0.32f * (1f - (j + 1) / (float) trail);
            Vec3d o0 = c.add(d0.multiply(len)), o1 = c.add(d1.multiply(len));
            Vec3d i0 = c.add(d0.multiply(len * 0.45)), i1 = c.add(d1.multiply(len * 0.45));
            Fx.v(vc, mat, i0, core, 0f); Fx.v(vc, mat, o0, edge, a0); Fx.v(vc, mat, o1, edge, a1); Fx.v(vc, mat, i1, core, 0f);
            // 바깥 테두리 띠
            Fx.strip(vc, mat, o0, o1, camRel, 0.18, core, a0 * 1.6f, a1 * 1.6f);
        }

        // 사슬 심선 + 번개
        for (int i = 0; i < samples; i++) {
            Fx.strip(vc, mat, pts[i], pts[i + 1], camRel, 0.14, core, 0.45f, 0.45f);
        }
        long seed = (long) (e.age / 2) * 31L + e.getId();
        int prevIdx = 0;
        for (int k = 0; k < BandsConfig.WHIP_RINGS; k++) {
            int idx = Math.round((k + 1) / (float) BandsConfig.WHIP_RINGS * samples);
            Fx.lightning(vc, mat, pts[prevIdx], pts[idx], camRel, 0.35, 0.035, Fx.WHITE_HOT, edge, 0.9f, seed + k, 6);
            prevIdx = idx;
        }
        // 끝에서 튀는 잔번개
        Vec3d tip = pts[samples];
        for (int k = 0; k < 3; k++) {
            java.util.Random r = new java.util.Random(seed * 7 + k);
            Vec3d to = tip.add((r.nextDouble() - 0.5) * 2.4, (r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 2.4);
            Fx.lightning(vc, mat, tip, to, camRel, 0.25, 0.025, Fx.WHITE_HOT, edge, 0.7f, seed * 3 + k, 4);
        }
        Fx.glowBall(vc, mat, tip, camRel, 0.55, edge, 0.6f);

        // 고리 다섯 개 (사슬 접선 방향으로 서서 빠르게 돈다)
        for (int k = 0; k < BandsConfig.WHIP_RINGS; k++) {
            int idx = Math.round((k + 1) / (float) BandsConfig.WHIP_RINGS * samples);
            Vec3d c = pts[idx];
            Vec3d d = pts[idx].subtract(pts[Math.max(0, idx - 1)]);
            if (d.lengthSquared() < 1.0E-8) continue;
            FormationRenderer.drawRing(m, vcp, Vec3d.ZERO, c, d.normalize(), t * 40f + k * 50f, 0.24f, core, 1.2f,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE, 32);
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public boolean shouldRender(RingLashEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(RingLashEntity entity) {
        return RingMesh.BASE;
    }
}
