package net.skyhawk.client.geo;

import static net.skyhawk.client.geo.Geo.*;

/**
 * 스카이호크 기계 날개 + 비행 팩 (플레이어 몸 모델 좌표, px: x 좌우, y 아래, +z 등 쪽).
 * 영상 참고: 등에 세로로 긴 건메탈 포드 두 개(가운데 척추, 아래 안쪽에 붉은 표시등, 밑면 분사구),
 * 포드 위 바깥 모서리의 어깨 관절에서 3마디 날개 뼈대(앞전)가 뻗고, 그 뒤로 각진 은회색 깃판이 겹겹이 늘어진다.
 * 접으면 깃판이 뼈대 쪽으로 모이며 짧아지고(망원식), 뼈대가 지그재그로 접혀 포드 안으로 들어간다.
 *
 * 관절 기준틀 (날개마다): S = 바깥(날개 끝) 방향, F = 깃판이 늘어지는 방향(서 있을 때 아래), N = 등 쪽.
 *  raise  : 끝을 위로 (S → -F)          sweep: 끝을 등 쪽으로 (S → N)      twist: 깃판을 등 쪽으로 (F → N)
 *  elbowN : 팔꿈치를 뒷전 쪽으로 접기 (평면 안)   elbowF: 팔꿈치를 앞(-N)으로 감기 (가드)
 */
public final class WingGeo {
    private WingGeo() {}

    // ── 텍스처 구간 (skyhawk_wings.png 64x64) ──
    public static final Tex PACK = new Tex(0, 0, 16, 32), PACK_EDGE = new Tex(0, 32, 16, 48), PACK_DARK = new Tex(0, 48, 16, 64);
    public static final Tex FEATHER = new Tex(16, 0, 32, 64), FEATHER_EDGE = new Tex(16, 0, 17, 64);
    public static final Tex SPAR = new Tex(32, 0, 40, 32), JOINT = new Tex(32, 32, 40, 64);
    public static final Tex STRAP = new Tex(40, 0, 48, 64), RED_LIGHT = new Tex(48, 0, 56, 16), NOZZLE = new Tex(48, 16, 56, 32);
    public static final Tex RED_PAINT = new Tex(56, 0, 64, 32), GUN = new Tex(56, 32, 64, 64), BUCKLE = new Tex(48, 32, 56, 48);

    /** 렌더 한 번에 필요한 날개 상태 (모두 0~1, bank 는 -1~1) */
    public static final class Pose {
        public double open = 1;          // 전개 진행도 (0 = 포드 안, 1 = 다 폄)
        public double ground = 1;        // 땅 위
        public double walk;              // 땅에서 걷는 중 (날개를 반쯤 접어 뒤로 늘어뜨림)
        public double glide, hover, dive, guard, boost;
        public double bank;              // 선회 (+ = 오른쪽)
        public double flap;              // 호버링 날갯짓 위상 (라디안)
        public double speed;             // 비행 속도 0~1
        public double thrust;            // 분사 세기 0~1
        public double time;              // 틱 (떨림·불꽃 깜빡임)
        public double tilt, roll;        // 몸 자세 (도): 앞으로 숙임, 옆으로 기울임 (렌더러가 몸 전체에 적용)
        public boolean lod;              // 멀리 있으면 잔 부품(보강 골·유압관·줄무늬)을 뺀다
    }

    // 자세표: raise, sweep, twist, elbowN, elbowF, wristN, wristF, fan, ext(깃 길이)
    static final double[] STAND = {8, 8, 0, 8, 0, 6, 0, 1.0, 1.0};
    public static final double[] WALK = {0, 85, 0, 30, 0, 25, 0, 0.4, 0.75};
    static final double[] GLIDE = {-6, 10, -12, 6, 0, 10, 0, 1.0, 1.0};
    static final double[] BOOST = {-18, 12, -6, 12, 0, 18, 0, 0.8, 1.0};
    static final double[] DIVE = {-72, 30, 0, 56, 0, 70, 0, 0.22, 0.8};
    static final double[] HOVER = {22, -14, 30, 10, 0, -12, 0, 1.0, 1.0};
    public static final double[] GUARD = {18, -60, 20, 0, 78, 0, 34, 0.95, 1.0};
    static final double[] STOW = {-92, 10, 0, 18, 0, 10, 0, 0.0, 0.3};

