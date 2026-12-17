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
 * 방풍 고글 3D — 얼굴을 감싸는 스포츠·라이더 고글 (영상 참고).
 * 플레이어 머리 모델 좌표(px): 머리 x -4~4, y -8(정수리)~0(목), 얼굴 앞 z = -4 (겉옷 층 -4.5).
 *  - 두 렌즈는 가로로 넓은 둥근 사각형(스쿼클), 바깥쪽이 살짝 아래로 처짐, 코 위에서 프레임이 이어짐
 *  - 전체가 얼굴 앞 원통면(반지름 5.6)을 따라 휘어 관자놀이까지 감싼다
 *  - 두툼한 검은 프레임(앞·뒤·안·바깥 면이 있는 입체 테), 연한 스모크 렌즈(반투명 + 하이라이트)
 *  - 관자놀이에서 뒤통수로 도는 납작한 검은 끈
 * 텍스처 64x32: 프레임 [0,16) · 렌즈 [16,32)(반투명) · 끈 [32,48) · 프레임 하이라이트 [48,64)
 */
public final class GogglesMesh {
    private GogglesMesh() {}

    public static final Identifier TEX = SpeedsterMod.id("textures/entity/speedster_goggles.png");
    private static final float TW = 64f;
    /** 얼굴 앞 원통면: 중심 z = CZ, 반지름 R → 정면 z = -4.8, x = ±4.75 에서 z ≈ -2.2 */
    private static final double R = 5.6, CZ = 0.8;
    private static final int SEG = 32;

    private static final class C {
        VertexConsumer vc;
        Matrix4f pos;
        Matrix3f nrm;
        int light;
        int alpha = 255;
    }

    private static void v(C c, Vec3d p, Vec3d n, float u, float vv) {
        c.vc.vertex(c.pos, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, c.alpha).texture(u, vv)
                .overlay(OverlayTexture.DEFAULT_UV).light(c.light).normal(c.nrm, (float) n.x, (float) n.y, (float) n.z).next();
    }

    /** 원통면 위의 점: 정면 기준 x 위치·높이 y·면에서 바깥으로 off */
    private static Vec3d on(double x, double y, double off) {
        double a = Math.asin(Math.max(-0.995, Math.min(0.995, x / R)));
        double r = R + off;
        return new Vec3d(r * Math.sin(a), y, CZ - r * Math.cos(a));
    }

    private static Vec3d normalAt(double x) {
        double a = Math.asin(Math.max(-0.995, Math.min(0.995, x / R)));
        return new Vec3d(Math.sin(a), 0, -Math.cos(a));
    }

    /** 렌즈 윤곽 (스쿼클): side = +1 오른쪽, -1 왼쪽. grow = 바깥으로 키움 */
    private static double[][] outline(int side, double grow) {
        double xc = 2.3 * side, yc = -4.35;
        double hw = 1.85 + grow, hh = 1.1 + grow * 0.9;
        double[][] pts = new double[SEG][2];
        for (int i = 0; i < SEG; i++) {
            double t = Math.PI * 2 * i / SEG;
            double ct = Math.cos(t), st = Math.sin(t);
            double px = Math.signum(ct) * Math.pow(Math.abs(ct), 2.0 / 4.5);
            double py = Math.signum(st) * Math.pow(Math.abs(st), 2.0 / 4.5);
            double x = xc + hw * px;
            double y = yc + hh * py;
            // 바깥쪽이 살짝 아래로 (얼굴 윤곽을 따라)
            y += (x - xc) * side * 0.16;
            // 코 쪽 아래 모서리를 둥글게 깎아 콧등 자리
            if (side * (x - xc) < -hw * 0.45 && y > yc + hh * 0.3) y -= 0.35 * (y - (yc + hh * 0.3));
            pts[i][0] = x;
            pts[i][1] = y;
        }
        return pts;
    }

    private static void quad(C c, Vec3d a, Vec3d b, Vec3d cc, Vec3d d, Vec3d n, float u0, float u1, float v0, float v1) {
        v(c, a, n, u0, v0);
        v(c, b, n, u1, v0);
        v(c, cc, n, u1, v1);
        v(c, d, n, u0, v1);
    }

