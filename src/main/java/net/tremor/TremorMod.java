package net.tremor;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import net.tremor.logic.TremorLogic;
import net.tremor.network.TremorNet;
import net.tremor.registry.TremorBlocks;
import net.tremor.registry.TremorEntities;
import net.tremor.registry.TremorItems;
import net.tremor.registry.TremorSounds;
import net.tremor.registry.TremorWorldgen;

/**
 * 진동 건틀릿 (Tremor Gauntlet): 영웅 무기고의 다섯 번째 무기.
 * 요청은 영화 속 악당의 "진동 건틀릿"이었지만 이름·생김새를 바꾼 오리지널:
 * 늑골 판을 두른 팔토시 + 손끝의 나팔형 진동 방사기 + 팔 바깥쪽의 외계 코어 포드.
 * 운석 크레이터에 박힌 잔해를 뽑아 얻는다.
 */
public class TremorMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        TremorSounds.init();
        TremorBlocks.init();
        TremorItems.init();
        TremorEntities.init();
        TremorWorldgen.init();
        TremorNet.registerServer();
        TremorLogic.init();
    }
}
