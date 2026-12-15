package net.gatering.client.render;

import net.gatering.GateRingMod;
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
 * 관문 반지 3D 메시 (px 단위, 원점 = 반지 중심).
 *  - 두 손가락 고리 (x = ±1.7, 손가락은 Z 방향으로 끼움): 둥글린 띠
 *  - 두 고리를 잇는 위판 (y 1.35 ~ 2.0)
 *  - 위판 위의 천문반 (아스트롤라베): 층진 원반, 윗면에 새긴 눈금·룬. 천천히 돈다
 *  - 천문반 가운데 불꽃 결정 (발광)
 * 텍스처 64x32: 금속 [0,32)x[0,32) · 천문반 윗면 [32,64)x[0,32) (결정은 그 가운데를 같이 씀).
 */
public final class GateRingMesh {
    private GateRingMesh() {}

    public static final Identifier BASE = GateRingMod.id("textures/entity/gate_ring_base.png");
    public static final Identifier GLOW = GateRingMod.id("textures/entity/gate_ring_glow.png");
    private static final float TW = 64f, TH = 32f;

    private record Quad(Vector3f[] p, Vector3f[] n, float[] u, float[] v) {}

    private static final List<Quad> BODY = new ArrayList<>();
    private static final List<Quad> DISC = new ArrayList<>();

    private static final float[][] LOOP = {{1.15f, -0.65f}, {1.6f, -0.65f}, {1.7f, 0f}, {1.6f, 0.65f}, {1.15f, 0.65f}, {1.08f, 0f}, {1.15f, -0.65f}};
    private static final float[][] ASTRO = {{0f, 0f}, {1.95f, 0f}, {2.05f, 0.25f}, {1.95f, 0.5f}, {1.5f, 0.55f}, {1.42f, 0.78f},
            {0.62f, 0.78f}, {0.55f, 0.98f}, {0f, 0.98f}};

