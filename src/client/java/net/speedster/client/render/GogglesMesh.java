package net.speedster.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.speedster.SpeedsterMod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 방풍 고글 3D (플레이어 머리 모델 좌표 px: 머리 x -4~4, y -8(정수리)~0(목), 앞 z = -4, 겉옷 층 0.5px 바깥에 맞춤).
 *  - 은색 크롬 렌즈 테 두 개 (12각 고리, 두께 있음) + 짙은 청흑색 렌즈 (하이라이트 줄)
 *  - 콧등 다리, 옆으로 감싸는 크롬 날개
 *  - 머리를 한 바퀴 두르는 검은 가죽 끈
 * 텍스처 64x32: 크롬 [0,16) · 렌즈 [16,32) · 가죽 끈 [32,48) · 패드 [48,64)
 */
public final class GogglesMesh {
    private GogglesMesh() {}

    public static final Identifier TEX = SpeedsterMod.id("textures/entity/speedster_goggles.png");
    private static final float TW = 64f;

    private static final class C {
        VertexConsumer vc;
        Matrix4f pos;
        Matrix3f nrm;
        int light;
    }

    private static void v(C c, double x, double y, double z, Vec3d n, float u, float vv) {
        c.vc.vertex(c.pos, (float) x, (float) y, (float) z).color(255, 255, 255, 255).texture(u, vv)
                .overlay(OverlayTexture.DEFAULT_UV).light(c.light).normal(c.nrm, (float) n.x, (float) n.y, (float) n.z).next();
    }

