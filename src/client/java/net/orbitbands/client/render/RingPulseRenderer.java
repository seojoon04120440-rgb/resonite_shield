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
    public Identifier getTexture(RingPulseEntity entity) {
        return RingMesh.BASE;
    }
}
