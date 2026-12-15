package net.tempestmaul;

/** 폭풍추 밸런스 수치. 시간은 틱(20틱 = 1초), 거리는 블록. 경험치·연료·과열 같은 제약은 없다. */
public final class MaulConfig {
    private MaulConfig() {}

    // ── 근접 (좌클릭) ──
    public static final double ATTACK_DAMAGE_BONUS = 12.0;   // 맨손 1 + 12 = 13
    public static final double ATTACK_SPEED = -3.0;          // 묵직하게 (초당 1회)
    public static final float HEAVY_THRESHOLD = 0.9f;        // 공격 게이지가 이만큼 차 있으면 "강타"
    public static final float HEAVY_BOLT_DAMAGE = 6.0f;      // 강타에 떨어지는 벼락
    public static final double HEAVY_SHOCK_RADIUS = 3.5;
    public static final float HEAVY_SHOCK_DAMAGE = 5.0f;
    public static final double HEAVY_KNOCKBACK = 1.5;
    public static final int HEAVY_CHAIN_HOPS = 2;

    // ── 투척 (우클릭 꾹 → 놓기) / 귀환 (날아가 있을 때 우클릭) ──
    public static final int THROW_FULL_CHARGE = 10;          // 이만큼 당기면 최대 속도
    public static final double THROW_SPEED_MIN = 1.6;
    public static final double THROW_SPEED_MAX = 2.7;
    public static final double THROW_GRAVITY = 0.012;
    public static final int THROW_MAX_TICKS = 40;            // 이 시간 동안 아무것도 못 맞히면 귀환
    public static final float THROW_DAMAGE = 14.0f;
    public static final double THROW_KNOCKBACK = 2.0;
    public static final float THROW_BOLT_DAMAGE = 6.0f;
    public static final int THROW_CHAIN_HOPS = 3;
    public static final double RETURN_SPEED = 1.7;
    public static final double RETURN_MAX_SPEED = 3.4;
    public static final float RETURN_DAMAGE = 8.0f;
    public static final double RETURN_KNOCKBACK = 1.1;
    public static final double CATCH_DISTANCE = 1.6;
    public static final int RETURN_TIMEOUT = 200;
    public static final float PLANT_IMPACT_DAMAGE = 6.0f;    // 땅에 꽂힐 때 주변 충격
    public static final double PLANT_IMPACT_RADIUS = 2.5;
    public static final double PLANT_REPEL_RADIUS = 1.8;     // 박힌 망치에 다가오는 남을 밀어냄
    public static final double PLANT_REPEL = 0.7;

    // ── 벼락 소환 (Y) & 연쇄 번개 ──
    public static final double THUNDER_RANGE = 48.0;
    public static final int THUNDER_COOLDOWN = 50;
    public static final float BOLT_DAMAGE = 12.0f;
    public static final double BOLT_RADIUS = 2.6;
    public static final double BOLT_KNOCKBACK = 0.9;
    public static final int CHAIN_HOPS = 4;
    public static final double CHAIN_RADIUS = 7.5;
    public static final float CHAIN_DAMAGE = 8.0f;
    public static final float CHAIN_FALLOFF = 0.8f;

    // ── 망치 끌기 비행 (공중에서 점프를 새로 눌러 시작, 누르고 있는 동안 비행) ──
    public static final double FLY_SPEED = 1.25;
    public static final double FLY_RESPONSE = 0.3;           // 방향 전환 반응 (0~1)
    public static final double FLY_START_BOOST = 0.75;
    public static final int FLY_SOUND_INTERVAL = 12;
    public static final int FLY_MAX_TICKS = 100;             // 한 번 뜬 동안(착지 전까지) 날 수 있는 총 시간 = 5초. 땅에 닿으면 다시 참

    // ── 공중 슬램 (B, 또는 비행 중 웅크리기) ──
    public static final double SLAM_DIVE_SPEED = 2.6;
    public static final int SLAM_MAX_TICKS = 80;
    public static final double SLAM_RADIUS = 7.0;
    public static final float SLAM_DAMAGE = 16.0f;
    public static final double SLAM_KNOCKBACK = 1.8;
    public static final int SLAM_BOLTS = 5;
    public static final int SLAM_COOLDOWN = 30;

    // ── 주인 각인 ──
    public static final double UNWORTHY_PUSH = 1.3;
    public static final int UNWORTHY_SLOW_TICKS = 60;
}
