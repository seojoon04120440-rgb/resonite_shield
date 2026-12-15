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
}
