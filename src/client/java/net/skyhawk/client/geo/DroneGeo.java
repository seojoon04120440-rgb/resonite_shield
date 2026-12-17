package net.skyhawk.client.geo;

import static net.skyhawk.client.geo.Geo.*;
import static net.skyhawk.client.geo.WingGeo.*;

/**
 * 윙맨 드론 (px, 원점 = 몸 가운데, 앞 = +z, 위 = -y 가 아니라 +y — 렌더러가 그대로 쓴다).
 * 납작한 쐐기 몸통 + 뒤로 젖힌 두 날개 + 날개 속 덕트 팬 2개 + 앞 센서 눈(붉게 발광) + 꼬리 핀.
 */
public final class DroneGeo {
    private DroneGeo() {}

    public static final V3 EYE = V3.of(0, 0.1, 4.3);

    public static void drone(Sink s, double spin, double eye) {
        body(s);
        moving(s, spin, eye);
    }

    /** 움직이지 않는 부분 (한 번만 만들어 재사용) */
    public static void body(Sink s) {
        // 몸통: 코 → 가운데 → 꼬리 (위아래로 납작)
        V3[] front = {
                V3.of(-0.8, 0.7, 4.2), V3.of(0.8, 0.7, 4.2), V3.of(0.8, -0.5, 4.2), V3.of(-0.8, -0.5, 4.2),
                V3.of(-1.6, 1.1, 0.5), V3.of(1.6, 1.1, 0.5), V3.of(1.6, -0.9, 0.5), V3.of(-1.6, -0.9, 0.5)};
        hexa(s, front, PACK, PACK_EDGE, SOLID, WHITE);
        V3[] rear = {
                V3.of(-1.6, 1.1, 0.5), V3.of(1.6, 1.1, 0.5), V3.of(1.6, -0.9, 0.5), V3.of(-1.6, -0.9, 0.5),
                V3.of(-0.7, 0.6, -3.6), V3.of(0.7, 0.6, -3.6), V3.of(0.7, -0.4, -3.6), V3.of(-0.7, -0.4, -3.6)};
        hexa(s, rear, PACK, PACK_EDGE, SOLID, WHITE);
        // 등 덮개 + 붉은 줄
        aabb(s, -0.9, 1.05, -2.0, 0.9, 1.45, 2.6, PACK_EDGE, PACK_EDGE);
        aabb(s, -0.25, 1.45, -1.6, 0.25, 1.6, 2.2, RED_PAINT, RED_PAINT);
        for (int side = -1; side <= 1; side += 2) {
            // 뒤로 젖힌 날개 (약간 위로 꺾임)
            V3[] w = {
                    V3.of(side * 1.4, 0.25, 1.6), V3.of(side * 6.2, 0.9, -1.2), V3.of(side * 6.2, 0.9, -2.6), V3.of(side * 1.4, 0.25, -1.9),
                    V3.of(side * 1.4, -0.2, 1.6), V3.of(side * 6.2, 0.55, -1.2), V3.of(side * 6.2, 0.55, -2.6), V3.of(side * 1.4, -0.2, -1.9)};
            hexa(s, w, FEATHER, PACK_EDGE, SOLID, WHITE);
            // 날개 끝 붉은 칠
            aabb(s, side * 5.6 - 0.35, 0.5, -2.7, side * 5.6 + 0.35, 1.0, -1.1, RED_PAINT, RED_PAINT);
            // 덕트 팬: 고리 + 돌아가는 날 3장
            V3 c = V3.of(side * 3.6, 0.55, -0.4);
            tube(s, c.add(0, -0.45, 0), c.add(0, 0.45, 0), V3.X, 1.45, 1.45, 12, JOINT, false, SOLID, WHITE);
            tube(s, c.add(0, -0.45, 0), c.add(0, 0.45, 0), V3.X, 1.2, 1.2, 12, PACK_DARK, false, SOLID, WHITE);
            disc(s, c, V3.Y, 0.3, 0.5, 6, SPAR, SOLID, WHITE);
            // 꼬리 핀 (바깥으로 기울어짐)
            V3[] fin = {
                    V3.of(side * 0.5, 0.6, -2.2), V3.of(side * 1.3, 2.4, -3.6), V3.of(side * 1.3, 2.4, -4.3), V3.of(side * 0.5, 0.6, -3.6),
                    V3.of(side * 0.7, 0.6, -2.2), V3.of(side * 1.5, 2.4, -3.6), V3.of(side * 1.5, 2.4, -4.3), V3.of(side * 0.7, 0.6, -3.6)};
            hexa(s, fin, PACK_EDGE, PACK_EDGE, SOLID, WHITE);
        }
        // 센서 눈 (발광) + 테
        disc(s, EYE.add(0, 0, -0.05), V3.Z, 0.65, 0.3, 10, JOINT, SOLID, WHITE);
        // 꼬리 표시등
        aabb(s, -0.35, 0.0, -3.7, 0.35, 0.3, -3.55, RED_LIGHT, RED_LIGHT);
    }

    /** 돌아가는 덕트 팬 날 + 깜빡이는 센서 눈 (매 프레임) */
    public static void moving(Sink s, double spin, double eye) {
        for (int side = -1; side <= 1; side += 2) {
            V3 c = V3.of(side * 3.6, 0.55, -0.4);
            for (int k = 0; k < 3; k++) {
                double a = spin * side + k * Math.PI * 2 / 3;
                V3 d = V3.of(Math.cos(a), 0, Math.sin(a));
                V3 t = V3.of(-Math.sin(a), 0.35, Math.cos(a)).norm();
                box(s, c.add(d.mul(0.62)), d, V3.Y, t, 0.58, 0.06, 0.3, SPAR, SPAR, SOLID, WHITE);
            }
        }
        int e = argb(1, 0.6 + 0.4 * eye, 0.1 + 0.2 * eye, 0.08);
        disc(s, EYE.add(0, 0, 0.12), V3.Z, 0.42, 0.12, 10, RED_LIGHT, GLOW, e);
    }
}
