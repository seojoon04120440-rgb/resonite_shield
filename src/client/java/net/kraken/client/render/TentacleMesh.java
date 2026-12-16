package net.kraken.client.render;

import net.kraken.KrakenMod;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 촉수 메시: 점 목록을 따라 원판 마디를 하나하나 쌓는다 (영상의 척추 같은 판 더미).
 *  - 마디마다: 8각 관(강철) + 앞쪽에 두툼한 원판 테(구리/황동) — 원판이 촉수 방향에 맞춰 기울어진다
 *  - 평행 이동 프레임으로 비틀림 없이
 *  - 끝: 집게 하우징 + 가운데 센서 눈(발광) + 세 갈래 발톱 (벌어짐 0~1, 닫히면 창처럼 모임)
 * 텍스처 64x32: 원판 테 [0,32) · 관 [32,48) · 집게 [48,64). 강화형은 다른 텍스처.
 */
public final class TentacleMesh {
    private TentacleMesh() {}

    public static final Identifier BASE = KrakenMod.id("textures/entity/kraken_rig_base.png");
    public static final Identifier BASE_R = KrakenMod.id("textures/entity/kraken_rig_reinforced.png");
    public static final Identifier GLOW = KrakenMod.id("textures/entity/kraken_rig_glow.png");
    private static final float TW = 64f;

    public interface Light {
        int at(Vec3d p);
    }

    private static final class Ctx {
        VertexConsumer vc;
        Matrix4f pos;
        Matrix3f nrm;
        int light;
    }

    private static void v(Ctx c, Vec3d p, Vec3d n, float u, float vv) {
        c.vc.vertex(c.pos, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).texture(u, vv)
                .overlay(OverlayTexture.DEFAULT_UV).light(c.light).normal(c.nrm, (float) n.x, (float) n.y, (float) n.z).next();
    }

    /** a→b 사이 테이퍼 관 (sides 각). u0..u1 텍스처 구간(px) */
    private static void tube(Ctx c, Vec3d a, Vec3d b, Vec3d n0, Vec3d b0, double ra, double rb, int sides, float u0, float u1, float v0, float v1) {
        for (int s = 0; s < sides; s++) {
            double t0 = Math.PI * 2 * s / sides, t1 = Math.PI * 2 * (s + 1) / sides;
            Vec3d d0 = n0.multiply(Math.cos(t0)).add(b0.multiply(Math.sin(t0)));
            Vec3d d1 = n0.multiply(Math.cos(t1)).add(b0.multiply(Math.sin(t1)));
            float ua = (u0 + (u1 - u0) * s / sides) / TW, ub = (u0 + (u1 - u0) * (s + 1) / sides) / TW;
            v(c, a.add(d0.multiply(ra)), d0, ua, v0);
            v(c, a.add(d1.multiply(ra)), d1, ub, v0);
            v(c, b.add(d1.multiply(rb)), d1, ub, v1);
            v(c, b.add(d0.multiply(rb)), d0, ua, v1);
        }
    }

    /** 원판 (두께 있는 고리): 중심 c, 축 t, 안 반지름 ri, 밖 rr, 두께 h */
    private static void disc(Ctx c, Vec3d center, Vec3d t, Vec3d n0, Vec3d b0, double ri, double rr, double h, int sides, float u0, float u1) {
        Vec3d a = center.subtract(t.multiply(h / 2)), b = center.add(t.multiply(h / 2));
        tube(c, a, b, n0, b0, rr, rr, sides, u0, u1, 0.1f, 0.35f);
        // 앞뒤 면
        for (int s = 0; s < sides; s++) {
            double t0 = Math.PI * 2 * s / sides, t1 = Math.PI * 2 * (s + 1) / sides;
            Vec3d d0 = n0.multiply(Math.cos(t0)).add(b0.multiply(Math.sin(t0)));
            Vec3d d1 = n0.multiply(Math.cos(t1)).add(b0.multiply(Math.sin(t1)));
            float ua = (u0 + (u1 - u0) * s / sides) / TW, ub = (u0 + (u1 - u0) * (s + 1) / sides) / TW;
            Vec3d nb = t, na = t.multiply(-1);
            v(c, b.add(d0.multiply(ri)), nb, ua, 0.5f); v(c, b.add(d1.multiply(ri)), nb, ub, 0.5f);
            v(c, b.add(d1.multiply(rr)), nb, ub, 0.4f); v(c, b.add(d0.multiply(rr)), nb, ua, 0.4f);
            v(c, a.add(d0.multiply(rr)), na, ua, 0.4f); v(c, a.add(d1.multiply(rr)), na, ub, 0.4f);
            v(c, a.add(d1.multiply(ri)), na, ub, 0.5f); v(c, a.add(d0.multiply(ri)), na, ua, 0.5f);
        }
    }