    // 날개 뼈대 길이 (px)
    private static final double LA = 6.5, LB = 8.5, LC = 6.5;

    /** 깃판: 마디(0=A,1=B,2=C), 마디 위 위치, 길이, 폭, 펼친 각(+ = 바깥), 덮깃 여부 */
    private record Feather(int seg, double t, double len, double w, double ang, boolean covert) {}

    private static final Feather[] FEATHERS = {
            // 덮깃 (짧은 윗줄) — 먼저 그려 아래에 깔리고, 등 쪽(N)으로 살짝 띄워 겹쳐 보이게
            new Feather(0, 0.25, 6.5, 4.2, -6, true), new Feather(0, 0.75, 7.5, 4.2, -2, true),
            new Feather(1, 0.25, 8.0, 4.4, 2, true), new Feather(1, 0.6, 8.5, 4.4, 6, true), new Feather(1, 0.95, 8.5, 4.2, 12, true),
            new Feather(2, 0.4, 8.0, 4.0, 25, true), new Feather(2, 0.85, 7.0, 3.6, 40, true),
            // 칼깃 (긴 아랫줄)
            new Feather(0, 0.35, 11.0, 4.0, -8, false), new Feather(0, 0.85, 12.5, 4.0, -4, false),
            new Feather(1, 0.12, 14.0, 4.2, 0, false), new Feather(1, 0.42, 15.0, 4.2, 4, false),
            new Feather(1, 0.72, 15.5, 4.2, 9, false), new Feather(1, 1.0, 16.0, 4.0, 15, false),
            new Feather(2, 0.3, 16.5, 3.8, 24, false), new Feather(2, 0.6, 16.5, 3.6, 34, false),
            new Feather(2, 0.9, 15.0, 3.4, 46, false), new Feather(2, 1.0, 12.5, 3.0, 60, false),
    };

    // 각진 칼날형 깃판 윤곽 (u = 길이 비율, v = 폭 비율)
    private static final double[][] BLADE = {{0, -0.32}, {0, 0.62}, {0.8, 0.68}, {1.0, 0.18}, {0.9, -0.36}};

    private static double[] blend(Pose p) {
        double[] a = STAND.clone();
        mix(a, WALK, p.ground * p.walk);
        mix(a, GLIDE, p.glide);
        mix(a, BOOST, p.boost);
        mix(a, DIVE, p.dive);
        mix(a, HOVER, p.hover);
        mix(a, GUARD, p.guard);
        return a;
    }

    private static void mix(double[] a, double[] b, double w) {
        if (w <= 0) return;
        for (int i = 0; i < a.length; i++) a[i] += (b[i] - a[i]) * Math.min(1, w);
    }

    /** 관절 계산 결과: 마디 시작점과 기준틀 */
    private static final class Frame {
        V3 p, s, f, n;
        Frame(V3 p, V3 s, V3 f, V3 n) { this.p = p; this.s = s; this.f = f; this.n = n; }
    }

    private static Frame joint(Frame in, double len, double kN, double kF) {
        V3 end = in.p.add(in.s.mul(len));
        // 평면 안 접기 (S→F)
        V3 s1 = V3.rot(in.s, in.f, kN), f1 = V3.rot(in.f, in.s, -kN);
        // 앞으로 감기 (S→-N)
        V3 s2 = V3.rot(s1, in.n, -kF), n2 = V3.rot(in.n, s1, kF);
        return new Frame(end, s2, f1, n2);
    }

    public static V3 root(int side) {
        return V3.of(side * 3.4, -0.6, 4.4);
    }

