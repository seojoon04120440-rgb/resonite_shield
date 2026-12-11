package net.resonite.shield;

/** 밸런스 수치는 전부 여기서 바꾼다. 시간 단위는 틱(20틱 = 1초), 거리는 블록. */
public final class ShieldConfig {
    private ShieldConfig() {}

    // ── 투척 ──
    public static final double THROW_SPEED = 1.9;          // 블록/틱
    public static final int THROW_COOLDOWN = 6;
    public static final int MAX_OUT_TICKS = 30;            // 이 시간이 지나면 귀환
    public static final double MAX_RANGE = 36.0;           // 시전자와 이 거리 이상 멀어지면 귀환
    public static final float HIT_DAMAGE = 11.0f;          // 첫 타격 (1.1.0: 9 → 11)
    public static final float CHAIN_FALLOFF = 0.9f;        // 연쇄 1회마다 피해 배율 (1.1.0: 0.85 → 0.9)
    public static final float RETURN_HIT_DAMAGE = 6.0f;    // 돌아오는 길에 스치는 적 (1.1.0: 4.5 → 6)
    public static final double HIT_KNOCKBACK = 0.55;

    // ── 도탄 & 연쇄 ──
    public static final int MAX_BLOCK_BOUNCES = 5;         // 블록 반사 최대 횟수
    public static final double BOUNCE_DAMPING = 0.92;      // 반사 후 속도 유지율
    public static final int MAX_CHAIN = 4;                 // 첫 타격 뒤 연쇄 타격 수
    public static final double CHAIN_RADIUS = 10.0;
    public static final double CHAIN_SPEED = 2.1;
    public static final double BOUNCE_SEEK_RADIUS = 12.0;  // 벽에 튕긴 뒤 앞쪽 적을 찾는 거리
    public static final double BOUNCE_SEEK_COS = 0.55;     // 약 57도 원뿔

    // ── 귀환 & 캐치 ──
    public static final double RETURN_SPEED = 1.5;
    public static final double RETURN_ACCEL = 0.09;
    public static final double RETURN_MAX_SPEED = 2.8;
    public static final double RETURN_STEER = 0.38;        // 0~1, 클수록 직선으로 꺾여 돌아옴
    public static final double CATCH_DISTANCE = 1.7;
    public static final double RETURN_DIRECT_DISTANCE = 7.0; // 이 거리 안이면 곧장 날아옴 (맴돌기 방지)
    public static final int RETURN_DIRECT_AFTER = 30;        // 귀환이 1.5초 넘게 걸리면 곧장 날아옴
    public static final int RETURN_TIMEOUT = 160;          // 그래도 못 오면 강제 회수

    // ── 쉴드 배시 ──
    public static final float BASH_DAMAGE = 6.5f;          // 1.1.0: 5 → 6.5
    public static final double BASH_RANGE = 3.2;
    public static final double BASH_CONE_COS = 0.35;       // 약 70도
    public static final double BASH_KNOCKBACK = 1.35;
    public static final int BASH_STUN_TICKS = 16;          // 0.8초 경직
    public static final int BASH_COOLDOWN = 16;

    // ── 방어 ──
    public static final float FALL_DAMAGE_MULTIPLIER = 0.15f; // 방어 자세로 떨어지면 85% 경감
    public static final float LANDING_SHOCK_MIN_FALL = 5.0f;
    public static final double LANDING_SHOCK_RADIUS = 3.5;
    public static final double BLOCK_REPEL = 0.45;         // 막은 근접 공격자를 살짝 밀어냄
    public static final float LANDING_SHOCK_MAX_DAMAGE = 14.0f; // 1.1.0: 12 → 14

    // ── 조준 보조 (방어 자세에서 표시) ──
    public static final double AIM_SCAN_RANGE = 40.0;      // 이 안의 생물만 계산
    public static final int AIM_YAW_STEPS = 6;             // 좌우 ±6칸
    public static final float AIM_YAW_STEP_DEG = 6f;       // → ±36도
    public static final int AIM_PITCH_STEPS = 3;           // 위아래 ±3칸
    public static final float AIM_PITCH_STEP_DEG = 5f;     // → ±15도
    public static final int AIM_INTERVAL_TICKS = 3;        // 최적 지점 다시 찾는 간격
}
