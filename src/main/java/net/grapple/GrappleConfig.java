package net.grapple;

/**
 * 그래플 커프 수치. 거리는 블록, 속도는 블록/틱, 시간은 틱.
 * 경험치·카트리지 소모 없음: 줄은 무한, 대신 짧은 재사용 대기만 있다.
 */
public final class GrappleConfig {
    private GrappleConfig() {}

    // ── 앵커 ──
    /** 스윙 줄 사거리 */
    public static final double RANGE = 60.0;
    /** 공중에서 허공을 겨눴을 때 위쪽으로 자동 탐색하는 각도들(도). 이것도 실제 블록에만 걸린다. */
    public static final float[] ASSIST_PITCH = {-14f, -28f, -42f, -58f};
    public static final float[] ASSIST_YAW = {0f, -16f, 16f};
    /** 보조 앵커는 발보다 이만큼은 높은 곳이어야 한다 (스윙이 되도록) */
    public static final double ASSIST_MIN_HEIGHT = 3.0;
    /** 줄이 날아가는 속도 (연출 + 걸리기까지의 시간) */
    public static final double LINE_SPEED = 11.0;

    // ── 진자 스윙 ──
    public static final double MIN_ROPE = 2.5;
    public static final double REEL_IN = 0.7;
    public static final double REEL_OUT = 0.45;
    /** 이동키로 미는 접선 가속 */
    public static final double PUMP = 0.09;
    /** 처음 걸릴 때 살짝 당겨 팽팽하게 (줄 길이 = 거리 × 이 값) */
    public static final double ATTACH_TAUT = 0.86;
    public static final double MAX_SPEED = 3.4;
    /** 놓을 때 관성 보너스 */
    public static final double RELEASE_BOOST = 1.3;
    public static final double RELEASE_UP = 0.42;

    // ── 지면 슬링샷 ──
    public static final double SLING_MIN = 3.0;
    public static final double SLING_MAX = 26.0;
    public static final int SLING_CHARGE = 20;
    public static final double SLING_BASE = 1.4;
    public static final double SLING_PER_TICK = 0.11;
    public static final double SLING_UP_BASE = 0.6;
    public static final double SLING_UP_PER_TICK = 0.04;

    // ── 지퍼 당김 (좌클릭으로 블록에) ──
    public static final double ZIP_SPEED = 2.4;
    public static final int ZIP_MAX_TICKS = 30;
    public static final double ZIP_ARRIVE = 1.8;
    public static final double ZIP_VAULT = 0.78;

    // ── 결박·당기기·피니셔 ──
    public static final double STRAND_RANGE = 40.0;
    public static final int STRAND_COOLDOWN = 8;
    public static final int BIND_TICKS = 100;
    public static final double YANK_SPEED = 2.0;
    public static final int FINISHER_WINDOW = 16;
    public static final float BOUND_PUNCH_BONUS = 7f;
    public static final float FINISHER_BONUS = 16f;
    /** 결박된 대상을 칠 때마다 결박이 이만큼 연장된다 */
    public static final int BOUND_REFRESH = 12;

    // ── 스윙 킥 (빠르게 스윙하며 부딪치기) ──
    public static final double KICK_SPEED = 0.7;
    public static final float KICK_BASE = 7f;
    public static final float KICK_PER_SPEED = 7f;

    // ── 파쿠르 콤보 ──
    /** 착지 후 이 틱 안에 점프하면 콤보 */
    public static final int COMBO_WINDOW = 5;
    /** 이 틱 안이면 퍼펙트 */
    public static final int COMBO_PERFECT = 1;
    public static final int COMBO_MAX = 3;
    public static final double COMBO_BASE = 1.3;
    public static final double COMBO_PER = 0.18;
    public static final double COMBO_CAP = 2.6;

    // ── 공기 저항 보정 (바닐라는 공중에서 매 틱 수평 속도를 9% 깎아 스윙이 금방 죽는다) ──
    /** 스윙 중 수평 속도 유지율 (틱당) */
    public static final double SWING_KEEP = 0.992;
    /** 놓은 뒤·슬링샷·콤보 비행 중 수평 속도 유지율 (틱당) */
    public static final double FLIGHT_KEEP = 0.975;
    /** 비행 보정이 유지되는 최대 틱 */
    public static final int FLIGHT_KEEP_TICKS = 40;
    /** 스윙 중 진행 방향으로 자동으로 붙는 가속 (관성 유지) */
    public static final double SWING_DRIVE = 0.035;
    /** 결박 줄이 맞을 때 피해 */
    public static final float BIND_DAMAGE = 3f;

    public static final float ATTACK_DAMAGE = 6f;
}