    /** 한쪽 날개 (side = +1 오른쪽 모델 x+, -1 반대). */
    public static void wing(Sink sk, int side, Pose p) {
        if (p.open < 0.02) return;
        double[] tgt = blend(p);
        double o = p.open;
        double armT = smooth(o / 0.42);            // 1단계: 뼈대가 포드에서 솟아 바깥으로
        double unf = smooth((o - 0.22) / 0.46);    // 2단계: 팔꿈치·손목 펴짐
        double[] a = new double[9];
        for (int i = 0; i < 9; i++) a[i] = STOW[i] + (tgt[i] - STOW[i]) * (i <= 2 ? armT : (i == 8 ? smooth((o - 0.3) / 0.45) : unf));
        double ext = a[8];
        // 선회: 안쪽 날개는 내리고 접고, 바깥 날개는 올리고 편다
        double flying = Math.max(p.glide, Math.max(p.boost, p.hover));
        double b = p.bank * side * flying * armT;
        a[0] += -b * 12;
        a[3] += Math.max(0, b) * 16;
        a[1] += b * 4;
        // 호버링 날갯짓
        a[0] += Math.sin(p.flap) * 9 * p.hover * armT;
        a[2] += Math.cos(p.flap) * 6 * p.hover * armT;
        // 속도가 붙을수록 뒤로 젖힘
        a[0] -= p.speed * 10 * p.glide;

        double rad = Math.PI / 180;
        V3 S0 = V3.of(side, 0, 0), F0 = V3.Y, N0 = V3.Z;
        V3 S1 = V3.rot(S0, F0.mul(-1), a[0] * rad), F1 = V3.rot(F0, S0, a[0] * rad);
        V3 S2 = V3.rot(S1, N0, a[1] * rad), N1 = V3.rot(N0, S1, -a[1] * rad);
        V3 F2 = V3.rot(F1, N1, a[2] * rad), N2 = V3.rot(N1, F1, -a[2] * rad);
        // 뼈대도 망원식: 접힐 때 짧아져 포드 안에 들어간다
        double tele = 0.5 + 0.5 * unf;
        double[] lens = {LA * tele, LB * tele, LC * tele};
        Frame fa = new Frame(root(side), S2, F2, N2);
        Frame fb = joint(fa, lens[0], a[3] * rad, a[4] * rad);
        Frame fc = joint(fb, lens[1], a[5] * rad, a[6] * rad);
        Frame tip = joint(fc, lens[2], 0, 0);
        Frame[] segs = {fa, fb, fc};

        // ── 깃판 ──
        double fanMode = a[7];
        for (int i = 0; i < FEATHERS.length; i++) {
            Feather ft = FEATHERS[i];
            int order = ft.covert ? i : i - 7;
            double dep = backOut((o - 0.46 - 0.028 * order) / 0.34);
            double fan = Math.max(0, Math.min(1.1, dep)) * fanMode;
            Frame sg = segs[ft.seg];
            V3 at = sg.p.add(sg.s.mul(lens[ft.seg] * ft.t));
            double ang = (88 + (ft.ang - 88) * fan) * rad;
            // 깃 하나하나의 미세한 떨림 (속도에 비례)
            double tw = Math.sin(p.time * 0.9 + i * 1.7) * 2.2 * p.speed * rad;
            V3 F = V3.rot(sg.f, sg.n, tw);
            V3 D = V3.rot(F, sg.s, ang).norm();                  // 깃 방향
            V3 W = V3.rot(sg.s, F, -ang).norm();                 // 폭 방향 (날개 끝 쪽)
            V3 N = D.cross(W).norm();
            if (N.dot(sg.n) < 0) N = N.mul(-1);
            // 비늘처럼 겹치게: 깃마다 긴 축을 중심으로 살짝 비틀어(바깥 가장자리가 등 쪽으로) 서로 같은 면에 놓이지 않게
            double shingle = (ft.covert ? 7 : 11) * rad;
            V3 Ws = V3.rot(W, N, shingle), Ns = V3.rot(N, W, -shingle);
            double L = ft.len * ext, w = ft.w * (0.55 + 0.45 * ext);
            double lift = ft.covert ? 1.0 + 0.12 * order : 0.1 + 0.3 * order;
            V3 org = at.add(sg.n.mul(lift)).add(D.mul(ft.covert ? 0.4 : 0.9));
            int col = (i % 2 == 0) ? WHITE : 0xFFE4E7EE;
            plate(sk, org, D.mul(L), Ws.mul(w), Ns, BLADE, ft.covert ? 0.5 : 0.6, 1, -0.36, 0.68, FEATHER, FEATHER_EDGE, SOLID, col);
            if (!ft.covert && !p.lod) {
                // 가운데 보강 골 (기계 깃 느낌)
                V3 r0 = org.add(D.mul(L * 0.06)).add(Ws.mul(w * 0.1)).add(Ns.mul(0.45));
                V3 r1 = org.add(D.mul(L * 0.72)).add(Ws.mul(w * 0.16)).add(Ns.mul(0.45));
                bar(sk, r0, r1, Ws, 0.65, 0.4, SPAR, SPAR);
            }
        }

        // ── 뼈대 (앞전) ──
        double[][] cs = {{1.9, 2.5}, {1.6, 2.1}, {1.2, 1.6}};
        for (int k = 0; k < 3; k++) {
            Frame f = segs[k];
            V3 end = k < 2 ? segs[k + 1].p : tip.p;
            V3 off = f.f.mul(0.25);
            box(sk, f.p.add(end).mul(0.5).add(off), f.s, f.f, f.n, lens[k] / 2 + 0.3, cs[k][1] / 2, cs[k][0] / 2, SPAR, SPAR, SOLID, WHITE);
            // 윗면 장갑판 (조금 넓게)
            box(sk, f.p.add(end).mul(0.5).add(f.f.mul(-cs[k][1] / 2 - 0.1)).add(f.n.mul(0.15)), f.s, f.f, f.n,
                    lens[k] / 2 - 0.4, 0.3, cs[k][0] / 2 + 0.25, PACK_EDGE, PACK_EDGE, SOLID, WHITE);
            // 앞전 붉은 줄
            if (!p.lod) box(sk, f.p.add(end).mul(0.5).add(f.f.mul(-cs[k][1] / 2 - 0.45)).add(f.n.mul(0.15)), f.s, f.f, f.n,
                    lens[k] / 2 - 0.9, 0.12, cs[k][0] / 2 - 0.2, RED_PAINT, RED_PAINT, SOLID, WHITE);
        }
        // 관절 원통
        disc(sk, fa.p, fa.n, 1.55, 2.6, 10, JOINT, SOLID, WHITE);
        disc(sk, fb.p, fb.n, 1.25, 2.2, 10, JOINT, SOLID, WHITE);
        disc(sk, fc.p, fc.n, 1.0, 1.8, 8, JOINT, SOLID, WHITE);
        // 첫 마디 유압 실린더 (등 쪽으로 붙은 가는 관)
        V3 pa = fa.p.add(fa.s.mul(1.2)).add(fa.n.mul(1.35)), pb = fb.p.sub(fa.s.mul(1.0)).add(fa.n.mul(1.35));
        if (!p.lod) {
            tube(sk, pa, pa.lerp(pb, 0.55), fa.f, 0.42, 0.42, 6, JOINT, true, SOLID, WHITE);
            tube(sk, pa.lerp(pb, 0.5), pb, fa.f, 0.28, 0.28, 6, SPAR, true, SOLID, WHITE);
        }
        // 날개 끝 붉은 표시등
        box(sk, tip.p.add(tip.s.mul(0.2)), tip.s, tip.f, tip.n, 0.4, 0.5, 0.5, RED_LIGHT, RED_LIGHT, GLOW, WHITE);
    }

