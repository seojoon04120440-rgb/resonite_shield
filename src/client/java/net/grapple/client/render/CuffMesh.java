package net.grapple.client.render;

import net.grapple.GrappleMod;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 그래플 커프 3D 메시. 좌표는 플레이어 팔 모델 기준 px (팔 상자: x -2~2, y -2(어깨)~10(손끝), z -2(앞)~2).
 * 왼팔 기준: +X = 팔 바깥쪽, -X = 손바닥 쪽. 오른팔은 X 를 뒤집어 그린다.
 *  - 손목 커프 (y 6.0~9.5): 12각 황동 띠, 양끝 테·가운데 홈
 *  - 팔 바깥쪽 장력 실패(스풀): 톱니 테 두 장 + 나노 섬유가 감긴 드럼, 강철 축. 줄을 내보내거나 감을 때 돈다 (따로 그림)
 *  - 손바닥 쪽 공압 노즐: 손끝 방향으로 뻗은 총구 (줄이 여기서 나간다)
 *  - 손등 쪽 압축 공기통 + 노즐로 이어지는 관, 앞쪽 압력계 (호박색 발광)
 * 텍스처 64x32: 황동 [0,32) · 강철 [32,48) · 섬유/유리 [48,64).
 */
public final class CuffMesh {
    private CuffMesh() {}

    public static final Identifier BASE = GrappleMod.id("textures/entity/grapple_cuffs_base.png");
    public static final Identifier GLOW = GrappleMod.id("textures/entity/grapple_cuffs_glow.png");
    private static final float TW = 64f, TH = 32f;
    /** 스풀 회전축 (팔 px) */
    public static final float SPOOL_Y = 7.75f, SPOOL_Z = 0f;
    /** 노즐 총구 (팔 px, 왼팔 기준) */
    public static final float NOZZLE_X = -2.8f, NOZZLE_Y = 10.45f, NOZZLE_Z = 0f;

    private record Quad(Vector3f[] p, Vector3f[] n, float[] u, float[] v) {}

    private static final List<Quad> BODY = new ArrayList<>();
    private static final List<Quad> SPOOL = new ArrayList<>();

    private static final float[][] BAND = {
            {2.05f, 6.0f}, {2.38f, 6.0f}, {2.58f, 6.12f}, {2.58f, 6.55f}, {2.44f, 6.66f}, {2.44f, 7.0f}, {2.62f, 7.1f},
            {2.62f, 7.55f}, {2.5f, 7.62f}, {2.5f, 7.9f}, {2.62f, 7.97f}, {2.62f, 8.42f}, {2.44f, 8.52f}, {2.44f, 8.85f},
            {2.58f, 8.96f}, {2.58f, 9.38f}, {2.38f, 9.5f}, {2.05f, 9.5f}};
    private static final float[][] FLANGE = {{0.32f, 0f}, {1.5f, 0f}, {1.62f, 0.08f}, {1.62f, 0.2f}, {1.5f, 0.28f}, {0.32f, 0.28f}};
    private static final float[][] DRUM = {{0.95f, 0f}, {1.02f, 0.12f}, {1.02f, 0.68f}, {0.95f, 0.8f}};
    private static final float[][] AXLE = {{0f, 0f}, {0.3f, 0f}, {0.3f, 1.75f}, {0.42f, 1.8f}, {0.42f, 2.0f}, {0f, 2.0f}};
    private static final float[][] NOZZLE = {{0f, 0f}, {0.5f, 0f}, {0.55f, 0.2f}, {0.55f, 1.35f}, {0.68f, 1.45f}, {0.68f, 1.9f},
            {0.48f, 2.0f}, {0.42f, 2.25f}, {0.25f, 2.25f}, {0.25f, 2.05f}, {0f, 2.05f}};
    private static final float[][] TANK = {{0f, 0f}, {0.42f, 0f}, {0.58f, 0.16f}, {0.58f, 2.0f}, {0.42f, 2.16f}, {0.2f, 2.2f}, {0.2f, 2.45f}, {0f, 2.45f}};
    private static final float[][] GAUGE = {{0f, 0f}, {0.62f, 0f}, {0.68f, -0.12f}, {0.68f, -0.32f}, {0.52f, -0.38f}, {0f, -0.38f}};
    private static final float[][] TUBE = {{0f, 0f}, {0.2f, 0f}, {0.2f, 1f}, {0f, 1f}};

