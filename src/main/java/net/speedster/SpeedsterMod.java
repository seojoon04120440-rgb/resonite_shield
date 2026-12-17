package net.speedster;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import net.speedster.logic.SpeedsterLogic;
import net.speedster.network.SpeedsterNet;
import net.speedster.registry.SpeedsterItems;
import net.speedster.registry.SpeedsterSounds;
import net.speedster.registry.SpeedsterWorldgen;

/**
 * 스피드스터: 영웅 무기고의 여덟 번째 능력.
 * 요청은 영화 속 은발 스피드스터였지만 이름·생김새를 바꾼 오리지널 (아이템: 스피드스터 혈청, 스피드스터 방풍 고글).
 * 지상에 드물게 생기는 비밀 연구실의 유리 캡슐 속 혈청을 맞으면 영구 각성. 평소엔 평범, 블리츠 키를 켜면 주변 시간이 거의 멈춘다.
 */
public class SpeedsterMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        SpeedsterSounds.init();
        SpeedsterItems.init();
        SpeedsterWorldgen.init();
        SpeedsterNet.registerServer();
        SpeedsterLogic.init();
    }
}
