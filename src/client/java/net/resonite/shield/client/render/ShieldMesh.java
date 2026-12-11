package net.resonite.shield.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.resonite.shield.ResoniteShieldMod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 레조나이트 방패의 3D 메시. JSON 모델(축 정렬 상자)로는 둥근 접시를 만들 수 없어서
 * 단면 곡선(profile)을 축 둘레로 돌려(lathe) 진짜 원형 곡면을 코드로 만든다.
 *
 * 좌표: 1px = 1/16 블록. 중심이 원점, 앞면이 +Z, 손잡이가 -Z (바닐라 방패와 같은 방향이라 표시 변환을 그대로 쓴다).
 *
 * 단면 (반지름 r, 높이 z), 앞 중심 → 테두리 → 뒤 중심 순서:
 *  - 코어 렌즈 (r 0~2.2) : 볼록하게 솟은 렌즈
 *  - 내부 면 (2.5~6.0)   : 완만한 접시 곡면
 *  - 외곽 띠 (6.2~7.5)   : 한 단 솟은 링
 *  - 테두리 립 (7.7~8.4) : 둥글게 말린 가장자리
 *  - 뒷면               : 안쪽으로 오목한 셸 + 손잡이와 가죽 끈
 */
public final class ShieldMesh {
    private ShieldMesh() {}

    public static final Identifier FRONT = ResoniteShieldMod.id("textures/entity/shield/resonite_front.png");
    public static final Identifier BACK = ResoniteShieldMod.id("textures/entity/shield/resonite_back.png");
    public static final Identifier GLOW = ResoniteShieldMod.id("textures/entity/shield/resonite_glow.png");

    private static final float PX = 1.0f / 16.0f;
    private static final int SEGMENTS = 64;
    /** 텍스처 원의 반지름(px). 테두리 바깥 끝(8.4)보다 살짝 크게 잡아 테두리 옆면도 텍스처 가장자리에 매핑된다. */
    private static final float TEX_R = 8.45f;

    private static final int MAT_FRONT = 0, MAT_RIM = 1, MAT_BACK = 2;

