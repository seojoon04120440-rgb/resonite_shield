package net.kraken;

/**
 * 크라켄 리그 수치. [0] = 기본, [1] = 강화.
 * 경험치·과열·고장 없음. 쓸어치기만 쿨다운이 있다.
 */
public final class KrakenConfig {
    private KrakenConfig() {}

    /** 촉수 마디 수. 길이는 목표에 맞춰 1.4 ~ MAX_LEN 사이에서 늘고 준다 */
    public static final int NODES = 26;
    public static final double[] MAX_LEN = {5.0, 6.5};

    public static final double[] STRIKE_RANGE = {5.5, 7.0};
    public static final float[] STRIKE_DAMAGE = {8f, 12f};
    public static final double[] STRIKE_KB = {1.5, 2.1};
    public static final int STRIKE_COOLDOWN = 5;
    /** 바닥·벽 내려찍기 범위 */
    public static final double SLAM_RADIUS = 2.4;

    public static final double[] GRAB_RANGE = {6.5, 8.0};
    public static final double[] HOLD_DIST = {3.2, 3.8};
    public static final float[] SQUEEZE = {2f, 3f};
    public static final int GRAB_MAX_TICKS = 300;
    /** 뽑아 들 수 있는 블록의 최대 경도 (흑요석 50, 철 블록 5) */
    public static final float GRAB_BLOCK_MAX_HARDNESS = 10f;

    public static final double[] THROW_SPEED = {2.4, 3.2};
    public static final float[] IMPACT_DAMAGE = {8f, 12f};
    public static final double IMPACT_RADIUS = 2.0;

    public static final double[] SWEEP_RADIUS = {5.0, 6.5};
    public static final float[] SWEEP_DAMAGE = {7f, 10f};
    public static final double[] SWEEP_KB = {1.7, 2.3};
    public static final int[] SWEEP_COOLDOWN = {40, 30};

    // ── 기동 (클라이언트가 몸에 적용) ──
    public static final double[] CLIMB_SPEED = {0.32, 0.44};
    public static final double[] HOVER_HEIGHT = {2.3, 2.7};
    public static final double[] HOVER_SPEED = {0.42, 0.56};
    public static final double HOVER_PROBE = 4.4;
    public static final double[] LEAP_FORWARD = {1.1, 1.45};
    public static final double[] LEAP_UP = {0.95, 1.15};

    public static final float ATTACK_DAMAGE = 4f;

    public static int tier(boolean reinforced) {
        return reinforced ? 1 : 0;
    }
}
