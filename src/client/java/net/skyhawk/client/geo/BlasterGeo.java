package net.skyhawk.client.geo;

import static net.skyhawk.client.geo.Geo.*;
import static net.skyhawk.client.geo.WingGeo.*;

/**
 * 쌍연사 마이크로 블래스터 한 정 (아이템 좌표 px 0~16, 손 = 가운데 근처).
 * 총구는 -z, 위는 +y. 실제 기관단총 비율: 긴 윗몸통(슬라이드) + 짧은 아래 프레임 + 뒤로 기운 손잡이 + 손잡이 속 탄창,
 * 통풍 구멍 난 앞 덮개, 짧은 총열과 붉은 총구 고리, 위 레일·가늠자, 옆면 붉은 에너지 셀 창, 짧은 개머리 혹.
 */
public final class BlasterGeo {
    private BlasterGeo() {}

    public static final V3 MUZZLE = V3.of(8, 9.45, 0.3);
    /** 손잡이 가운데 (쥐는 점: 조준 자세 회전축) */
    public static final V3 GRIP = V3.of(8, 6.6, 9.6);

    public static void gun(Sink s, double heat) {
        // 윗몸통 (슬라이드)
        aabb(s, 7.1, 8.6, 3.0, 8.9, 10.4, 11.2, PACK_EDGE, PACK_EDGE);
        // 슬라이드 뒤쪽 홈 (잡는 톱니)
        for (int k = 0; k < 4; k++) {
            double z = 9.4 + k * 0.42;
            aabb(s, 6.98, 9.0, z, 7.12, 10.1, z + 0.18, PACK_DARK, PACK_DARK);
            aabb(s, 8.88, 9.0, z, 9.02, 10.1, z + 0.18, PACK_DARK, PACK_DARK);
        }
        // 아래 프레임
        aabb(s, 7.2, 7.7, 4.2, 8.8, 8.6, 10.8, GUN, GUN);
        // 손잡이 (뒤로 12도) + 손잡이 속 탄창 바닥
        V3 gy = V3.of(0, 1, 0.21).norm(), gz = V3.of(0, -0.21, 1).norm();
        box(s, V3.of(8, 5.9, 9.75), V3.X, gy, gz, 0.72, 1.95, 0.85, GUN, GUN, SOLID, WHITE);
        box(s, V3.of(8, 3.75, 10.2), V3.X, gy, gz, 0.6, 0.35, 0.78, PACK, PACK_EDGE, SOLID, WHITE);
        // 방아쇠울 + 방아쇠
        aabb(s, 7.75, 6.75, 7.0, 8.25, 7.0, 8.7, PACK_EDGE, PACK_EDGE);
        aabb(s, 7.75, 7.0, 7.0, 8.25, 7.7, 7.25, PACK_EDGE, PACK_EDGE);
        aabb(s, 7.88, 7.05, 8.0, 8.12, 7.7, 8.25, SPAR, SPAR);
        // 앞 덮개 + 위쪽 통풍 구멍
        aabb(s, 7.25, 8.7, 1.2, 8.75, 10.2, 3.0, PACK, PACK_EDGE);
        for (int k = 0; k < 3; k++) {
            double z = 1.45 + k * 0.5;
            aabb(s, 7.55, 10.15, z, 8.45, 10.28, z + 0.25, PACK_DARK, PACK_DARK);
        }
        // 총열 + 붉은 총구 고리
        tube(s, V3.of(8, 9.45, 1.25), V3.of(8, 9.45, 0.45), V3.Y, 0.45, 0.42, 8, SPAR, true, SOLID, WHITE);
        disc(s, V3.of(8, 9.45, 0.4), V3.Z, 0.55, 0.16, 8, RED_LIGHT, GLOW, WHITE);
        // 위 레일 + 가늠자·가늠쇠
        aabb(s, 7.6, 10.4, 4.0, 8.4, 10.62, 10.2, GUN, GUN);
        aabb(s, 7.55, 10.62, 9.6, 8.45, 11.05, 10.0, GUN, GUN);
        aabb(s, 7.85, 10.2, 1.6, 8.15, 10.75, 1.9, GUN, GUN);
        // 옆면 붉은 줄 + 에너지 셀 창 (열이 오르면 밝아짐)
        aabb(s, 7.04, 9.95, 3.3, 7.1, 10.15, 8.9, RED_PAINT, RED_PAINT);
        aabb(s, 8.9, 9.95, 3.3, 8.96, 10.15, 8.9, RED_PAINT, RED_PAINT);
        int cell = argb(1, 0.45 + 0.55 * heat, 0.22 * (1 - heat) + 0.12, 0.12);
        box(s, V3.of(8, 9.2, 6.2), V3.X, V3.Y, V3.Z, 0.93, 0.32, 1.05, RED_LIGHT, RED_LIGHT, GLOW, cell);
        // 개머리 혹
        aabb(s, 7.4, 8.8, 11.2, 8.6, 10.0, 11.8, GUN, GUN);
    }

    /** 총구 섬광 (가산): 앞으로 뻗는 원뿔 + 십자 갈래 */
    public static void flash(Sink s, double k, double spin) {
        if (k < 0.05) return;
        V3 c = MUZZLE;
        int core = argb(0.95 * k, 1.0, 0.95, 0.75), rim = argb(0, 1.0, 0.55, 0.15);
        cone(s, c, V3.of(0, 0, -(3.5 + 2.5 * k)), 1.1 * k, 8, argb(0.8 * k, 1.0, 0.75, 0.35), rim);
        for (int i = 0; i < 4; i++) {
            double a = spin + i * Math.PI / 2;
            V3 d = V3.of(Math.cos(a), Math.sin(a), -0.35).norm().mul(2.0 * k);
            cone(s, c, d, 0.4 * k, 4, core, rim);
        }
    }
}