    private static void box(C c, double x0, double y0, double z0, double x1, double y1, double z1, float u0, float u1) {
        float a = u0 / TW, b = u1 / TW;
        double[][][] f = {
                {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}, {0, 0, 1}},
                {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}, {0, 0, -1}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}, {-1, 0, 0}},
                {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {1, 0, 0}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {0, -1, 0}},
                {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}, {0, 1, 0}}};
        for (double[][] q : f) {
            Vec3d n = new Vec3d(q[4][0], q[4][1], q[4][2]);
            v(c, q[0][0], q[0][1], q[0][2], n, a, 0.1f);
            v(c, q[1][0], q[1][1], q[1][2], n, b, 0.1f);
            v(c, q[2][0], q[2][1], q[2][2], n, b, 0.9f);
            v(c, q[3][0], q[3][1], q[3][2], n, a, 0.9f);
        }
    }

    /** 렌즈 테: 중심 (cx,cy), z0(뒤)~z1(앞), 반지름 rIn~rOut, 가로로 살짝 넓은 타원 */
    private static void rim(C c, double cx, double cy, double z0, double z1, double rIn, double rOut, double sx) {
        int n = 14;
        for (int s = 0; s < n; s++) {
            double a0 = Math.PI * 2 * s / n, a1 = Math.PI * 2 * (s + 1) / n;
            double c0 = Math.cos(a0) * sx, s0 = Math.sin(a0), c1 = Math.cos(a1) * sx, s1 = Math.sin(a1);
            float u0 = (s % 2) * 8f / TW, u1 = u0 + 8f / TW;
            Vec3d no = new Vec3d(Math.cos((a0 + a1) / 2), Math.sin((a0 + a1) / 2), 0);
            // 바깥 면
            v(c, cx + c0 * rOut, cy + s0 * rOut, z0, no, u0, 0.2f); v(c, cx + c1 * rOut, cy + s1 * rOut, z0, no, u1, 0.2f);
            v(c, cx + c1 * rOut, cy + s1 * rOut, z1, no, u1, 0.5f); v(c, cx + c0 * rOut, cy + s0 * rOut, z1, no, u0, 0.5f);
            // 안쪽 면
            Vec3d ni = no.multiply(-1);
            v(c, cx + c0 * rIn, cy + s0 * rIn, z1, ni, u0, 0.5f); v(c, cx + c1 * rIn, cy + s1 * rIn, z1, ni, u1, 0.5f);
            v(c, cx + c1 * rIn, cy + s1 * rIn, z0, ni, u1, 0.7f); v(c, cx + c0 * rIn, cy + s0 * rIn, z0, ni, u0, 0.7f);
            // 앞면 (반짝이는 테)
            Vec3d nf = new Vec3d(0, 0, -1);
            v(c, cx + c0 * rIn, cy + s0 * rIn, z1, nf, u0, 0.05f); v(c, cx + c0 * rOut, cy + s0 * rOut, z1, nf, u0, 0.15f);
            v(c, cx + c1 * rOut, cy + s1 * rOut, z1, nf, u1, 0.15f); v(c, cx + c1 * rIn, cy + s1 * rIn, z1, nf, u1, 0.05f);
            // 뒷면
            Vec3d nb = new Vec3d(0, 0, 1);
            v(c, cx + c1 * rIn, cy + s1 * rIn, z0, nb, u1, 0.8f); v(c, cx + c1 * rOut, cy + s1 * rOut, z0, nb, u1, 0.9f);
            v(c, cx + c0 * rOut, cy + s0 * rOut, z0, nb, u0, 0.9f); v(c, cx + c0 * rIn, cy + s0 * rIn, z0, nb, u0, 0.8f);
        }
    }

    /** 렌즈 유리: 살짝 볼록한 원판 (렌즈 텍스처 [16,32), 가운데가 앞으로 나옴) */
    private static void lens(C c, double cx, double cy, double z, double r, double sx) {
        int n = 14;
        Vec3d nf = new Vec3d(0, 0, -1);
        for (int s = 0; s < n; s++) {
            double a0 = Math.PI * 2 * s / n, a1 = Math.PI * 2 * (s + 1) / n;
            float ua = (24 + 7 * (float) Math.cos(a0)) / TW, va = 0.5f + 0.4f * (float) Math.sin(a0);
            float ub = (24 + 7 * (float) Math.cos(a1)) / TW, vb = 0.5f + 0.4f * (float) Math.sin(a1);
            v(c, cx, cy, z - 0.22, nf, 24 / TW, 0.5f);
            v(c, cx, cy, z - 0.22, nf, 24 / TW, 0.5f);
            v(c, cx + Math.cos(a1) * r * sx, cy + Math.sin(a1) * r, z, nf, ub, vb);
            v(c, cx + Math.cos(a0) * r * sx, cy + Math.sin(a0) * r, z, nf, ua, va);
        }
    }

    /** 머리 모델 좌표(블록 단위가 아닌 px; 안에서 1/16 축소) 에 고글을 그린다 */
    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light) {
        m.push();
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        C c = new C();
        c.vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        c.pos = m.peek().getPositionMatrix();
        c.nrm = m.peek().getNormalMatrix();
        c.light = light;
        double ly = -4.35, lz0 = -4.55, lz1 = -5.25;
        for (int s = -1; s <= 1; s += 2) {
            double lx = s * 2.05;
            rim(c, lx, ly, lz0, lz1, 1.28, 1.85, 1.1);
            lens(c, lx, ly, -5.05, 1.32, 1.1);
            // 옆 날개 (크롬) → 끈으로 이어짐
            box(c, s > 0 ? 3.9 : -4.95, -5.0, -5.0, s > 0 ? 4.95 : -3.9, -3.7, -3.7, 0, 16);
            // 가죽 끈: 옆면
            box(c, s > 0 ? 4.55 : -4.9, -4.95, -3.8, s > 0 ? 4.9 : -4.55, -3.75, 4.9, 32, 48);
        }
        // 콧등 다리
        box(c, -0.45, -4.7, -5.2, 0.45, -4.0, -4.6, 0, 16);
        // 뒤통수 끈
        box(c, -4.9, -4.95, 4.55, 4.9, -3.75, 4.9, 32, 48);
        // 끈 버클 (뒤)
        box(c, -0.8, -5.1, 4.85, 0.8, -3.6, 5.1, 0, 16);
        m.pop();
    }
}
