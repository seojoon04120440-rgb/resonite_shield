package net.tremor.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.tremor.TremorMod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 진동 건틀릿 3D 메시. 좌표는 플레이어 팔 모델 기준 px (팔 상자: x -2~2, y -2(어깨)~10(손끝), z -2(앞)~2).
 *  - 팔토시 (y 3.6~9.6): 팔각 판에 1px 마다 늑골 띠
 *  - 손목 테 (9.6~10.4)
 *  - 손끝 나팔형 진동 방사기 (10.4~12.2): 벌어진 테 안에 발광 원판
 *  - 팔 바깥쪽(+X) 외계 코어 포드 + 방사기까지 이어지는 관 두 줄
 * 텍스처 64x32: 금속 [0,32) · 방사기 [32,48) · 코어 [48,64). 오른팔은 X 를 뒤집어 그린다(포드가 바깥쪽).
 */
public final class GauntletMesh {
    private GauntletMesh() {}

    public static final Identifier BASE = TremorMod.id("textures/entity/tremor_gauntlet_base.png");
    public static final Identifier GLOW = TremorMod.id("textures/entity/tremor_gauntlet_glow.png");
    private static final float TW = 64f, TH = 32f;

    private record Quad(Vector3f[] p, Vector3f[] n, float[] u, float[] v) {}

    private static final List<Quad> QUADS = new ArrayList<>();

    private static final float[][] SLEEVE;
    static {
        List<float[]> l = new ArrayList<>();
        l.add(new float[]{0f, 3.6f});
        l.add(new float[]{2.55f, 3.6f});
        for (int k = 0; k < 6; k++) {
            float y = 3.8f + k;
            l.add(new float[]{2.7f, y});
            l.add(new float[]{2.7f, y + 0.6f});
            l.add(new float[]{2.88f, y + 0.7f});
            l.add(new float[]{2.88f, y + 0.95f});
        }
        l.add(new float[]{3.05f, 9.7f});
        l.add(new float[]{3.05f, 10.4f});
        l.add(new float[]{2.4f, 10.5f});
        SLEEVE = l.toArray(new float[0][]);
    }
    private static final float[][] EMITTER = {{2.2f, 10.4f}, {2.5f, 11.2f}, {3.1f, 12.1f}, {2.8f, 12.25f}, {2.2f, 11.6f}, {1.7f, 11.5f}, {0f, 11.5f}};
    private static final float[][] POD = {{0f, -0.7f}, {1.2f, -0.7f}, {1.35f, -0.45f}, {1.35f, 0.45f}, {1.2f, 0.7f}, {0.6f, 0.85f}, {0f, 0.85f}};
    private static final float[][] TUBE = {{0f, 0f}, {0.32f, 0f}, {0.32f, 1f}, {0f, 1f}};

    /** axis 0=X,1=Y,2=Z. region = 텍스처 u 범위(px). */
    private static void lathe(Vector3f c, int axis, float[][] prof, int segs, float u0, float u1, float hScale) {
        float total = 0;
        float[] acc = new float[prof.length];
        for (int i = 1; i < prof.length; i++) {
            total += (float) Math.hypot(prof[i][0] - prof[i - 1][0], prof[i][1] - prof[i - 1][1]);
            acc[i] = total;
        }
        double off = Math.PI / segs;
        for (int s = 0; s < segs; s++) {
            double a0 = off + Math.PI * 2 * s / segs, a1 = off + Math.PI * 2 * (s + 1) / segs;
            for (int i = 0; i < prof.length - 1; i++) {
                float[] pa = prof[i], pb = prof[i + 1];
                Vector3f q0 = pt(c, axis, pa[0], pa[1] * hScale, a0), q1 = pt(c, axis, pa[0], pa[1] * hScale, a1);
                Vector3f q2 = pt(c, axis, pb[0], pb[1] * hScale, a1), q3 = pt(c, axis, pb[0], pb[1] * hScale, a0);
                float dh = (pb[1] - pa[1]) * hScale, dr = pb[0] - pa[0];
                float len = (float) Math.sqrt(dh * dh + dr * dr);
                if (len < 1.0E-5f) continue;
                float nr = dh / len, nh = -dr / len;
                Vector3f n0 = dir(axis, nr, nh, (a0 + a1) / 2);
                float ua = (u0 + (u1 - u0) * ((float) s / segs * 2 % 1f)) / TW, ub = ua + (u1 - u0) * (2f / segs) / TW;
                float va = acc[i] / total * 32f / TH, vb = acc[i + 1] / total * 32f / TH;
                QUADS.add(new Quad(new Vector3f[]{q0, q1, q2, q3}, new Vector3f[]{n0, n0, n0, n0},
                        new float[]{ua, ub, ub, ua}, new float[]{va, va, vb, vb}));
            }
        }
    }

