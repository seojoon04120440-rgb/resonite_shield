package net.speedster;

/** 스피드스터 수치. 경험치·에너지 소모 없음. */
public final class SpeedsterConfig {
    private SpeedsterConfig() {}

    /** 블리츠 모드에서 시간이 느려지는 반경 */
    public static final double RADIUS = 28.0;
    /** 느려진 세계는 이 틱 중 1틱만 흐른다 (0.05배속) */
    public static final int SLOW_DIV = 20;

    /** 이동 속도 보너스 (곱연산 총합): 고글 / 고글 없음 / 고글 없음 + 비·눈 */
    public static final double SPEED_GOGGLES = 4.0, SPEED_BARE = 1.5, SPEED_BARE_WEATHER = 0.9;
    public static final int JUMP_AMP = 2;
    public static final float STEP_HEIGHT = 1.25f;
    /** 벽 달리기 상승 속도 */
    public static final double WALL_RUN = 0.62;

    /** 딜레이 타격: 한 대마다 추가 피해, 넉백 (해제 순간 합산) */
    public static final float HIT_BONUS = 2f;
    public static final double KB_BASE = 0.6, KB_PER_HIT = 0.35, KB_MAX = 4.5;

    /** 투사체 조작·들어 옮기기 거리 */
    public static final double REACH = 5.0;
}
