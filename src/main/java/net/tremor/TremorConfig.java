package net.tremor;

/** 진동 건틀릿 수치. 연료·과열·경험치 제약 없음. 오버클럭은 OC_* 배율. */
public final class TremorConfig {
    private TremorConfig() {}

    // 단발 진동 블래스트 (우클릭을 짧게)
    public static final int TAP_TICKS = 6;                 // 이보다 짧게 누르면 단발
    public static final double BLAST_SPEED = 1.8;
    public static final double BLAST_RANGE = 22;
    public static final float BLAST_RADIUS = 1.25f;
    public static final float BLAST_DAMAGE = 7f;
    public static final double BLAST_KNOCKBACK = 1.6;
    public static final int BLAST_INTERVAL = 5;

    // 3단계 차징 메가 쇼크 (우클릭 꾹)
    public static final int STAGE_TICKS = 18;              // 18 / 36 / 54틱에 1·2·3단계
    public static final double MEGA_SPEED = 0.95;
    public static final float MEGA_DAMAGE_BASE = 8f, MEGA_DAMAGE_PER_STAGE = 5f;
    public static final double MEGA_KNOCKBACK_BASE = 1.5, MEGA_KNOCKBACK_PER_STAGE = 0.6;
    public static final double MEGA_LIFT_BASE = 0.6, MEGA_LIFT_PER_STAGE = 0.25;
    public static final float BREAKABLE_HARDNESS = 0.3f;   // 유리·잎·풀·꽃·눈 정도만 부순다
    public static final boolean BREAK_BLOCKS = true;

    // 반동 도약 (가까운 블록·땅을 향해 쏘면)
    public static final double RECOIL_CHECK = 4.5;
    public static final double RECOIL_BASE = 1.25, RECOIL_PER_STAGE = 0.45;

    // 공중 강타 (공중에서 아래로 쏘거나, 도약 중 근접 타격)
    public static final double SLAM_DIVE = 2.4;
    public static final double SLAM_RADIUS = 6;
    public static final float SLAM_DAMAGE = 10f;
    public static final double SLAM_KNOCKBACK = 1.7;

    // 근접 진동 펀치
    public static final double PUNCH_KNOCKBACK = 1.2;
    public static final float PUNCH_BONUS = 3f;

    // 오버클럭 배율
    public static final double OC_SIZE = 1.35, OC_RANGE = 1.45, OC_KNOCKBACK = 1.35;
    public static final float OC_DAMAGE = 1.25f;

    // 운석 크레이터
    public static final int CRATER_RARITY = 240;          // 청크 n 개 중 1 (placed_feature JSON 의 rarity 와 같게)
    public static final int EXTRACT_TICKS = 16;           // 뽑기 연출 0.8초
}
