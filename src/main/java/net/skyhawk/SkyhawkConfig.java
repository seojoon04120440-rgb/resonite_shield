package net.skyhawk;

/** 스카이호크 수치 모음 (b/t = 블록/틱). */
public final class SkyhawkConfig {
    private SkyhawkConfig() {}

    // ── 비행 (클라이언트 물리) ──
    public static final double GRAVITY_GLIDE = 0.055;
    public static final double CRUISE_ACCEL = 0.038, CRUISE_MAX = 1.1;
    public static final double BOOST_ACCEL = 0.09, BOOST_TARGET = 2.3, BOOST_PULL = 0.08;
    public static final double STRAFE_ACCEL = 0.035, STRAFE_MAX = 0.6; // A/D 옆 이동
    public static final double HOVER_SPEED = 0.34, HOVER_RESPONSE = 0.18;
    public static final double DIVE_GRAVITY = 0.11, DIVE_MAX = 3.4;
    public static final double MAX_SPEED = 3.4;
    public static final double HOP_VELOCITY = 0.95;       // 땅에서 날개 편 채 점프 = 제트 도약
    public static final double GUARD_FALL = 0.22;          // 가드 중 낙하 속도 상한 (낙하산처럼)

    // ── 다이브 슬램 ──
    public static final double SLAM_MIN_SPEED = 0.85;      // 이 속도 이상으로 땅에 꽂히면 충격파
    public static final double SLAM_RADIUS = 4.5;
    public static final float SLAM_DAMAGE_MIN = 6f, SLAM_DAMAGE_MAX = 16f;

    // ── 날개 가드 ──
    public static final float GUARD_MELEE_TAKEN = 0.25f;   // 정면 근접 피해 75% 감소
    public static final double GUARD_FRONT_DOT = 0.15;     // 정면 판정 (시선과 공격 방향 내적)

    // ── 쌍연사 블래스터 ──
    public static final int SHOT_INTERVAL = 2;             // 2틱마다 좌우 번갈아 = 초당 10발
    public static final float SHOT_DAMAGE = 3.0f, HEADSHOT = 1.5f;
    public static final double SHOT_RANGE = 48, SHOT_SPREAD = 0.01;
    public static final int HEAT_MAX = 60, HEAT_LOCK = 30, HEAT_COOL = 2;

    // ── 윙맨 드론 ──
    public static final double DRONE_SCAN = 18, DRONE_LEASH = 72;
    public static final int DRONE_FIRE_INTERVAL = 16;
    public static final float DRONE_DAMAGE = 3.5f;
    public static final int DRONE_MARK_TICKS = 80;
}
