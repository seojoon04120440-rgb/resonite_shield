package net.tempestmaul.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.tempestmaul.TempestMaulMod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 폭풍추 3D 메시 (코드로 만든 회전체 + 다면체).
 *
 * 좌표 단위는 px (1/16 블록), 자루가 +Y 방향.
 *  - 자루끝 결정 (y -2.4 ~ -1.4) : 팔면체 결정, 발광
 *  - 자루끝 (-1.4 ~ 0.3)         : 둥근 추
 *  - 손잡이 (0.3 ~ 8.3)          : 금속 띠를 감은 자루 (1px 마다 솟은 띠)
 *  - 목 (8.3 ~ 10.4)             : 두툼한 깃
 *  - 머리 (중심 y 12.4, 축 X)    : 팔각 북통. 양끝 테가 넓게 퍼지고, 테 안쪽 홈과 가운데 띠에 룬이 새겨져 빛난다.
 *                                  양 끝면은 살짝 볼록하고 소용돌이 문장.
 * 텍스처 (128x64): 머리 옆면 [0,64)x[0,32) · 끝면 [64,96)x[0,32) · 결정 [96,128)x[0,32) · 자루 [0,64)x[32,64) · 자루끝 [64,96)x[32,64)
 * 두 번 그린다: 금속(엔티티 컷아웃) + 룬 발광(eyes, 정점 색으로 푸른빛).
 */
public final class MaulMesh {
    private MaulMesh() {}

    public static final Identifier BASE = TempestMaulMod.id("textures/entity/maul_base.png");
    public static final Identifier GLOW = TempestMaulMod.id("textures/entity/maul_glow.png");

    public static final float HEAD_Y = 12.4f;
    private static final float TW = 128f, TH = 64f;

    /** 사각형 하나: 네 꼭짓점, 각자의 법선, uv. */
    private record Quad(Vector3f[] p, Vector3f[] n, float[] u, float[] v) {}

    private static final List<Quad> QUADS = new ArrayList<>();

    // ───────────────────────── 머리 ─────────────────────────

    /** 머리 옆면 단면 (x, r). 왼쪽 끝 테 → 홈 → 몸통 → 가운데 띠 → 몸통 → 홈 → 오른쪽 끝 테. */
    private static final float[][] HEAD_PROFILE = {
            {-4.0f, 2.05f}, {-3.8f, 2.62f}, {-3.4f, 2.8f}, {-3.15f, 2.5f}, {-2.85f, 2.5f}, {-2.6f, 2.64f},
            {-0.85f, 2.64f}, {-0.65f, 2.8f}, {0.65f, 2.8f}, {0.85f, 2.64f},
            {2.6f, 2.64f}, {2.85f, 2.5f}, {3.15f, 2.5f}, {3.4f, 2.8f}, {3.8f, 2.62f}, {4.0f, 2.05f}
    };
    private static final int HEAD_SIDES = 8;

    private static void buildHead() {
        int n = HEAD_PROFILE.length;
        float total = 0;
        float[] acc = new float[n];
        for (int i = 1; i < n; i++) {
            float dx = HEAD_PROFILE[i][0] - HEAD_PROFILE[i - 1][0], dr = HEAD_PROFILE[i][1] - HEAD_PROFILE[i - 1][1];
            total += (float) Math.sqrt(dx * dx + dr * dr);
            acc[i] = total;
        }
        double off = Math.PI / HEAD_SIDES; // 평평한 면이 위를 향하게
        for (int s = 0; s < HEAD_SIDES; s++) {
            double a0 = off + Math.PI * 2 * s / HEAD_SIDES, a1 = off + Math.PI * 2 * (s + 1) / HEAD_SIDES;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            for (int i = 0; i < n - 1; i++) {
                float[] pa = HEAD_PROFILE[i], pb = HEAD_PROFILE[i + 1];
                Vector3f q0 = new Vector3f(pa[0], HEAD_Y + pa[1] * c0, pa[1] * s0);
                Vector3f q1 = new Vector3f(pb[0], HEAD_Y + pb[1] * c0, pb[1] * s0);
                Vector3f q2 = new Vector3f(pb[0], HEAD_Y + pb[1] * c1, pb[1] * s1);
                Vector3f q3 = new Vector3f(pa[0], HEAD_Y + pa[1] * c1, pa[1] * s1);
                Vector3f nrm = faceNormal(q0, q1, q2, q3, new Vector3f(0, (float) Math.cos((a0 + a1) / 2), (float) Math.sin((a0 + a1) / 2)));
                float v0 = acc[i] / total * 32f / TH, v1 = acc[i + 1] / total * 32f / TH;
                float u0 = 0f, u1 = 64f / TW;
                add(new Vector3f[]{q0, q1, q2, q3}, nrm, new float[]{u0, u0, u1, u1}, new float[]{v0, v1, v1, v0});
            }
        }
    }

