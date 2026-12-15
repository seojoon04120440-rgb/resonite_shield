package net.gatering;

import net.fabricmc.api.ModInitializer;
import net.gatering.logic.GateLogic;
import net.gatering.network.GateNet;
import net.gatering.registry.GateEntities;
import net.gatering.registry.GateItems;
import net.gatering.registry.GateSounds;
import net.minecraft.util.Identifier;

/**
 * 관문 반지 (Gate Ring): 영웅 무기고의 네 번째 무기.
 * 요청은 "슬링 링"이었지만 방패·고리·망치처럼 생김새와 이름을 바꾼 오리지널.
 * 두 손가락 고리 위에 회전하는 천문반(아스트롤라베)과 불꽃 결정이 얹힌 반지.
 */
public class GateRingMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        GateSounds.init();
        GateItems.init();
        GateEntities.init();
        GateNet.registerServer();
        GateLogic.init();
    }
}