    private static void lathe(List<Quad> out, Vector3f c, int axis, float[][] prof, int segs, float u0, float u1, float hScale) {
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
                out.add(new Quad(new Vector3f[]{q0, q1, q2, q3}, new Vector3f[]{n0, n0, n0, n0},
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

    /** X 축 둘레로 ang 만큼 돌린 상자 (톱니). (x0..x1) 폭, 반지름 r0..r1, 둘레 폭 w. */
    private static void tooth(List<Quad> out, float x0, float x1, float r0, float r1, float w, double ang, float u0) {
        float[][] c = new float[8][];
        int k = 0;
        for (float x : new float[]{x0, x1}) for (float r : new float[]{r0, r1}) for (float s : new float[]{-w / 2, w / 2}) {
            float y = (float) (Math.cos(ang) * r - Math.sin(ang) * s), z = (float) (Math.sin(ang) * r + Math.cos(ang) * s);
            c[k++] = new float[]{x, SPOOL_Y + y, SPOOL_Z + z};
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {2, 3, 7, 6}, {0, 4, 5, 1}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        for (int[] f : faces) {
            Vector3f a = v(c[f[0]]), b = v(c[f[1]]), cc = v(c[f[2]]);
            Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(cc).sub(a)).normalize();
            float uu = u0 / TW, uw = (u0 + 2) / TW;
            out.add(new Quad(new Vector3f[]{a, b, cc, v(c[f[3]])}, new Vector3f[]{n, n, n, n},
                    new float[]{uu, uw, uw, uu}, new float[]{4 / TH, 4 / TH, 6 / TH, 6 / TH}));
        }
    }

    private static Vector3f v(float[] a) {
        return new Vector3f(a[0], a[1], a[2]);
    }

    // 정적 필드가 다 채워진 뒤에 만든다
    static {
        lathe(BODY, new Vector3f(0, 0, 0), 1, BAND, 12, 0, 32, 1f);
        lathe(BODY, new Vector3f(2.45f, SPOOL_Y, SPOOL_Z), 0, AXLE, 8, 32, 48, 1f);
        lathe(BODY, new Vector3f(NOZZLE_X, 8.2f, NOZZLE_Z), 1, NOZZLE, 10, 32, 48, 1f);
        lathe(BODY, new Vector3f(0.1f, 6.55f, 2.78f), 1, TANK, 10, 0, 32, 1f);
        lathe(BODY, new Vector3f(0.9f, 7.75f, -2.55f), 2, GAUGE, 10, 48, 64, 1f);
        lathe(BODY, new Vector3f(NOZZLE_X + 0.2f, 9.0f, 1.9f), 0, TUBE, 6, 32, 40, 2.6f);
        lathe(BODY, new Vector3f(NOZZLE_X, 8.6f, 0.4f), 2, TUBE, 6, 32, 40, 1.6f);
        float sx = 2.62f;
        lathe(SPOOL, new Vector3f(sx, SPOOL_Y, SPOOL_Z), 0, FLANGE, 14, 0, 32, 1f);
        lathe(SPOOL, new Vector3f(sx + 0.28f, SPOOL_Y, SPOOL_Z), 0, DRUM, 14, 48, 64, 1f);
        lathe(SPOOL, new Vector3f(sx + 1.08f, SPOOL_Y, SPOOL_Z), 0, FLANGE, 14, 0, 32, 1f);
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10;
            tooth(SPOOL, sx, sx + 0.28f, 1.55f, 1.85f, 0.38f, a, 20);
            tooth(SPOOL, sx + 1.08f, sx + 1.36f, 1.55f, 1.85f, 0.38f, a + Math.PI / 10, 20);
        }
    }

    /**
     * 원점 = 팔 모델 원점(어깨 회전축). mirror = 오른팔. spin = 스풀 회전(라디안).
     */
    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, boolean mirror, float spin, float glow) {
        m.push();
        m.scale(mirror ? -1 / 16f : 1 / 16f, 1 / 16f, 1 / 16f);
        draw(m, vcp, BODY, light, overlay, glow);
        m.push();
        m.translate(0, SPOOL_Y, SPOOL_Z);
        m.multiply(RotationAxis.POSITIVE_X.rotation(spin));
        m.translate(0, -SPOOL_Y, -SPOOL_Z);
        draw(m, vcp, SPOOL, light, overlay, 0f);
        m.pop();
        m.pop();
    }

    private static void draw(MatrixStack m, VertexConsumerProvider vcp, List<Quad> quads, int light, int overlay, float glow) {
        MatrixStack.Entry e = m.peek();
        emit(vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE)), quads, e.getPositionMatrix(), e.getNormalMatrix(), light, overlay, 255, 255, 255);
        if (glow > 0.01f) {
            int g = (int) Math.min(255, 255 * glow);
            emit(vcp.getBuffer(RenderLayer.getEyes(GLOW)), quads, e.getPositionMatrix(), e.getNormalMatrix(), light, overlay, g, g, g);
        }
    }

    private static void emit(VertexConsumer vc, List<Quad> quads, Matrix4f pos, Matrix3f nrm, int light, int overlay, int r, int g, int b) {
        for (Quad q : quads) {
            for (int k = 0; k < 4; k++) {
                Vector3f p = q.p[k], n = q.n[k];
                vc.vertex(pos, p.x, p.y, p.z).color(r, g, b, 255).texture(q.u[k], q.v[k]).overlay(overlay).light(light)
                        .normal(nrm, n.x, n.y, n.z).next();
            }
        }
    }
}