    private static void buildCaps() {
        float r = HEAD_PROFILE[0][1];
        double off = Math.PI / HEAD_SIDES;
        for (int side = -1; side <= 1; side += 2) {
            float x = 4.0f * side;
            float xc = 4.28f * side;   // 살짝 볼록한 가운데
            Vector3f center = new Vector3f(xc, HEAD_Y, 0);
            for (int s = 0; s < HEAD_SIDES; s++) {
                double a0 = off + Math.PI * 2 * s / HEAD_SIDES, a1 = off + Math.PI * 2 * (s + 1) / HEAD_SIDES;
                Vector3f e0 = new Vector3f(x, HEAD_Y + r * (float) Math.cos(a0), r * (float) Math.sin(a0));
                Vector3f e1 = new Vector3f(x, HEAD_Y + r * (float) Math.cos(a1), r * (float) Math.sin(a1));
                // 부채꼴을 사각형(가운데 점 두 번)으로
                Vector3f[] p = side > 0 ? new Vector3f[]{center, e0, e1, center} : new Vector3f[]{center, e1, e0, center};
                Vector3f nrm = faceNormal(p[0], p[1], p[2], p[3], new Vector3f(side, 0, 0));
                float[] u = new float[4], v = new float[4];
                for (int k = 0; k < 4; k++) {
                    float cu = (p[k].z / (r * 1.05f)) * 0.5f + 0.5f, cv = ((p[k].y - HEAD_Y) / (r * 1.05f)) * 0.5f + 0.5f;
                    if (side < 0) cu = 1f - cu;
                    u[k] = (64f + cu * 32f) / TW;
                    v[k] = (cv * 32f) / TH;
                }
                add(p, nrm, u, v);
            }
        }
    }

    // ───────────────────────── 자루 ─────────────────────────

