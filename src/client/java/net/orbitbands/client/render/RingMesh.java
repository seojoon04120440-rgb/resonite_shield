package net.orbitbands.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.orbitbands.OrbitBandsMod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 고리 하나의 3D 메시. 각진 단면(가운데가 솟은 능선 + 양쪽 홈 + 안쪽 모따기)을 축 둘레로 돌려 만든다.
 * 단위: 큰 반지름 = 1. 쓰는 쪽에서 원하는 반지름(블록)으로 scale 한다.
 * 고리의 축은 +Z. 텍스처는 둘레 방향(u)으로 4번 반복되는 문양, 단면 방향(v)으로 펼친 띠.
 * 두 번 그린다: 금속 몸체(엔티티 컷아웃) + 발광 문양(eyes, 가산, 정점 색으로 금빛/푸른빛을 입힘).
 */
public final class RingMesh {
    private RingMesh() {}

    public static final Identifier BASE = OrbitBandsMod.id("textures/entity/band_base.png");
    public static final Identifier GLOW = OrbitBandsMod.id("textures/entity/band_glow.png");

    /** 단면 (반지름 방향 dr, 축 방향 dz). 바깥 능선이 +dr. 닫힌 고리 순서. */
    private static final float[][] PROFILE = {
            {-0.07f, -0.15f}, {0.03f, -0.15f}, {0.07f, -0.11f}, {0.07f, -0.045f}, {0.105f, 0.0f},
            {0.07f, 0.045f}, {0.07f, 0.11f}, {0.03f, 0.15f}, {-0.07f, 0.15f}, {-0.095f, 0.08f}, {-0.095f, -0.08f}
    };
    private static final int P = PROFILE.length;
    private static final float[] SEG_NR = new float[P], SEG_NZ = new float[P], V0 = new float[P], V1 = new float[P];
    private static final int U_REPEAT = 4;

    static {
        // 단면 무게중심에서 바깥을 향하도록 각 변의 법선을 정하고, 둘레 길이로 v 좌표를 매긴다
        float cr = 0, cz = 0;
        for (float[] p : PROFILE) { cr += p[0]; cz += p[1]; }
        cr /= P; cz /= P;
        float total = 0;
        float[] len = new float[P];
        for (int i = 0; i < P; i++) {
            float[] a = PROFILE[i], b = PROFILE[(i + 1) % P];
            float dr = b[0] - a[0], dz = b[1] - a[1];
            float l = (float) Math.sqrt(dr * dr + dz * dz);
            len[i] = l;
            total += l;
            float nr = -dz / l, nz = dr / l;
            float mr = (a[0] + b[0]) * 0.5f - cr, mz = (a[1] + b[1]) * 0.5f - cz;
            if (nr * mr + nz * mz < 0) { nr = -nr; nz = -nz; }
            SEG_NR[i] = nr;
            SEG_NZ[i] = nz;
        }
        float acc = 0;
        for (int i = 0; i < P; i++) {
            V0[i] = acc / total;
            acc += len[i];
            V1[i] = acc / total;
        }
    }

    /**
     * @param rgb       발광 색 (0~1)
     * @param glow      발광 세기 0~1+
     * @param segments  둘레 분할 수 (손목 고리 24, 큰 고리 40~48)
     */
    public static void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, float[] rgb, float glow, int segments) {
        MatrixStack.Entry e = matrices.peek();
        Matrix4f pos = e.getPositionMatrix();
        Matrix3f nrm = e.getNormalMatrix();

        VertexConsumer base = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE));
        emit(base, pos, nrm, light, segments, 0f, 255, 255, 255);

        if (glow > 0.01f) {
            float g = Math.min(1.2f, glow);
            int r = clamp(rgb[0] * g), gg = clamp(rgb[1] * g), b = clamp(rgb[2] * g);
            VertexConsumer gl = vcp.getBuffer(RenderLayer.getEyes(GLOW));
            emit(gl, pos, nrm, light, segments, 0.006f, r, gg, b);
        }
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, (int) (v * 255)));
    }

    private static void emit(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int light, int segments, float lift, int r, int g, int b) {
        for (int j = 0; j < segments; j++) {
            double a0 = Math.PI * 2 * j / segments, a1 = Math.PI * 2 * (j + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = (float) j / segments * U_REPEAT, u1 = (float) (j + 1) / segments * U_REPEAT;
            for (int i = 0; i < P; i++) {
                float[] pa = PROFILE[i], pb = PROFILE[(i + 1) % P];
                float nr = SEG_NR[i], nz = SEG_NZ[i];
                float ra = 1f + pa[0] + nr * lift, za = pa[1] + nz * lift;
                float rb = 1f + pb[0] + nr * lift, zb = pb[1] + nz * lift;
                v(vc, pos, nrm, ra * c0, ra * s0, za, u0, V0[i], nr * c0, nr * s0, nz, light, r, g, b);
                v(vc, pos, nrm, rb * c0, rb * s0, zb, u0, V1[i], nr * c0, nr * s0, nz, light, r, g, b);
                v(vc, pos, nrm, rb * c1, rb * s1, zb, u1, V1[i], nr * c1, nr * s1, nz, light, r, g, b);
                v(vc, pos, nrm, ra * c1, ra * s1, za, u1, V0[i], nr * c1, nr * s1, nz, light, r, g, b);
            }
        }
    }

    private static void v(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, float x, float y, float z, float u, float vv,
                          float nx, float ny, float nz, int light, int r, int g, int b) {
        vc.vertex(pos, x, y, z).color(r, g, b, 255).texture(u, vv).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(nrm, nx, ny, nz).next();
    }
}
