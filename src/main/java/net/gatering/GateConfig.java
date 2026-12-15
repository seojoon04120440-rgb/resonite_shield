package net.gatering;

/** 관문 반지 수치. 시간은 틱(20틱 = 1초), 거리는 블록. 연료·과열·경험치 제약 없음. */
public final class GateConfig {
    private GateConfig() {}

    // 전투 포털 (우클릭: 입구 → 출구 → 릴레이 …)
    public static final double PLACE_RANGE = 24.0;       // 블록을 가리키면 그 면에, 허공이면 AIR_DISTANCE 앞에
    public static final double AIR_DISTANCE = 10.0;
    public static final float PORTAL_RADIUS = 1.35f;
    public static final int PORTAL_LIFE = 600;           // 30초
    public static final int MAX_PORTALS = 6;             // 릴레이 최대 개수 (넘으면 가장 오래된 것부터 닫힘)
    public static final int OPEN_TICKS = 6;              // 불꽃으로 원을 깎아 여는 시간
    public static final int CLOSE_TICKS = 5;
    public static final int TRANSFER_COOLDOWN = 8;
    public static final double EXIT_MIN_SPEED = 0.25;

    // 포털 절단 (닫힐 때 경계면에 걸린 적)
    public static final float GUILLOTINE_DAMAGE = 12.0f;
    public static final double GUILLOTINE_KNOCKBACK = 0.9;
    public static final int BLEED_TICKS = 60;            // 출혈: 1초마다 1.5 피해
    public static final float BLEED_DAMAGE = 1.5f;

    // 포털 깎기 (좌클릭): 눈앞에 작은 포털을 깎아 열었다 바로 닫는 베기
    public static final double CUT_DISTANCE = 2.3;
    public static final float CUT_RADIUS = 1.25f;
    public static final int CUT_LIFE = 9;
    public static final float CUT_DAMAGE = 9.0f;
    public static final int CUT_INTERVAL = 7;

    // 스텝 워프 (웅크리고 좌클릭)
    public static final double STEP_RANGE = 10.0;
    public static final int STEP_INTERVAL = 10;

    // 카운터 셔터 (K)
    public static final float SHUTTER_RADIUS = 1.25f;
    public static final int SHUTTER_LIFE = 40;
    public static final double SHUTTER_TARGET_RANGE = 32.0;
    public static final double SHUTTER_SPEEDUP = 1.25;
    public static final int SHUTTER_INTERVAL = 20;

    // 웨이포인트 관문 (U 창)
    public static final int WAYPOINT_SLOTS = 10;
    public static final float GATE_RADIUS = 1.45f;
    public static final int GATE_LIFE = 300;
}