    private static void buildHandle() {
        List<float[]> prof = new ArrayList<>();   // (y, r)
        prof.add(new float[]{-1.4f, 0.0f});
        prof.add(new float[]{-1.4f, 0.55f});
        prof.add(new float[]{-1.1f, 0.95f});
        prof.add(new float[]{-0.25f, 0.95f});
        prof.add(new float[]{0.05f, 0.72f});
        prof.add(new float[]{0.3f, 0.62f});
        for (int k = 0; k < 8; k++) {
            float y = 0.3f + k;
            prof.add(new float[]{y + 0.15f, 0.70f});
            prof.add(new float[]{y + 0.45f, 0.70f});
            prof.add(new float[]{y + 0.6f, 0.62f});
            prof.add(new float[]{y + 1.0f, 0.62f});
        }
        prof.add(new float[]{8.45f, 0.86f});
        prof.add(new float[]{9.35f, 0.86f});
        prof.add(new float[]{9.55f, 0.66f});
        prof.add(new float[]{10.4f, 0.66f});
        prof.add(new float[]{10.4f, 0.0f});

        int seg = 12;
        float yMin = -1.4f, yMax = 10.4f;
        for (int s = 0; s < seg; s++) {
            double a0 = Math.PI * 2 * s / seg, a1 = Math.PI * 2 * (s + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = (float) s / seg * 2f, u1 = (float) (s + 1) / seg * 2f;   // 둘레로 두 번 반복
            for (int i = 0; i < prof.size() - 1; i++) {
                float[] a = prof.get(i), b = prof.get(i + 1);
                Vector3f q0 = new Vector3f(a[1] * c0, a[0], a[1] * s0);
                Vector3f q1 = new Vector3f(a[1] * c1, a[0], a[1] * s1);
                Vector3f q2 = new Vector3f(b[1] * c1, b[0], b[1] * s1);
                Vector3f q3 = new Vector3f(b[1] * c0, b[0], b[1] * s0);
                float dy = b[0] - a[0], dr = b[1] - a[1];
                float len = (float) Math.sqrt(dy * dy + dr * dr);
                if (len < 1.0E-5f) continue;
                float nr = dy / len, ny = -dr / len;   // 단면 법선 (바깥쪽)
                Vector3f n0 = new Vector3f(nr * c0, ny, nr * s0), n1 = new Vector3f(nr * c1, ny, nr * s1);
                boolean pommel = a[0] < 0.3f;
                float regionU = pommel ? 64f : 0f;
                float uu0 = (regionU + (u0 - (float) Math.floor(u0)) * 32f) / TW;
                float uu1 = (regionU + (u1 - (float) Math.floor(u0)) * 32f) / TW;
                float va = (32f + (a[0] - yMin) / (yMax - yMin) * 32f) / TH, vb = (32f + (b[0] - yMin) / (yMax - yMin) * 32f) / TH;
                QUADS.add(new Quad(new Vector3f[]{q0, q1, q2, q3}, new Vector3f[]{n0, n1, n1, n0},
                        new float[]{uu0, uu1, uu1, uu0}, new float[]{va, va, vb, vb}));
            }
        }
    }

    /** 자루끝 결정: 길쭉한 팔면체. 결정 영역 uv 를 통째로 써서 발광 텍스처에서 밝게 빛난다. */
    private static void buildGem() {
        Vector3f top = new Vector3f(0, -1.35f, 0), bottom = new Vector3f(0, -2.6f, 0);
        float r = 0.55f, y = -1.85f;
        int sides = 6;
        for (int s = 0; s < sides; s++) {
            double a0 = Math.PI * 2 * s / sides, a1 = Math.PI * 2 * (s + 1) / sides;
            Vector3f e0 = new Vector3f(r * (float) Math.cos(a0), y, r * (float) Math.sin(a0));
            Vector3f e1 = new Vector3f(r * (float) Math.cos(a1), y, r * (float) Math.sin(a1));
            for (Vector3f tip : new Vector3f[]{top, bottom}) {
                Vector3f[] p = tip == top ? new Vector3f[]{tip, e1, e0, tip} : new Vector3f[]{tip, e0, e1, tip};
                Vector3f mid = new Vector3f((float) Math.cos((a0 + a1) / 2), tip == top ? 0.6f : -0.6f, (float) Math.sin((a0 + a1) / 2));
                Vector3f nrm = faceNormal(p[0], p[1], p[2], p[3], mid);
                float u0 = 98f / TW, u1 = 126f / TW, v0 = 2f / TH, v1 = 30f / TH;
                add(p, nrm, new float[]{(u0 + u1) / 2, u0, u1, (u0 + u1) / 2}, new float[]{v0, v1, v1, v0});
            }
        }
    }

    // ───────────────────────── 도우미 ─────────────────────────

    private static void add(Vector3f[] p, Vector3f n, float[] u, float[] v) {
        QUADS.add(new Quad(p, new Vector3f[]{n, n, n, n}, u, v));
    }

    /** 사각형의 면 법선. 방향은 hint 쪽을 향하게 맞춘다. */
    private static Vector3f faceNormal(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f hint) {
        Vector3f d1 = new Vector3f(c).sub(a), d2 = new Vector3f(d).sub(b);
        if (d2.lengthSquared() < 1.0E-8f) d2 = new Vector3f(b).sub(a);
        Vector3f n = d1.cross(d2, new Vector3f());
        if (n.lengthSquared() < 1.0E-10f) return new Vector3f(hint).normalize();
        n.normalize();
        // hint 는 대략적인 바깥 방향 (머리 옆면은 축에서 바깥, 끝면은 ±X)
        if (n.dot(hint) < 0) n.negate();
        return n;
    }

    // 정적 초기화 순서: 위의 모든 static 필드(HEAD_PROFILE 등)가 채워진 뒤에 메시를 만든다
    static {
        buildHead();
        buildCaps();
        buildHandle();
        buildGem();
    }

    /**
     * 현재 행렬 원점 = 자루 아래 끝(y=0). 단위 변환(px → 블록)은 여기서 한다.
     * @param glow 룬 발광 세기 0~1.3
     */
    public static void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, int overlay, float glow) {
        matrices.push();
        matrices.scale(1 / 16f, 1 / 16f, 1 / 16f);
        MatrixStack.Entry e = matrices.peek();
        Matrix4f pos = e.getPositionMatrix();
        Matrix3f nrm = e.getNormalMatrix();
        VertexConsumer base = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE));
        emit(base, pos, nrm, light, overlay, 255, 255, 255, 0f);
        if (glow > 0.01f) {
            float g = Math.min(1.3f, glow);
            int r = clamp(0.45f * g), gg = clamp(0.8f * g), b = clamp(1.0f * g);
            VertexConsumer gl = vcp.getBuffer(RenderLayer.getEyes(GLOW));
            emit(gl, pos, nrm, light, overlay, r, gg, b, 0.02f);
        }
        matrices.pop();
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, (int) (v * 255)));
    }

    private static void emit(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int light, int overlay, int r, int g, int b, float lift) {
        for (Quad q : QUADS) {
            for (int k = 0; k < 4; k++) {
                Vector3f p = q.p[k], n = q.n[k];
                vc.vertex(pos, p.x + n.x * lift, p.y + n.y * lift, p.z + n.z * lift)
                        .color(r, g, b, 255).texture(q.u[k], q.v[k]).overlay(overlay).light(light)
                        .normal(nrm, n.x, n.y, n.z).next();
            }
        }
    }
}
