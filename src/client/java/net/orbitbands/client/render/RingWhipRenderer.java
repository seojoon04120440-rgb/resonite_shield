package net.orbitbands.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.BandsConfig;
import net.orbitbands.entity.RingWhipEntity;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;

/**
 * 에너지 채찍: 손에서 끝점까지 고리 다섯 개가 일렬로 이어지고, 그 사이를 빛의 심선이 잇는다.
 * 뻗는 동안은 물결치듯 휘었다가 다 뻗으면 팽팽해지고, 거둬들일 때 다시 출렁인다.
 */
public class RingWhipRenderer extends EntityRenderer<RingWhipEntity> {

    public RingWhipRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(RingWhipEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        Entity owner = e.getOwner();
        if (!(owner instanceof PlayerEntity p)) return;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d cam = this.dispatcher.camera.getPos();
        float prog = MathHelper.lerp(td, e.prevProgress, e.getProgress());
        if (prog <= 0.001f) return;

        // 손 위치 (오른팔 기준, 몸 회전 보간)
        float bodyYaw = MathHelper.lerpAngleDegrees(td, p.prevBodyYaw, p.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(bodyYaw), 0, MathHelper.cos(bodyYaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        Vec3d hand = p.getLerpedPos(td).add(0, p.getHeight() * 0.58, 0).add(right.multiply(-0.38)).add(fwd.multiply(0.35));

        Vec3d tip = e.getTip();
        Entity hooked = e.getHookedId() >= 0 ? e.getWorld().getEntityById(e.getHookedId()) : null;
        if (hooked != null) tip = hooked.getLerpedPos(td).add(0, hooked.getHeight() * 0.5, 0);
        Vec3d span = tip.subtract(hand);
        Vec3d end = hand.add(span.multiply(prog));
        Vec3d dir = span.lengthSquared() < 1.0E-6 ? fwd : span.normalize();
        Vec3d[] b = Fx.basis(dir);
        float time = e.age + td;
        boolean taut = e.getState() == RingWhipEntity.LATCHED_BLOCK || e.getState() == RingWhipEntity.LATCHED_ENTITY;
        int tint = e.getTint();
        // 금빛 채찍은 물결처럼 크게 너울대며 흐르고, 팽팽해져도 살짝 일렁인다
        boolean ember = tint != net.orbitbands.item.OrbitBandsItem.TINT_AZURE;
        double amp = taut ? (ember ? 0.12 : 0.05) : (ember ? 0.75 : 0.45) * (1.0 - prog) + (ember ? 0.18 : 0.08);
        float[] core = Targets.core(tint), edge = Targets.edge(tint);

        // 체인 경로 (물결)
        int samples = 24;
        Vec3d[] pts = new Vec3d[samples + 1];
        for (int i = 0; i <= samples; i++) {
            double f = i / (double) samples;
            double wave = Math.sin(f * Math.PI * 2.5 - time * 0.9) * amp * Math.sin(f * Math.PI);
            double wave2 = Math.cos(f * Math.PI * 1.5 - time * 0.7) * amp * 0.5 * Math.sin(f * Math.PI);
            pts[i] = hand.add(end.subtract(hand).multiply(f)).add(b[0].multiply(wave)).add(b[1].multiply(wave2));
        }

        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Vec3d camRel = cam.subtract(origin);
        for (int i = 0; i < samples; i++) {
            Vec3d a = pts[i].subtract(origin), c = pts[i + 1].subtract(origin);
            Fx.strip(vc, mat, a, c, camRel, 0.11, core, 0.55f, 0.55f);
            Fx.strip(vc, mat, a, c, camRel, 0.04, edge, 0.85f, 0.85f);
            if (ember) Fx.strip(vc, mat, a, c, camRel, 0.32, core, 0.18f, 0.18f);   // 불꽃 같은 넓은 번짐
        }
        Fx.glowBall(vc, mat, end.subtract(origin), camRel, 0.22, edge, 0.7f);

        // 체인 고리 다섯 개
        for (int k = 0; k < BandsConfig.WHIP_RINGS; k++) {
            double f = (k + 1) / (double) BandsConfig.WHIP_RINGS;
            int idx = (int) Math.round(f * samples);
            Vec3d c = pts[Math.min(samples, idx)];
            Vec3d d = pts[Math.min(samples, idx)].subtract(pts[Math.max(0, idx - 1)]);
            if (d.lengthSquared() < 1.0E-8) d = dir;
            FormationRenderer.drawRing(m, vcp, origin, c, d.normalize(), time * 25f + k * 50f, 0.19f, core, 1.0f,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE, 32);
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public boolean shouldRender(RingWhipEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(RingWhipEntity entity) {
        return RingMesh.BASE;
    }
}
