package net.grapple.api;

import net.grapple.GrappleConfig;

/**
 * 한 플레이어의 그래플 성능. 기본값에서 시작해 켜진 모듈들이 차례로 고친다.
 * 서버(판정)와 클라이언트(물리·미리보기) 양쪽에서 같은 값으로 계산된다 (갑옷은 양쪽에 동기화되므로).
 */
public final class GrappleStats {
    public double range = GrappleConfig.RANGE;
    public double strandRange = GrappleConfig.STRAND_RANGE;
    public double swingPower = 1.0;
    public double reelSpeed = 1.0;
    public double maxSpeed = GrappleConfig.MAX_SPEED;
    public double slingPower = 1.0;
    public double zipSpeed = GrappleConfig.ZIP_SPEED;
    public int bindTicks = GrappleConfig.BIND_TICKS;
    public float punchBonus = 0f;
    public int maxCombo = GrappleConfig.COMBO_MAX;
    /** 공중 보조 앵커 탐색을 더 넓게 (나노 슈트 등). 탐색은 언제나 실제 블록만 찾는다. */
    public double assistWiden = 1.0;
    /** 줄 색 (RGB 0~1). 슈트 모듈이 바꿀 수 있다. */
    public float[] lineColor = {0.93f, 0.95f, 0.98f};

    public static GrappleStats base() {
        return new GrappleStats();
    }
}
