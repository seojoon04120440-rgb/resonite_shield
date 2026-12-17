package net.speedster.logic;

/** 플레이어에 붙는 영구 데이터 (PlayerEntityDataMixin 이 구현, NBT "HeroArsenalSpeedster") */
public interface SpeedsterHolder {
    boolean hero$isSpeedster();

    void hero$setSpeedster(boolean value);
}