    /** 등 팩 + 하네스. straps=false 면 팩만 (아이템 아이콘 등) */
    public static void pack(Sink s, Pose p, boolean straps) {
        for (int side = -1; side <= 1; side += 2) {
            double in = side * 0.55, out = side * 4.5;
            // 포드: 윗면이 바깥으로 비스듬히, 등판이 아래로 좁아짐
            V3[] pod = {
                    V3.of(in, -2.4, 2.25), V3.of(out, -0.9, 2.25), V3.of(out, -0.9, 5.7), V3.of(in, -2.4, 6.1),
                    V3.of(in, 10.6, 2.25), V3.of(out, 10.1, 2.25), V3.of(out, 10.1, 5.0), V3.of(in, 10.6, 5.4)};
            hexa(s, pod, PACK, PACK_EDGE, SOLID, WHITE);
            // 등판 덧판 (한 겹 솟은 장갑)
            V3[] plate = {
                    V3.of(side * 0.95, -1.2, 6.0), V3.of(side * 3.9, 0.0, 5.65), V3.of(side * 3.9, 0.0, 5.95), V3.of(side * 0.95, -1.2, 6.45),
                    V3.of(side * 0.95, 4.6, 5.85), V3.of(side * 3.9, 4.6, 5.45), V3.of(side * 3.9, 4.6, 5.75), V3.of(side * 0.95, 4.6, 6.25)};
            hexa(s, plate, PACK_EDGE, PACK_EDGE, SOLID, WHITE);
            // 아래 등판의 붉은 표시등 (안쪽 모서리) — 영상의 빨간 불빛 두 줄
            V3 bn = V3.of(0, -0.35, 4).norm();
            V3 lc = V3.of(side * 1.75, 6.0, 5.62);
            box(s, lc, V3.X, V3.of(0, 1, -0.1).norm(), bn, 0.95, 0.3, 0.18, RED_LIGHT, RED_LIGHT, GLOW, WHITE);
            box(s, lc.add(0, 1.05, -0.1), V3.X, V3.of(0, 1, -0.1).norm(), bn, 0.55, 0.22, 0.16, RED_LIGHT, RED_LIGHT, GLOW, WHITE);
            // 바깥 옆면 환기구 (어두운 홈 4줄)
            for (int k = 0; k < 4; k++) {
                double y = 2.0 + k * 1.3;
                box(s, V3.of(out + side * 0.08, y, 3.9), V3.Y, V3.Z, V3.X, 0.28, 1.2, 0.1, PACK_DARK, PACK_DARK, SOLID, WHITE);
            }
            // 어깨 관절 하우징 (포드 위 바깥 모서리)
            disc(s, root(side).add(0, 0, -0.3), V3.Z, 1.9, 2.0, 10, PACK_EDGE, SOLID, WHITE);
            // 분사구: 포드 밑, 아래·뒤로 기울어짐
            V3 nz = nozzle(side), nd = nozzleDir();
            tube(s, nz.sub(nd.mul(1.4)), nz, V3.X, 1.25, 1.05, 10, JOINT, false, SOLID, WHITE);
            disc(s, nz.sub(nd.mul(0.2)), nd, 0.85, 0.3, 10, NOZZLE, SOLID, WHITE);
        }
        // 가운데 척추 (포드 사이 홈)
        aabb(s, -0.4, -1.6, 2.3, 0.4, 10.4, 5.3, PACK_DARK, PACK_EDGE);
        box(s, V3.of(0, 6.6, 5.35), V3.X, V3.Y, V3.Z, 0.45, 0.35, 0.12, RED_LIGHT, RED_LIGHT, GLOW, WHITE);
        if (!straps) return;
        // ── 하네스 ──
        for (int side = -1; side <= 1; side += 2) {
            double x = side * 2.4;
            // 어깨 넘어가는 끈 (등 → 어깨 위 → 가슴)
            Geo.bar(s, V3.of(x, 0.6, 2.25), V3.of(x, -0.25, 1.2), V3.X, 1.7, 0.35, STRAP, STRAP);
            Geo.bar(s, V3.of(x, -0.25, 1.25), V3.of(x, -0.25, -1.3), V3.X, 1.7, 0.35, STRAP, STRAP);
            Geo.bar(s, V3.of(x, -0.25, -1.3), V3.of(x * 0.92, 2.2, -2.2), V3.X, 1.7, 0.35, STRAP, STRAP);
            Geo.bar(s, V3.of(x * 0.92, 2.2, -2.2), V3.of(x * 0.8, 10.4, -2.2), V3.X, 1.6, 0.35, STRAP, STRAP);
            // 가슴 장갑판
            V3[] chest = {
                    V3.of(side * 0.7, 0.8, -2.45), V3.of(side * 3.7, 0.4, -2.45), V3.of(side * 3.7, 0.4, -2.85), V3.of(side * 0.7, 0.8, -2.95),
                    V3.of(side * 0.7, 4.3, -2.45), V3.of(side * 3.5, 3.9, -2.45), V3.of(side * 3.5, 3.9, -2.8), V3.of(side * 0.7, 4.3, -2.9)};
            hexa(s, chest, PACK, PACK_EDGE, SOLID, WHITE);
            // 겨드랑이 끈 (팩 옆 → 가슴)
            Geo.bar(s, V3.of(side * 4.15, 6.2, 2.3), V3.of(side * 4.15, 6.2, -2.2), V3.Y, 1.4, 0.3, STRAP, STRAP);
        }
        // 가슴 가로 끈 + 버클
        aabb(s, -2.3, 5.4, -2.45, 2.3, 6.6, -2.15, STRAP, STRAP);
        aabb(s, -0.8, 5.1, -2.75, 0.8, 6.9, -2.3, BUCKLE, BUCKLE);
        // 허리띠
        aabb(s, -4.3, 10.4, -2.35, 4.3, 12.0, -2.05, STRAP, STRAP);
        aabb(s, -4.3, 10.4, 2.05, 4.3, 12.0, 2.35, STRAP, STRAP);
        aabb(s, -4.35, 10.4, -2.3, -4.05, 12.0, 2.3, STRAP, STRAP);
        aabb(s, 4.05, 10.4, -2.3, 4.35, 12.0, 2.3, STRAP, STRAP);
        aabb(s, -1.0, 10.2, -2.65, 1.0, 12.2, -2.25, BUCKLE, BUCKLE);
    }

