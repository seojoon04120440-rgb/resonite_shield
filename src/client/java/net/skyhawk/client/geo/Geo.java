package net.skyhawk.client.geo;

/**
 * 코드로 짓는 모델의 기본 도형 (마인크래프트 클래스를 쓰지 않는다 → 미리보기 도구에서도 같은 코드로 그린다).
 * 모든 면은 Sink 로 사각형 하나씩 보낸다. 법선은 받는 쪽이 (c-a)×(d-b) 로 계산하므로
 * 여기서 꼭짓점 순서를 "바깥에서 볼 때 반시계"로 맞춘다 (inside 점을 주면 자동으로 뒤집는다).
 * 텍스처 좌표는 64x64 px 기준.
 */
public final class Geo {
    private Geo() {}

    public static final int SOLID = 0, GLOW = 1, ADD = 2;

    public interface Sink {
        /** 사각형 a-b-c-d. uv = {u0,v0,u1,v1,u2,v2,u3,v3} (px). layer = SOLID/GLOW/ADD. 색은 ARGB (ADD 는 알파를 세기로 씀) */
        void quad(V3 a, V3 b, V3 c, V3 d, float[] uv, int layer, int c0, int c1, int c2, int c3);
    }

    /** 텍스처 구간 (px) */
    public record Tex(float u0, float v0, float u1, float v1) {
        public float u(double f) { return (float) (u0 + (u1 - u0) * f); }
        public float v(double f) { return (float) (v0 + (v1 - v0) * f); }
        public Tex sub(double fu0, double fv0, double fu1, double fv1) {
            return new Tex(u(fu0), v(fv0), u(fu1), v(fv1));
        }
    }

    public static final int WHITE = 0xFFFFFFFF;

