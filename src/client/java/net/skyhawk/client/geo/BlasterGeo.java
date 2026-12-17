package net.skyhawk.client.geo;

import static net.skyhawk.client.geo.Geo.*;
import static net.skyhawk.client.geo.WingGeo.*;

/**
 * 쌍연사 마이크로 블래스터 한 정 (아이템 좌표 px 0~16, 가운데 8,8,8 = 손 위치).
 * 총구는 -z, 위는 +y. 짧은 몸통 + 손잡이 속 탄창 + 통풍 구멍 난 총열 덮개 + 붉은 에너지 셀.
 */
public final class BlasterGeo {
    private BlasterGeo() {}

    public static final V3 MUZZLE = V3.of(8, 9.15, 1.0);

    public static void gun(Sink s, double heat) {
        // 손잡이 (뒤로 15도 기울임) + 손잡이 속 탄창 끝
        V3 gy = V3.of(0, 1, 0.27).norm(), gz = V3.of(0, -0.27, 1).norm();
        box(s, V3.of(8, 5.6, 9.6), V3.X, gy, gz, 0.75, 2.4, 1.0, GUN, GUN, SOLID, WHITE);
        box(s, V3.of(8, 2.9, 10.35), V3.X, gy, gz, 0.65, 0.6, 0.9, PACK_EDGE, PACK_EDGE, SOLID, WHITE);
        // 방아쇠울
        aabb(s, 7.7, 6.6, 7.3, 8.3, 6.9, 9.0, PACK_EDGE, PACK_EDGE);
        aabb(s, 7.7, 6.9, 7.2, 8.3, 8.0, 7.5, PACK_EDGE, PACK_EDGE);
        aabb(s, 7.85, 7.2, 8.2, 8.15, 8.0, 8.45, SPAR, SPAR);
        // 몸통
        aabb(s, 7.0, 8.0, 4.2, 9.0, 10.1, 11.0, PACK, PACK_EDGE);
        // 위 슬라이드 + 가늠쇠
        aabb(s, 7.25, 10.1, 4.0, 8.75, 10.6, 10.6, PACK_EDGE, PACK_EDGE);
        aabb(s, 7.75, 10.6, 9.6, 8.25, 11.1, 10.4, GUN, GUN);
        aabb(s, 7.85, 10.6, 4.3, 8.15, 11.0, 4.7, GUN, GUN);
        // 총열 덮개 + 통풍 구멍
        aabb(s, 7.15, 8.2, 1.9, 8.85, 9.95, 4.3, PACK_EDGE, PACK_EDGE);
        for (int k = 0; k < 3; k++) {
            double z = 2.25 + k * 0.7;
            aabb(s, 6.95, 8.65, z, 7.2, 9.45, z + 0.35, PACK_DARK, PACK_DARK);
            aabb(s, 8.8, 8.65, z, 9.05, 9.45, z + 0.35, PACK_DARK, PACK_DARK);
        }
        // 총열 + 총구 (붉은 고리)
        tube(s, V3.of(8, 9.1, 2.0), V3.of(8, 9.1, 1.1), V3.Y, 0.55, 0.5, 8, SPAR, true, SOLID, WHITE);
        disc(s, V3.of(8, 9.1, 1.05), V3.Z, 0.62, 0.18, 8, RED_LIGHT, GLOW, WHITE);
        // 옆면 붉은 줄무늬 + 에너지 셀 (열이 오르면 밝아짐)
        aabb(s, 6.95, 9.3, 5.0, 7.05, 9.55, 10.4, RED_PAINT, RED_PAINT);
        aabb(s, 8.95, 9.3, 5.0, 9.05, 9.55, 10.4, RED_PAINT, RED_PAINT);
        int cell = argb(1, 0.45 + 0.55 * heat, 0.25 * (1 - heat) + 0.15, 0.15);
        box(s, V3.of(8, 8.75, 6.3), V3.X, V3.Y, V3.Z, 1.07, 0.45, 1.1, RED_LIGHT, RED_LIGHT, GLOW, cell);
        // 개머리 쪽 짧은 손잡이 고리
        aabb(s, 7.4, 8.4, 11.0, 8.6, 9.6, 11.6, GUN, GUN);
    }

    /** 총구 섬광 (가산): 십자 판 + 앞으로 뻗는 원뿔 */
    public static void flash(Sink s, double k, double spin) {
        if (k < 0.05) return;
        V3 c = MUZZLE;
        int core = argb(0.95 * k, 1.0, 0.95, 0.75), rim = argb(0, 1.0, 0.55, 0.15);
        cone(s, c, V3.of(0, 0, -(3.5 + 2.5 * k)), 1.2 * k, 8, argb(0.8 * k, 1.0, 0.75, 0.35), rim);
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            V3 d = V3.of(Math.cos(a), Math.sin(a), -0.35).norm().mul(2.2 * k);
            cone(s, c, d, 0.45 * k, 4, core, rim);
        }
    }
}