    public static V3 nozzle(int side) {
        return V3.of(side * 2.5, 11.4, 4.2);
    }

    public static V3 nozzleDir() {
        return V3.of(0, 1, 0.25).norm();
    }

    /** 분사 불꽃 (가산). thrust 0~1 */
    public static void flames(Sink s, Pose p) {
        double th = p.thrust;
        if (th < 0.02) return;
        for (int side = -1; side <= 1; side += 2) {
            double fl = 0.85 + 0.15 * Math.sin(p.time * 2.7 + side * 1.3) + 0.08 * Math.sin(p.time * 7.1 + side);
            V3 nz = nozzle(side).add(nozzleDir().mul(0.1)), d = nozzleDir();
            cone(s, nz, d.mul((3 + 11 * th) * fl), 1.05, 10, argb(0.55 * th, 1.0, 0.45, 0.12), argb(0, 1.0, 0.2, 0.05));
            cone(s, nz, d.mul((2 + 6 * th) * fl), 0.7, 8, argb(0.85 * th, 1.0, 0.85, 0.55), argb(0, 1.0, 0.5, 0.2));
            cone(s, nz, d.mul((1 + 3 * th) * fl), 0.42, 8, argb(0.9 * th, 0.75, 0.85, 1.0), argb(0.0, 0.6, 0.7, 1.0));
        }
    }

    public static void all(Sink s, Pose p, boolean straps) {
        pack(s, p, straps);
        wing(s, 1, p);
        wing(s, -1, p);
    }
}
