package net.orbitbands;

/** 밸런스 수치는 전부 여기서 바꾼다. 시간 단위는 틱(20틱 = 1초), 거리는 블록. */
public final class BandsConfig {
    private BandsConfig() {}

    public static final int RING_COUNT = 10;

    // ── 사출 (좌클릭, 꾹 누르면 연사) ──
    public static final int FIRE_INTERVAL = 4;             // 연사 간격
    public static final double RING_SPEED = 1.7;
    public static final double RING_SPEED_AZURE = 1.95;    // 푸른빛은 조금 더 빠르다
    public static final float RING_DAMAGE = 6.0f;
    public static final int RING_CHAIN = 2;                // 첫 타격 뒤 연쇄 수
    public static final double RING_CHAIN_RADIUS = 8.0;
    public static final float RING_CHAIN_FALLOFF = 0.85f;
    public static final double RING_CURVE = 0.32;          // 엇갈리는 곡선 궤적의 폭 (속도 대비)
    public static final int RING_MAX_OUT = 22;             // 이 시간이 지나면 귀환
    public static final double RING_MAX_RANGE = 34.0;
    public static final int EMBER_FIRE_SECONDS = 2;        // 금빛: 불
    public static final int AZURE_SLOW_TICKS = 25;         // 푸른빛: 둔화 + 넉백
    public static final double AZURE_KNOCKBACK = 0.55;

    // ── 귀환 ──
    public static final double RETURN_SPEED = 1.6;
    public static final double RETURN_MAX_SPEED = 2.6;
    public static final double RETURN_STEER = 0.35;
    public static final double RETURN_DIRECT_DISTANCE = 6.0;
    public static final int RETURN_DIRECT_AFTER = 24;
    public static final double CATCH_DISTANCE = 1.3;
    public static final int RETURN_TIMEOUT = 140;

    // ── 채찍 & 그래플 (V) ──
    public static final int WHIP_RINGS = 5;                // 채찍으로 묶이는 고리 수
    public static final double WHIP_RANGE = 22.0;
    public static final float WHIP_EXTEND_PER_TICK = 0.25f; // 4틱에 다 뻗음
    public static final float WHIP_RETRACT_PER_TICK = 0.3f;
    public static final float WHIP_DAMAGE = 7.0f;
    public static final double WHIP_PULL_ENTITY = 1.25;    // 맞은 적을 내 앞으로 끌어오는 세기
    public static final int WHIP_ENTITY_HOLD = 6;
    public static final double GRAPPLE_SPEED = 1.55;
    public static final double GRAPPLE_ARRIVE = 2.2;
    public static final int GRAPPLE_MAX_TICKS = 50;

    // ── 공중 발판 (공중에서 점프) ──
    public static final int AIR_STEPS = 3;
    public static final double AIR_STEP_UP = 0.62;
    public static final double AIR_STEP_FORWARD = 0.28;

    // ── 회전 방어 (우클릭 꾹) ──
    public static final double GUARD_REFLECT_RANGE = 3.5;
    public static final double GUARD_REFLECT_SPEEDUP = 1.15;
    public static final int GUARD_PULSE_INTERVAL = 10;
    public static final double GUARD_PULSE_RANGE = 2.8;
    public static final float GUARD_PULSE_DAMAGE = 4.0f;
    public static final double GUARD_PULSE_KNOCKBACK = 0.8;

    // ── 십환 일제 사격 (N, 또는 방어 중 좌클릭) ──
    public static final int VOLLEY_CHARGE_TICKS = 20;
    public static final int VOLLEY_COOLDOWN = 160;
    public static final double VOLLEY_SPEED = 2.3;
    public static final float VOLLEY_RING_DAMAGE = 8.0f;
    public static final double VOLLEY_FORMATION_RADIUS = 1.3;
    public static final double SHOCKWAVE_RANGE = 8.0;
    public static final double SHOCKWAVE_CONE_COS = 0.5;   // 120도 부채꼴
    public static final float SHOCKWAVE_DAMAGE = 10.0f;
    public static final double SHOCKWAVE_KNOCKBACK = 1.6;

    // ════════ 푸른빛 (뇌광) 전용 스킬 ════════
    // ── 번개 사슬 휩쓸기 (V) : 고리 다섯 개를 번개로 이어 앞쪽을 크게 휩쓴다 ──
    public static final double LASH_RANGE = 10.0;
    public static final float LASH_ARC_DEG = 150f;         // 휩쓰는 각도
    public static final int LASH_SWEEP_TICKS = 7;          // 휩쓰는 시간
    public static final int LASH_EXTEND_TICKS = 2;
    public static final int LASH_RETRACT_TICKS = 4;
    public static final float LASH_DAMAGE = 9.0f;
    public static final double LASH_KNOCKBACK = 1.0;
    public static final int LASH_SLOW_TICKS = 30;
    public static final double LASH_HIT_WIDTH = 0.9;       // 사슬 굵기 판정

    // ── 번개 돔 (우클릭 꾹) : 사방에서 막는 반구 방어막 ──
    public static final double DOME_RADIUS = 3.2;
    public static final int DOME_GROW_TICKS = 5;
    public static final double DOME_REFLECT_SPEEDUP = 1.1;
    public static final int DOME_PULSE_INTERVAL = 10;
    public static final float DOME_PULSE_DAMAGE = 4.0f;
    public static final double DOME_PUSH = 0.9;

    // ── 뇌격 강하 (N, 또는 방어 중 좌클릭) : 뛰어올랐다가 내리꽂아 번개 충격파 ──
    public static final double SLAM_LEAP_UP = 1.05;
    public static final double SLAM_LEAP_FORWARD = 0.55;
    public static final int SLAM_LEAP_TICKS = 8;           // 이만큼 오른 뒤 내리꽂음
    public static final double SLAM_DIVE_SPEED = 2.2;
    public static final int SLAM_MAX_DIVE_TICKS = 60;
    public static final double SLAM_RADIUS = 6.5;
    public static final float SLAM_DAMAGE = 13.0f;
    public static final double SLAM_KNOCKBACK = 1.4;
    public static final int SLAM_COOLDOWN = 140;

    // ── 고리 주먹 (좌클릭, 적이 코앞에 있을 때) : 고리를 주먹에 겹쳐 감아 날리는 강타 ──
    public static final double PUNCH_RANGE = 3.6;
    public static final float PUNCH_DAMAGE = 10.0f;
    public static final double PUNCH_KNOCKBACK = 2.2;
    public static final double PUNCH_LIFT = 0.45;
    public static final int PUNCH_INTERVAL = 8;

    /** 푸른빛 사출은 거의 곧게, 금빛은 크게 휘어 흐르듯 날아간다. */
    public static final double AZURE_CURVE_SCALE = 0.3;
}