    /** 축(axis 0=X,1=Y,2=Z) 둘레로 단면 (r, h) 을 돌린다. planar=true 면 uv 를 위에서 내려다본 평면으로. */
    private static void lathe(List<Quad> out, Vector3f c, int axis, float[][] prof, int segs, boolean planar, float rMax) {
        for (int s = 0; s < segs; s++) {
            double a0 = Math.PI * 2 * s / segs, a1 = Math.PI * 2 * (s + 1) / segs;
            for (int i = 0; i < prof.length - 1; i++) {
                float[] pa = prof[i], pb = prof[i + 1];
                Vector3f q0 = pt(c, axis, pa[0], pa[1], a0), q1 = pt(c, axis, pa[0], pa[1], a1);
                Vector3f q2 = pt(c, axis, pb[0], pb[1], a1), q3 = pt(c, axis, pb[0], pb[1], a0);
                float dh = pb[1] - pa[1], dr = pb[0] - pa[0];
                float len = (float) Math.sqrt(dh * dh + dr * dr);
                if (len < 1.0E-5f) continue;
                float nr = dh / len, nh = -dr / len;
                Vector3f n0 = dir(axis, nr, nh, a0), n1 = dir(axis, nr, nh, a1);
                float[] u = new float[4], v = new float[4];
                Vector3f[] ps = {q0, q1, q2, q3};
                for (int k = 0; k < 4; k++) {
                    if (planar) {
                        float px = (ps[k].x - c.x) / rMax * 0.5f + 0.5f, pz = (ps[k].z - c.z) / rMax * 0.5f + 0.5f;
                        u[k] = (32f + px * 32f) / TW;
                        v[k] = (pz * 32f) / TH;
                    } else {
                        u[k] = ((k == 1 || k == 2) ? (s + 1f) / segs : (float) s / segs) * 32f / TW;
                        v[k] = ((k >= 2 ? i + 1f : i) / (prof.length - 1)) * 32f / TH;
                    }
                }
                out.add(new Quad(ps, new Vector3f[]{n0, n1, n1, n0}, u, v));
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

    private static void box(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1) {
        float u0 = 2f / TW, u1 = 30f / TW, v0 = 2f / TH, v1 = 6f / TH;
        float[][][] faces = {
                {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {0, 1, 0}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {0, -1, 0}},
                {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}, {0, 0, 1}},
                {{x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {0, 0, -1}},
                {{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}, {1, 0, 0}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}, {-1, 0, 0}},
        };
        for (float[][] f : faces) {
            Vector3f n = new Vector3f(f[4][0], f[4][1], f[4][2]);
            out.add(new Quad(new Vector3f[]{v3(f[0]), v3(f[1]), v3(f[2]), v3(f[3])}, new Vector3f[]{n, n, n, n},
                    new float[]{u0, u0, u1, u1}, new float[]{v0, v1, v1, v0}));
        }
    }

    private static Vector3f v3(float[] a) {
        return new Vector3f(a[0], a[1], a[2]);
    }

    private static void gem(List<Quad> out, Vector3f c, float r, float h) {
        Vector3f top = new Vector3f(c.x, c.y + h, c.z), bot = new Vector3f(c.x, c.y - h * 0.4f, c.z);
        int sides = 6;
        float uc = 48f / TW, vc = 16f / TH, du = 3f / TW;
        for (int s = 0; s < sides; s++) {
            double a0 = Math.PI * 2 * s / sides, a1 = Math.PI * 2 * (s + 1) / sides;
            Vector3f e0 = new Vector3f(c.x + r * (float) Math.cos(a0), c.y, c.z + r * (float) Math.sin(a0));
            Vector3f e1 = new Vector3f(c.x + r * (float) Math.cos(a1), c.y, c.z + r * (float) Math.sin(a1));
            for (Vector3f tip : new Vector3f[]{top, bot}) {
                Vector3f mid = new Vector3f((float) Math.cos((a0 + a1) / 2), tip == top ? 0.7f : -0.7f, (float) Math.sin((a0 + a1) / 2)).normalize();
                out.add(new Quad(new Vector3f[]{tip, e0, e1, tip}, new Vector3f[]{mid, mid, mid, mid},
                        new float[]{uc, uc - du, uc + du, uc}, new float[]{vc, vc + du, vc + du, vc}));
            }
        }
    }

    // 정적 필드가 모두 채워진 뒤에 만든다 (폭풍추 2.2.0 크래시 교훈)
    static {
        lathe(BODY, new Vector3f(-1.7f, 0, 0), 2, LOOP, 20, false, 1);
        lathe(BODY, new Vector3f(1.7f, 0, 0), 2, LOOP, 20, false, 1);
        box(BODY, -3.3f, 1.35f, -0.72f, 3.3f, 2.0f, 0.72f);
        lathe(DISC, new Vector3f(0, 2.0f, 0), 1, ASTRO, 28, true, 2.05f);
        gem(DISC, new Vector3f(0, 3.15f, 0), 0.42f, 0.6f);
    }

    /** 원점 = 반지 중심. discAngle: 천문반 회전(도). */
    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, float glow, float discAngle) {
        m.push();
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draw(m, vcp, BODY, light, overlay, glow);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(discAngle));
        draw(m, vcp, DISC, light, overlay, glow);
        m.pop();
        m.pop();
    }

    private static void draw(MatrixStack m, VertexConsumerProvider vcp, List<Quad> quads, int light, int overlay, float glow) {
        MatrixStack.Entry e = m.peek();
        emit(vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE)), e.getPositionMatrix(), e.getNormalMatrix(), quads, light, overlay, 255, 255, 255);
        if (glow > 0.01f) {
            int r = (int) Math.min(255, 255 * glow), g = (int) Math.min(255, 200 * glow), b = (int) Math.min(255, 110 * glow);
            emit(vcp.getBuffer(RenderLayer.getEyes(GLOW)), e.getPositionMatrix(), e.getNormalMatrix(), quads, light, overlay, r, g, b);
        }
    }

    private static void emit(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, List<Quad> quads, int light, int overlay, int r, int g, int b) {
        for (Quad q : quads) {
            for (int k = 0; k < 4; k++) {
                Vector3f p = q.p[k], n = q.n[k];
                vc.vertex(pos, p.x, p.y, p.z).color(r, g, b, 255).texture(q.u[k], q.v[k]).overlay(overlay).light(light)
                        .normal(nrm, n.x, n.y, n.z).next();
            }
        }
    }
}
