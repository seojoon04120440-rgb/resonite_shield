package net.tempestmaul.client.render;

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
import net.tempestmaul.entity.StormArcEntity;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * 벼락과 연쇄 번개 아크. 가산 합성, 흰 심 + 푸른/보라 번짐, 매 틱 깜빡이며 모양이 바뀐다.
 *  - BOLT: 하늘 28블록 위에서 지그재그로 꽂히는 줄기 + 아래로 갈라지는 가지 + 땅의 섬광 고리
 *  - ARC : 두 점 사이를 잇는 굵은 아크 + 가는 곁가닥
 */
public class StormArcRenderer extends EntityRenderer<StormArcEntity> {
    private static final float[] CORE = {0.42f, 0.78f, 1.0f};
    private static final float[] EDGE = {0.62f, 0.5f, 1.0f};
    /** 번개 깜빡임 패턴 (틱마다). */
    private static final float[] FLICKER = {1f, 0.55f, 1f, 0.9f, 0.4f, 0.85f, 0.6f, 0.35f, 0.5f, 0.25f, 0.2f, 0.12f, 0.06f, 0.0f};

    public StormArcRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(StormArcEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        int age = e.age;
        float life = MathHelper.clamp((age + td) / e.lifetime(), 0f, 1f);
        float flick = FLICKER[Math.min(FLICKER.length - 1, age)] * (1f - life * 0.3f);
        if (flick <= 0.01f) return;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d camRel = this.dispatcher.camera.getPos().subtract(origin);
        float s = e.getScale();
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        long seed = (long) age * 1013L + e.getId() * 31L;

        if (e.getKind() == StormArcEntity.BOLT) {
            Random r = new Random(e.getId() * 7L);
            Vec3d top = new Vec3d((r.nextDouble() - 0.5) * 6 * s, 28 * s, (r.nextDouble() - 0.5) * 6 * s);
            Vec3d ground = Vec3d.ZERO;
            Fx.lightning(vc, mat, top, ground, camRel, 2.2 * s, 0.12 * s, Fx.WHITE_HOT, CORE, flick, seed, 18);
            Fx.lightning(vc, mat, top.add(0.6, 0, -0.4), ground, camRel, 2.6 * s, 0.05 * s, Fx.WHITE_HOT, EDGE, flick * 0.7f, seed + 9, 14);
            // 가지
            Random br = new Random(seed * 13);
            for (int k = 0; k < 4; k++) {
                double f = 0.2 + br.nextDouble() * 0.6;
                Vec3d from = top.lerp(ground, f).add((br.nextDouble() - 0.5) * 1.5 * s, 0, (br.nextDouble() - 0.5) * 1.5 * s);
                Vec3d to = from.add((br.nextDouble() - 0.5) * 7 * s, -(2 + br.nextDouble() * 5) * s, (br.nextDouble() - 0.5) * 7 * s);
                Fx.lightning(vc, mat, from, to, camRel, 0.9 * s, 0.04 * s, Fx.WHITE_HOT, EDGE, flick * 0.8f, seed * 5 + k, 7);
            }
            // 땅 섬광
            float out = 1f - (1f - life) * (1f - life);
            Fx.glowBall(vc, mat, new Vec3d(0, 0.6, 0), camRel, (1.4 + 1.8 * out) * s, CORE, 0.8f * flick);
            Fx.softRing(vc, mat, new Vec3d(0, 0.06, 0), new Vec3d(0, 1, 0), (0.5 + 3.2 * out) * s, 0.18 * s, CORE, 0.9f * (1f - life), 48, 0);
            Fx.annulus(vc, mat, new Vec3d(0, 0.05, 0), new Vec3d(0, 1, 0), 1.6 * s, 1.6 * s, Fx.WHITE_HOT, 0.5f * flick, 0f, 32, 0);
        } else {
            Vec3d end = e.getEnd().subtract(origin);
            double len = end.length();
            int segs = Math.max(4, (int) (len * 2.2));
            Fx.lightning(vc, mat, Vec3d.ZERO, end, camRel, Math.min(1.2, len * 0.13) * s, 0.07 * s, Fx.WHITE_HOT, CORE, flick, seed, segs);
            Fx.lightning(vc, mat, Vec3d.ZERO, end, camRel, Math.min(1.5, len * 0.17) * s, 0.03 * s, Fx.WHITE_HOT, EDGE, flick * 0.7f, seed + 5, segs);
            Fx.glowBall(vc, mat, end, camRel, 0.7 * s, CORE, 0.7f * flick);
            Fx.glowBall(vc, mat, Vec3d.ZERO, camRel, 0.5 * s, CORE, 0.6f * flick);
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public boolean shouldRender(StormArcEntity entity, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(StormArcEntity entity) {
        return MaulMesh.BASE;
    }
}