    // 단면 점과 점 사이 구간의 재질
    private static final float[] PR, PZ;
    private static final int[] SEG_MAT;
    private static final float[] SEG_NR, SEG_NZ;       // 구간 법선 (r, z)
    private static final float[] V_NR_A, V_NZ_A, V_NR_B, V_NZ_B; // 구간 양 끝 정점 법선 (부드럽게/각지게)
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];

    // 텍스처 안의 작은 단색 영역 (가죽 끈, 금속 손잡이) – 뒷면 텍스처 모서리, 원 바깥이라 겹치지 않는다
    private static final float LEATHER_U0 = 2 / 256f, LEATHER_V0 = 2 / 256f, LEATHER_U1 = 22 / 256f, LEATHER_V1 = 22 / 256f;
    private static final float METAL_U0 = 234 / 256f, METAL_V0 = 2 / 256f, METAL_U1 = 254 / 256f, METAL_V1 = 22 / 256f;

    static {
        List<float[]> pts = new ArrayList<>();
        List<Integer> mats = new ArrayList<>();
        // 코어 렌즈
        for (int i = 0; i <= 5; i++) {
            float r = 2.2f * i / 5f;
            add(pts, mats, r, 3.0f - 0.25f * sq(r / 2.2f), MAT_FRONT);
        }
        add(pts, mats, 2.5f, dish(2.5f), MAT_FRONT);                    // 렌즈 경사
        for (int i = 1; i <= 7; i++) {                                    // 내부 접시 면
            float r = 2.5f + 3.5f * i / 7f;
            add(pts, mats, r, dish(r), MAT_FRONT);
        }
        add(pts, mats, 6.2f, dish(6.2f) + 0.24f, MAT_FRONT);            // 링 턱
        for (int i = 1; i <= 4; i++) {                                    // 외곽 띠
            float r = 6.2f + 1.3f * i / 4f;
            add(pts, mats, r, dish(r) + 0.24f, MAT_FRONT);
        }
        add(pts, mats, 7.7f, dish(7.7f) + 0.10f, MAT_FRONT);            // 턱 내려감
        add(pts, mats, 8.0f, dish(8.0f) + 0.16f, MAT_RIM);              // 립 시작
        add(pts, mats, 8.25f, 1.05f, MAT_RIM);
        add(pts, mats, 8.42f, 0.78f, MAT_RIM);
        add(pts, mats, 8.45f, 0.45f, MAT_RIM);
        add(pts, mats, 8.30f, 0.15f, MAT_RIM);
        add(pts, mats, 8.0f, 0.0f, MAT_BACK);                            // 뒷면 시작
        for (int i = 1; i <= 8; i++) {
            float r = 8.0f * (1f - i / 8f);
            add(pts, mats, r, 1.9f - 1.9f * sq(r / 8f), MAT_BACK);
        }

        int n = pts.size();
        PR = new float[n];
        PZ = new float[n];
        for (int i = 0; i < n; i++) {
            PR[i] = pts.get(i)[0];
            PZ[i] = pts.get(i)[1];
        }
        int segs = n - 1;
        SEG_MAT = new int[segs];
        SEG_NR = new float[segs];
        SEG_NZ = new float[segs];
        for (int i = 0; i < segs; i++) {
            SEG_MAT[i] = mats.get(i + 1);
            float dr = PR[i + 1] - PR[i], dz = PZ[i + 1] - PZ[i];
            float len = (float) Math.sqrt(dr * dr + dz * dz);
            // 진행 방향 (dr, dz) 에 대한 바깥 법선 = (-dz, dr)
            SEG_NR[i] = len < 1e-6f ? 0 : -dz / len;
            SEG_NZ[i] = len < 1e-6f ? 1 : dr / len;
        }
        V_NR_A = new float[segs];
        V_NZ_A = new float[segs];
        V_NR_B = new float[segs];
        V_NZ_B = new float[segs];
        for (int i = 0; i < segs; i++) {
            smooth(i, i - 1, true);
            smooth(i, i + 1, false);
        }
        for (int j = 0; j <= SEGMENTS; j++) {
            double a = Math.PI * 2 * j / SEGMENTS;
            COS[j] = (float) Math.cos(a);
            SIN[j] = (float) Math.sin(a);
        }
    }

    private static float sq(float v) { return v * v; }

    private static float dish(float r) { return 2.6f - 1.5f * sq(r / 8f); }

    private static void add(List<float[]> pts, List<Integer> mats, float r, float z, int mat) {
        pts.add(new float[]{r, z});
        mats.add(mat);
    }

    /** 이웃 구간과 각도가 30도 이내면 법선을 평균해 부드럽게, 아니면 그대로 둬서 각진 모서리를 만든다. */
    private static void smooth(int seg, int neighbor, boolean start) {
        float nr = SEG_NR[seg], nz = SEG_NZ[seg];
        if (neighbor >= 0 && neighbor < SEG_NR.length) {
            float dot = nr * SEG_NR[neighbor] + nz * SEG_NZ[neighbor];
            if (dot > 0.866f) {
                float ar = nr + SEG_NR[neighbor], az = nz + SEG_NZ[neighbor];
                float l = (float) Math.sqrt(ar * ar + az * az);
                nr = ar / l;
                nz = az / l;
            }
        }
        if (start) { V_NR_A[seg] = nr; V_NZ_A[seg] = nz; } else { V_NR_B[seg] = nr; V_NZ_B[seg] = nz; }
    }

    // ───────────────────────── 그리기 ─────────────────────────

    /**
     * @param glow   발광 무늬 세기 0~1 (0 이면 발광 패스 생략)
     * @param straps 뒷면 손잡이와 끈을 그릴지
     */
    public static void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, int overlay, float glow, boolean straps) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f pos = entry.getPositionMatrix();
        Matrix3f nrm = entry.getNormalMatrix();

        VertexConsumer front = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(FRONT));
        for (int i = 0; i < SEG_MAT.length; i++) {
            if (SEG_MAT[i] != MAT_BACK) lathe(front, pos, nrm, i, light, overlay, false, 0f, 255);
        }

        VertexConsumer back = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(BACK));
        for (int i = 0; i < SEG_MAT.length; i++) {
            if (SEG_MAT[i] == MAT_BACK) lathe(back, pos, nrm, i, light, overlay, true, 0f, 255);
        }
        if (straps) drawStraps(back, pos, nrm, light, overlay);

        if (glow > 0.01f) {
            int g = (int) (Math.min(1f, glow) * 255);
            VertexConsumer glowBuf = vcp.getBuffer(RenderLayer.getEyes(GLOW));
            for (int i = 0; i < SEG_MAT.length; i++) {
                if (SEG_MAT[i] == MAT_FRONT) lathe(glowBuf, pos, nrm, i, light, overlay, false, 0.03f, g);
            }
        }
    }

    /** 단면 구간 하나를 한 바퀴 돌려 사각형 띠를 만든다. */
    private static void lathe(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int seg, int light, int overlay,
                              boolean mirrorU, float lift, int color) {
        float r0 = PR[seg], z0 = PZ[seg], r1 = PR[seg + 1], z1 = PZ[seg + 1];
        float na_r = V_NR_A[seg], na_z = V_NZ_A[seg], nb_r = V_NR_B[seg], nb_z = V_NZ_B[seg];
        // 발광 패스는 법선 방향으로 살짝 띄워 z-fighting 을 막는다
        r0 += na_r * lift; z0 += na_z * lift;
        r1 += nb_r * lift; z1 += nb_z * lift;

        for (int j = 0; j < SEGMENTS; j++) {
            float c0 = COS[j], s0 = SIN[j], c1 = COS[j + 1], s1 = SIN[j + 1];
            vertex(vc, pos, nrm, r0 * c0, r0 * s0, z0, na_r * c0, na_r * s0, na_z, mirrorU, light, overlay, color);
            vertex(vc, pos, nrm, r1 * c0, r1 * s0, z1, nb_r * c0, nb_r * s0, nb_z, mirrorU, light, overlay, color);
            vertex(vc, pos, nrm, r1 * c1, r1 * s1, z1, nb_r * c1, nb_r * s1, nb_z, mirrorU, light, overlay, color);
            vertex(vc, pos, nrm, r0 * c1, r0 * s1, z0, na_r * c1, na_r * s1, na_z, mirrorU, light, overlay, color);
        }
    }

    /** 평면 투영 UV: 텍스처는 방패를 정면에서 본 그림 한 장. 뒷면은 좌우를 뒤집어 뒤에서 봐도 바르게 보인다. */
    private static void vertex(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, float xPx, float yPx, float zPx,
                               float nx, float ny, float nz, boolean mirrorU, int light, int overlay, int color) {
        float u = 0.5f + (mirrorU ? -xPx : xPx) / (2f * TEX_R);
        float v = 0.5f - yPx / (2f * TEX_R);
        vc.vertex(pos, xPx * PX, yPx * PX, zPx * PX)
                .color(color, color, color, 255)
                .texture(u, v)
                .overlay(overlay)
                .light(light)
                .normal(nrm, nx, ny, nz)
                .next();
    }

    // ───────────────────────── 뒷면 손잡이 & 끈 ─────────────────────────

    private static float backZ(float r) {
        return 1.9f - 1.9f * sq(r / 8f);
    }

    private static void drawStraps(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int light, int overlay) {
        // 손잡이 (금속 D 자): 위아래 기둥 + 잡는 봉
        float zb = backZ(3.2f);
        box(vc, pos, nrm, -0.8f, 2.4f, -2.4f, 0.8f, 3.4f, zb + 0.1f, true, light, overlay);
        box(vc, pos, nrm, -0.8f, -3.4f, -2.4f, 0.8f, -2.4f, zb + 0.1f, true, light, overlay);
        box(vc, pos, nrm, -0.7f, -3.4f, -2.6f, 0.7f, 3.4f, -1.6f, true, light, overlay);
        // 팔뚝을 끼우는 가죽 끈 2줄 (위, 아래) + 고정 리벳 받침
        for (float y : new float[]{4.6f, -5.6f}) {
            float zs = backZ(4.8f);
            box(vc, pos, nrm, -3.6f, y, zs - 1.4f, 3.6f, y + 1.0f, zs - 0.8f, false, light, overlay);
            box(vc, pos, nrm, -4.6f, y - 0.2f, zs - 1.4f, -3.4f, y + 1.2f, zs + 0.2f, true, light, overlay);
            box(vc, pos, nrm, 3.4f, y - 0.2f, zs - 1.4f, 4.6f, y + 1.2f, zs + 0.2f, true, light, overlay);
        }
    }

    private static void box(VertexConsumer vc, Matrix4f pos, Matrix3f nrm,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            boolean metal, int light, int overlay) {
        float u0 = metal ? METAL_U0 : LEATHER_U0, v0 = metal ? METAL_V0 : LEATHER_V0;
        float u1 = metal ? METAL_U1 : LEATHER_U1, v1 = metal ? METAL_V1 : LEATHER_V1;
        // +Z, -Z, +X, -X, +Y, -Y
        quad(vc, pos, nrm, light, overlay, 0, 0, 1, u0, v0, u1, v1,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(vc, pos, nrm, light, overlay, 0, 0, -1, u0, v0, u1, v1,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        quad(vc, pos, nrm, light, overlay, 1, 0, 0, u0, v0, u1, v1,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        quad(vc, pos, nrm, light, overlay, -1, 0, 0, u0, v0, u1, v1,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(vc, pos, nrm, light, overlay, 0, 1, 0, u0, v0, u1, v1,
                x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
        quad(vc, pos, nrm, light, overlay, 0, -1, 0, u0, v0, u1, v1,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
    }

    private static void quad(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, int light, int overlay,
                             float nx, float ny, float nz, float u0, float v0, float u1, float v1,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        put(vc, pos, nrm, ax, ay, az, u0, v1, nx, ny, nz, light, overlay);
        put(vc, pos, nrm, bx, by, bz, u1, v1, nx, ny, nz, light, overlay);
        put(vc, pos, nrm, cx, cy, cz, u1, v0, nx, ny, nz, light, overlay);
        put(vc, pos, nrm, dx, dy, dz, u0, v0, nx, ny, nz, light, overlay);
    }

    private static void put(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, float x, float y, float z,
                            float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.vertex(pos, x * PX, y * PX, z * PX)
                .color(255, 255, 255, 255)
                .texture(u, v)
                .overlay(overlay)
                .light(light)
                .normal(nrm, nx, ny, nz)
                .next();
    }
}