    private static Vector3f pt(Vector3f c, int axis, float r, float h, double a) {
        float ca = (float) Math.cos(a) * r, sa = (float) Math.sin(a) * r;
        return switch (axis) {
            case 0 -> new Vector3f(c.x + h, c.y + ca, c.z + sa);
            case 1 -> new Vector3f(c.x + ca, c.y + h, c.z + sa);
            default -> new Vector3f(c.x + ca, c.y + sa, c.z + h);
        };
    }

    private static Vector3f dir(int axis, float nr, float nh, double a) {
        float ca = (float) Math.cos(a) * nr, sa = (float) Math.sin(a) * nr;
        return switch (axis) {
            case 0 -> new Vector3f(nh, ca, sa);
            case 1 -> new Vector3f(ca, nh, sa);
            default -> new Vector3f(ca, sa, nh);
        };
    }

    // 정적 필드가 다 채워진 뒤에 만든다
    static {
        lathe(new Vector3f(0, 0, 0), 1, SLEEVE, 8, 0, 32, 1f);
        lathe(new Vector3f(0, 0, 0), 1, EMITTER, 16, 32, 48, 1f);
        lathe(new Vector3f(3.25f, 6.6f, 0), 0, POD, 10, 48, 64, 1f);
        lathe(new Vector3f(2.75f, 7.2f, 1.1f), 1, TUBE, 6, 0, 8, 3.3f);
        lathe(new Vector3f(2.75f, 7.2f, -1.1f), 1, TUBE, 6, 0, 8, 3.3f);
    }

    /**
     * 원점 = 팔 모델 원점(어깨 회전축), 단위 변환 포함.
     * @param mirror 오른팔이면 true (포드가 바깥쪽 -X 로)
     * @param glowRgb 발광 색 (오버클럭은 금빛 섞임)
     */
    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, boolean mirror, float[] glowRgb, float glow) {
        m.push();
        m.scale(mirror ? -1 / 16f : 1 / 16f, 1 / 16f, 1 / 16f);
        MatrixStack.Entry e = m.peek();
        emit(vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE)), e.getPositionMatrix(), e.getNormalMatrix(), light, overlay, 255, 255, 255);
        if (glow > 0.01f) {
            emit(vcp.getBuffer(RenderLayer.getEyes(GLOW)), e.getPositionMatrix(), e.getNormalMatrix(), light, overlay,
                    (int) Math.min(255, glowRgb[0] * 255 * glow), (int) Math.min(255, glowRgb[1] * 255 * glow), (int) Math.min(255, glowRgb[2] * 255 * glow));
        }
        m.pop();
    }

    private static void emit(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int light, int overlay, int r, int g, int b) {
        for (Quad q : QUADS) {
            for (int k = 0; k < 4; k++) {
                Vector3f p = q.p[k], n = q.n[k];
                vc.vertex(pos, p.x, p.y, p.z).color(r, g, b, 255).texture(q.u[k], q.v[k]).overlay(overlay).light(light)
                        .normal(nrm, n.x, n.y, n.z).next();
            }
        }
    }
}