    private static Vec3d perp(Vec3d t) {
        Vec3d ref = Math.abs(t.y) < 0.9 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0);
        return t.crossProduct(ref).normalize();
    }

    /**
     * 촉수 하나. pts = 마디 점(행렬 원점 기준), r0/r1 = 뿌리/끝 반지름, skip = 앞에서 그리지 않을 마디 수(1인칭).
     * open = 집게 벌어짐 0~1, roll = 집게 회전, eye = 센서 눈 색.
     */
    public static void chain(MatrixStack m, VertexConsumerProvider vcp, Vec3d[] pts, double r0, double r1, Light light, int skip,
                             boolean reinforced, float open, float roll, float[] eye) {
        int n = pts.length;
        if (n < 3) return;
        Ctx c = new Ctx();
        c.vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(reinforced ? BASE_R : BASE));
        c.pos = m.peek().getPositionMatrix();
        c.nrm = m.peek().getNormalMatrix();
        Vec3d t = pts[1].subtract(pts[0]).normalize();
        Vec3d nn = perp(t);
        for (int j = 0; j < n - 1; j++) {
            Vec3d a = pts[j], b = pts[j + 1];
            Vec3d d = b.subtract(a);
            double len = d.length();
            if (len < 1.0E-5) continue;
            Vec3d tn = d.multiply(1 / len);
            // 평행 이동: 이전 법선을 새 접선에 수직으로 투영
            nn = nn.subtract(tn.multiply(nn.dotProduct(tn)));
            if (nn.lengthSquared() < 1.0E-8) nn = perp(tn);
            nn = nn.normalize();
            Vec3d bn = tn.crossProduct(nn);
            t = tn;
            if (j < skip) continue;
            c.light = light.at(a);
            double fa = (double) j / (n - 1), fb = (double) (j + 1) / (n - 1);
            double ra = MathHelper.lerp(fa, r0, r1), rb = MathHelper.lerp(fb, r0, r1);
            float vv0 = (float) (j % 4) / 4f * 0.5f + 0.5f, vv1 = vv0 + 0.125f;
            tube(c, a, b, nn, bn, ra * 0.8, rb * 0.8, 8, 32, 48, vv0, vv1);
            disc(c, a.add(tn.multiply(len * 0.5)), tn, nn, bn, ra * 0.78, ra * 1.12, len * 0.5, 12, 0, 32);
        }
        // 집게
        Vec3d tip = pts[n - 1];
        c.light = light.at(tip);
        Vec3d nb = t.crossProduct(nn);
        double rr = r1 * 1.25;
        Vec3d hEnd = tip.add(t.multiply(rr * 1.6));
        tube(c, tip.subtract(t.multiply(rr * 0.3)), hEnd, nn, nb, rr * 0.9, rr * 1.15, 10, 48, 64, 0.0f, 0.3f);
        disc(c, hEnd, t, nn, nb, rr * 0.35, rr * 1.2, rr * 0.25, 10, 48, 64);
        double ang0 = roll;
        double openA = Math.toRadians(MathHelper.lerp(open, 6, 58));
        double bendA = Math.toRadians(MathHelper.lerp(open, 20, 62));
        for (int k = 0; k < 3; k++) {
            double a = ang0 + k * Math.PI * 2 / 3;
            Vec3d rad = nn.multiply(Math.cos(a)).add(nb.multiply(Math.sin(a)));
            Vec3d hinge = hEnd.add(rad.multiply(rr * 0.85));
            Vec3d d1 = t.multiply(Math.cos(openA)).add(rad.multiply(Math.sin(openA))).normalize();
            Vec3d e1 = hinge.add(d1.multiply(rr * 2.6));
            Vec3d d2 = t.multiply(Math.cos(openA - bendA)).add(rad.multiply(Math.sin(openA - bendA))).normalize();
            Vec3d e2 = e1.add(d2.multiply(rr * 2.2));
            Vec3d side = rad.crossProduct(d1).normalize();
            prong(c, hinge, e1, rad, side, rr * 0.42, rr * 0.3);
            Vec3d side2 = rad.crossProduct(d2).normalize();
            prong(c, e1, e2, rad, side2, rr * 0.3, rr * 0.04);
        }
        // 센서 눈 (발광)
        VertexConsumer g = vcp.getBuffer(RenderLayer.getEyes(GLOW));
        Vec3d eyeC = hEnd.add(t.multiply(rr * 0.14));
        int er = (int) (eye[0] * 255), eg = (int) (eye[1] * 255), eb = (int) (eye[2] * 255);
        for (int s = 0; s < 10; s++) {
            double t0 = Math.PI * 2 * s / 10, t1 = Math.PI * 2 * (s + 1) / 10;
            Vec3d d0 = nn.multiply(Math.cos(t0)).add(nb.multiply(Math.sin(t0))).multiply(rr * 0.42);
            Vec3d d1 = nn.multiply(Math.cos(t1)).add(nb.multiply(Math.sin(t1))).multiply(rr * 0.42);
            for (Vec3d q : new Vec3d[]{eyeC, eyeC.add(d0), eyeC.add(d1), eyeC}) {
                g.vertex(c.pos, (float) q.x, (float) q.y, (float) q.z).color(er, eg, eb, 255).texture(56 / TW, 0.5f)
                        .overlay(OverlayTexture.DEFAULT_UV).light(0xF000F0).normal(c.nrm, (float) t.x, (float) t.y, (float) t.z).next();
            }
        }
    }

    /** 집게 발톱 한 마디: 납작한 사각 기둥 */
    private static void prong(Ctx c, Vec3d a, Vec3d b, Vec3d rad, Vec3d side, double wa, double wb) {
        Vec3d[] ca = {a.add(side.multiply(wa)).add(rad.multiply(wa * 0.5)), a.subtract(side.multiply(wa)).add(rad.multiply(wa * 0.5)),
                a.subtract(side.multiply(wa)).subtract(rad.multiply(wa * 0.5)), a.add(side.multiply(wa)).subtract(rad.multiply(wa * 0.5))};
        Vec3d[] cb = {b.add(side.multiply(wb)).add(rad.multiply(wb * 0.5)), b.subtract(side.multiply(wb)).add(rad.multiply(wb * 0.5)),
                b.subtract(side.multiply(wb)).subtract(rad.multiply(wb * 0.5)), b.add(side.multiply(wb)).subtract(rad.multiply(wb * 0.5))};
        for (int s = 0; s < 4; s++) {
            int s2 = (s + 1) % 4;
            Vec3d nrm = ca[s].add(ca[s2]).multiply(0.5).subtract(a).normalize();
            float u0 = (48 + s * 4) / TW, u1 = (52 + s * 4) / TW;
            v(c, ca[s], nrm, u0, 0.35f);
            v(c, ca[s2], nrm, u1, 0.35f);
            v(c, cb[s2], nrm, u1, 0.48f);
            v(c, cb[s], nrm, u0, 0.48f);
        }
        Vec3d tn = b.subtract(a).normalize();
        v(c, cb[0], tn, 0.8f, 0.5f); v(c, cb[1], tn, 0.85f, 0.5f); v(c, cb[2], tn, 0.85f, 0.55f); v(c, cb[3], tn, 0.8f, 0.55f);
    }

    /** 축 정렬 상자 (px 단위, 텍스처 구간 u0..u1) */
    private static void box(Ctx c, double x0, double y0, double z0, double x1, double y1, double z1, float u0, float u1) {
        float a = u0 / TW, b = u1 / TW;
        Vec3d[][] faces = {
                {new Vec3d(x0, y0, z1), new Vec3d(x1, y0, z1), new Vec3d(x1, y1, z1), new Vec3d(x0, y1, z1), new Vec3d(0, 0, 1)},
                {new Vec3d(x1, y0, z0), new Vec3d(x0, y0, z0), new Vec3d(x0, y1, z0), new Vec3d(x1, y1, z0), new Vec3d(0, 0, -1)},
                {new Vec3d(x0, y0, z0), new Vec3d(x0, y0, z1), new Vec3d(x0, y1, z1), new Vec3d(x0, y1, z0), new Vec3d(-1, 0, 0)},
                {new Vec3d(x1, y0, z1), new Vec3d(x1, y0, z0), new Vec3d(x1, y1, z0), new Vec3d(x1, y1, z1), new Vec3d(1, 0, 0)},
                {new Vec3d(x0, y0, z0), new Vec3d(x1, y0, z0), new Vec3d(x1, y0, z1), new Vec3d(x0, y0, z1), new Vec3d(0, -1, 0)},
                {new Vec3d(x0, y1, z1), new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z0), new Vec3d(x0, y1, z0), new Vec3d(0, 1, 0)}};
        for (Vec3d[] f : faces) {
            v(c, f[0], f[4], a, 0.55f);
            v(c, f[1], f[4], b, 0.55f);
            v(c, f[2], f[4], b, 0.95f);
            v(c, f[3], f[4], a, 0.95f);
        }
    }

    /**
     * 하네스 — 플레이어 몸 모델 좌표(px, y 아래로, 등 = +z):
     * 등판(어두운 강철) + 가로 골 3줄 + 어깨끈 2개 + 허리띠 + 촉수 소켓 4개(붉은 테)
     */
    public static void harness(MatrixStack m, VertexConsumerProvider vcp, int light, boolean reinforced) {
        Ctx c = new Ctx();
        c.vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(reinforced ? BASE_R : BASE));
        m.push();
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        c.pos = m.peek().getPositionMatrix();
        c.nrm = m.peek().getNormalMatrix();
        c.light = light;
        // 등판
        box(c, -3.6, 0.6, 2.05, 3.6, 10.2, 3.1, 32, 48);
        for (double y : new double[]{2.4, 5.2, 8.0}) box(c, -3.2, y, 3.1, 3.2, y + 0.7, 3.45, 48, 64);
        // 어깨끈 (몸을 넘어 앞까지)
        for (int s = -1; s <= 1; s += 2) {
            box(c, s * 2.4 - 0.7, -0.25, -2.25, s * 2.4 + 0.7, 0.55, 2.3, 32, 40);
            box(c, s * 2.4 - 0.7, 0.0, -2.3, s * 2.4 + 0.7, 5.0, -2.05, 32, 40);
        }
        // 허리띠
        box(c, -4.2, 9.2, -2.3, 4.2, 10.6, 2.3, 32, 40);
        box(c, -1.0, 9.0, -2.5, 1.0, 10.8, -2.25, 48, 56);
        // 소켓 4개 (위 2, 아래 2) — 등판에서 뒤·바깥으로 기울어진 짧은 원통
        for (int s = -1; s <= 1; s += 2) {
            for (double y : new double[]{2.6, 8.0}) {
                Vec3d cc = new Vec3d(s * 2.5, y, 3.1);
                Vec3d ax = new Vec3d(s * 0.55, y < 5 ? -0.45 : 0.15, 1).normalize();
                Vec3d n0 = perp(ax), b0 = ax.crossProduct(n0);
                tube(c, cc, cc.add(ax.multiply(1.5)), n0, b0, 1.2, 1.0, 10, 48, 64, 0f, 0.3f);
                disc(c, cc.add(ax.multiply(1.5)), ax, n0, b0, 0.45, 1.25, 0.45, 10, 0, 32);
            }
        }
        m.pop();
    }
}