    /** 한쪽 렌즈의 입체 프레임 */
    private static void frame(C c, int side) {
        double[][] in = outline(side, 0), out = outline(side, 0.55);
        double front = 0.38, back = -0.3;
        for (int i = 0; i < SEG; i++) {
            int j = (i + 1) % SEG;
            float u0 = (i % 4) * 4f / TW, u1 = u0 + 4f / TW;
            // 앞면 (얼굴에서 먼 쪽)
            quad(c, on(in[i][0], in[i][1], front), on(out[i][0], out[i][1], front), on(out[j][0], out[j][1], front), on(in[j][0], in[j][1], front),
                    normalAt((in[i][0] + out[j][0]) / 2), u0, u1, 0.05f, 0.3f);
            // 뒷면 (얼굴에 닿는 패드)
            quad(c, on(in[j][0], in[j][1], back), on(out[j][0], out[j][1], back), on(out[i][0], out[i][1], back), on(in[i][0], in[i][1], back),
                    normalAt(in[i][0]).multiply(-1), u0, u1, 0.7f, 0.95f);
            // 바깥 테두리 면
            Vec3d no = new Vec3d(out[i][0] - (2.3 * side), out[i][1] + 4.35, 0).normalize();
            quad(c, on(out[i][0], out[i][1], front), on(out[i][0], out[i][1], back), on(out[j][0], out[j][1], back), on(out[j][0], out[j][1], front),
                    no, (48 + (i % 4) * 4) / TW, (52 + (i % 4) * 4) / TW, 0.2f, 0.6f);
            // 안쪽 테두리 면 (렌즈를 둘러싼 벽)
            quad(c, on(in[j][0], in[j][1], front), on(in[j][0], in[j][1], back), on(in[i][0], in[i][1], back), on(in[i][0], in[i][1], front),
                    no.multiply(-1), u0, u1, 0.35f, 0.6f);
        }
    }

    /** 렌즈: 원통면을 따라 휜 반투명 판 (가운데에서 부채꼴) */
    private static void lens(C c, int side) {
        double[][] in = outline(side, 0.05);
        double xc = 2.3 * side, yc = -4.35, off = 0.12;
        Vec3d ctr = on(xc, yc, off);
        Vec3d n = normalAt(xc);
        for (int i = 0; i < SEG; i++) {
            int j = (i + 1) % SEG;
            double ui = 24 + 7 * (in[i][0] - xc) / 2.0 * side, vi = 0.5 + 0.42 * (in[i][1] - yc) / 1.2;
            double uj = 24 + 7 * (in[j][0] - xc) / 2.0 * side, vj = 0.5 + 0.42 * (in[j][1] - yc) / 1.2;
            v(c, ctr, n, 24 / TW, 0.5f);
            v(c, ctr, n, 24 / TW, 0.5f);
            v(c, on(in[j][0], in[j][1], off), normalAt(in[j][0]), (float) (uj / TW), (float) vj);
            v(c, on(in[i][0], in[i][1], off), normalAt(in[i][0]), (float) (ui / TW), (float) vi);
        }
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
            v(c, new Vec3d(q[0][0], q[0][1], q[0][2]), n, a, 0.1f);
            v(c, new Vec3d(q[1][0], q[1][1], q[1][2]), n, b, 0.1f);
            v(c, new Vec3d(q[2][0], q[2][1], q[2][2]), n, b, 0.9f);
            v(c, new Vec3d(q[3][0], q[3][1], q[3][2]), n, a, 0.9f);
        }
    }

    /** 머리 모델 좌표(px, 안에서 1/16 축소)에 고글을 그린다. strap = 뒤통수 끈까지 그릴지 */
    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light, boolean strap) {
        m.push();
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        C c = new C();
        c.pos = m.peek().getPositionMatrix();
        c.nrm = m.peek().getNormalMatrix();
        c.light = light;
        c.vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        frame(c, 1);
        frame(c, -1);
        // 콧등: 두 프레임 위쪽을 잇는 짧은 다리
        for (double off : new double[]{0.38, -0.3}) {
            Vec3d n = normalAt(0);
            quad(c, on(-0.7, -5.25, off), on(0.7, -5.25, off), on(0.7, -4.55, off), on(-0.7, -4.55, off), off > 0 ? n : n.multiply(-1), 0, 8 / TW, 0.1f, 0.3f);
        }
        if (strap) {
            for (int s = -1; s <= 1; s += 2) {
                Vec3d t = on(4.7 * s, -4.4, -0.05);
                double x0 = s > 0 ? 4.55 : -4.82, x1 = s > 0 ? 4.82 : -4.55;
                box(c, x0, -4.85, Math.min(t.z, 4.6), x1, -3.95, 4.85, 32, 48);
            }
            box(c, -4.82, -4.85, 4.58, 4.82, -3.95, 4.85, 32, 48);
        }
        c.vc = vcp.getBuffer(RenderLayer.getEntityTranslucent(TEX));
        c.alpha = 255;
        lens(c, 1);
        lens(c, -1);
        m.pop();
    }

    public static void render(MatrixStack m, VertexConsumerProvider vcp, int light) {
        render(m, vcp, light, true);
    }
}