    /** inside 점의 반대쪽을 향하도록 순서를 맞춰 보낸다 */
    public static void face(Sink s, V3 inside, V3 a, V3 b, V3 c, V3 d, float[] uv, int layer, int col) {
        V3 n = c.sub(a).cross(d.sub(b));
        V3 mid = a.add(b).add(c).add(d).mul(0.25);
        if (inside != null && n.dot(mid.sub(inside)) < 0) {
            s.quad(d, c, b, a, new float[]{uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]}, layer, col, col, col, col);
        } else {
            s.quad(a, b, c, d, uv, layer, col, col, col, col);
        }
    }

    static float[] uvRect(Tex t) {
        return new float[]{t.u0, t.v0, t.u1, t.v0, t.u1, t.v1, t.u0, t.v1};
    }

    /**
     * 육면체 (꼭짓점 8개: 0-3 윗면 둘레, 4-7 아랫면 둘레, i 와 i+4 가 위아래로 짝).
     * 옆면 4장은 side, 위·아래는 cap 텍스처.
     */
    public static void hexa(Sink s, V3[] p, Tex side, Tex cap, int layer, int col) {
        V3 in = V3.ZERO;
        for (V3 q : p) in = in.add(q);
        in = in.mul(1.0 / 8);
        face(s, in, p[0], p[1], p[2], p[3], uvRect(cap), layer, col);
        face(s, in, p[7], p[6], p[5], p[4], uvRect(cap), layer, col);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            face(s, in, p[i], p[j], p[j + 4], p[i + 4], uvRect(side), layer, col);
        }
    }

    /** 중심 c, 축 ex/ey/ez (단위), 반 크기 hx/hy/hz 인 상자 */
    public static void box(Sink s, V3 c, V3 ex, V3 ey, V3 ez, double hx, double hy, double hz, Tex side, Tex cap, int layer, int col) {
        V3 X = ex.mul(hx), Y = ey.mul(hy), Z = ez.mul(hz);
        V3[] p = {
                c.sub(X).sub(Y).sub(Z), c.add(X).sub(Y).sub(Z), c.add(X).sub(Y).add(Z), c.sub(X).sub(Y).add(Z),
                c.sub(X).add(Y).sub(Z), c.add(X).add(Y).sub(Z), c.add(X).add(Y).add(Z), c.sub(X).add(Y).add(Z)};
        hexa(s, p, side, cap, layer, col);
    }

    /** 축 정렬 상자 (min~max) */
    public static void aabb(Sink s, double x0, double y0, double z0, double x1, double y1, double z1, Tex side, Tex cap) {
        box(s, V3.of((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), V3.X, V3.Y, V3.Z,
                Math.abs(x1 - x0) / 2, Math.abs(y1 - y0) / 2, Math.abs(z1 - z0) / 2, side, cap, SOLID, WHITE);
    }

    /** a→b 막대: 단면 폭 w(n 방향)·h(b 방향) — 방향 축 d, 단면 축 n0 */
    public static void bar(Sink s, V3 a, V3 b, V3 n0, double w, double h, Tex side, Tex cap) {
        V3 d = b.sub(a);
        double L = d.len();
        if (L < 1.0E-6) return;
        V3 t = d.mul(1 / L);
        V3 n = n0.sub(t.mul(n0.dot(t))).norm();
        V3 bb = t.cross(n);
        box(s, a.add(b).mul(0.5), t, n, bb, L / 2, w / 2, h / 2, side, cap, SOLID, WHITE);
    }

    /** a→b 테이퍼 관 (sides 각). caps=true 면 양 끝을 막는다 */
    public static void tube(Sink s, V3 a, V3 b, V3 n0, double ra, double rb, int sides, Tex tex, boolean caps, int layer, int col) {
        V3 d = b.sub(a);
        if (d.len() < 1.0E-6) return;
        V3 t = d.norm();
        V3 n = n0.sub(t.mul(n0.dot(t)));
        n = n.len() < 1.0E-6 ? t.perp() : n.norm();
        V3 bn = t.cross(n);
        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides, a1 = Math.PI * 2 * (i + 1) / sides;
            V3 d0 = V3.rot(n, bn, a0), d1 = V3.rot(n, bn, a1);
            float u0 = tex.u((double) i / sides), u1 = tex.u((double) (i + 1) / sides);
            V3 p0 = a.add(d0.mul(ra)), p1 = a.add(d1.mul(ra)), p2 = b.add(d1.mul(rb)), p3 = b.add(d0.mul(rb));
            // 바깥 = 축에서 먼 쪽
            V3 axisPt = a.add(b).mul(0.5);
            face(s, axisPt, p0, p1, p2, p3, new float[]{u0, tex.v0(), u1, tex.v0(), u1, tex.v1(), u0, tex.v1()}, layer, col);
            if (caps) {
                float uc = tex.u(0.5), vc = tex.v(0.5);
                face(s, a.add(t.mul(1)), a, a.add(d0.mul(ra)), a.add(d1.mul(ra)), a, new float[]{uc, vc, u0, tex.v0(), u1, tex.v0(), uc, vc}, layer, col);
                face(s, b.sub(t.mul(1)), b, b.add(d0.mul(rb)), b.add(d1.mul(rb)), b, new float[]{uc, vc, u0, tex.v1(), u1, tex.v1(), uc, vc}, layer, col);
            }
        }
    }

    /** 원반(두께 h): 중심 c, 축 t */
    public static void disc(Sink s, V3 c, V3 t, double r, double h, int sides, Tex side, int layer, int col) {
        V3 tn = t.norm();
        tube(s, c.sub(tn.mul(h / 2)), c.add(tn.mul(h / 2)), tn.perp(), r, r, sides, side, true, layer, col);
    }

    /**
     * 볼록 다각형 판을 두께 th 로 뽑아낸다. 판 좌표 (u,v) → 점 = o + U*u + V*v, 두께 방향 N.
     * top/bottom 은 판 면 텍스처 (u→텍스처 v, v→텍스처 u: 깃털처럼 길이 방향이 텍스처 세로), side 는 옆면.
     */
    public static void plate(Sink s, V3 o, V3 U, V3 V, V3 N, double[][] poly, double th, double uMax, double vMin, double vMax,
                             Tex top, Tex side, int layer, int col) {
        int n = poly.length;
        V3[] a = new V3[n], b = new V3[n];
        V3 h = N.mul(th / 2);
        V3 cen = V3.ZERO;
        for (int i = 0; i < n; i++) {
            V3 p = o.add(U.mul(poly[i][0])).add(V.mul(poly[i][1]));
            a[i] = p.add(h);
            b[i] = p.sub(h);
            cen = cen.add(p);
        }
        cen = cen.mul(1.0 / n);
        float[] tu = new float[n], tv = new float[n];
        for (int i = 0; i < n; i++) {
            tu[i] = top.u((poly[i][1] - vMin) / (vMax - vMin));
            tv[i] = top.v(poly[i][0] / uMax);
        }
        // 위·아래: 부채꼴을 사각형(마지막 점 중복)으로
        for (int i = 1; i + 1 < n; i += 2) {
            int j = i + 1, k = Math.min(i + 2, n - 1);
            face(s, cen.sub(N), a[0], a[i], a[j], a[k], new float[]{tu[0], tv[0], tu[i], tv[i], tu[j], tv[j], tu[k], tv[k]}, layer, col);
            face(s, cen.add(N), b[k], b[j], b[i], b[0], new float[]{tu[k], tv[k], tu[j], tv[j], tu[i], tv[i], tu[0], tv[0]}, layer, col);
        }
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            face(s, cen, a[i], a[j], b[j], b[i], new float[]{side.u0(), side.v0(), side.u1(), side.v0(), side.u1(), side.v1(), side.u0(), side.v1()}, layer, col);
        }
    }

    /** 가산 원뿔 (불꽃·빛줄기): base 중심, 방향 d(길이 포함), 반지름 r, 가장자리→중심 색 */
    public static void cone(Sink s, V3 base, V3 d, double r, int sides, int colBase, int colTip) {
        V3 t = d.norm();
        V3 n = t.perp(), bn = t.cross(n);
        V3 tip = base.add(d);
        float[] uv = new float[8];
        for (int i = 0; i < sides; i++) {
            V3 d0 = V3.rot(n, bn, Math.PI * 2 * i / sides).mul(r), d1 = V3.rot(n, bn, Math.PI * 2 * (i + 1) / sides).mul(r);
            s.quad(base.add(d0), base.add(d1), tip, tip, uv, ADD, colBase, colBase, colTip, colTip);
        }
    }

    public static int argb(double a, double r, double g, double b) {
        return ((int) (clamp(a) * 255) << 24) | ((int) (clamp(r) * 255) << 16) | ((int) (clamp(g) * 255) << 8) | (int) (clamp(b) * 255);
    }

    public static double clamp(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    public static double smooth(double t) {
        t = clamp(t);
        return t * t * (3 - 2 * t);
    }

    /** 끝에서 살짝 넘쳤다 돌아오는 이징 */
    public static double backOut(double t) {
        t = clamp(t);
        double c1 = 1.4, c3 = c1 + 1;
        return 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2);
    }
}
