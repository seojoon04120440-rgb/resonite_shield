package net.kraken;

import net.fabricmc.api.ModInitializer;
import net.kraken.logic.KrakenLogic;
import net.kraken.network.KrakenNet;
import net.kraken.registry.KrakenItems;
import net.kraken.registry.KrakenSounds;
import net.minecraft.util.Identifier;

/**
 * 크라켄 리그 (Kraken Rig): 영웅 무기고의 일곱 번째 장비.
 * 요청은 영화 속 과학자의 "4개 금속 촉수"였지만 이름·생김새를 바꾼 오리지널:
 * 등에 메는 강철 하네스 + 원판 마디가 26개씩 이어진 유연한 촉수 4개 + 끝의 세 갈래 집게(가운데 센서 눈).
 * 촉수는 클라이언트에서 실제 관절 체인(Verlet)으로 시뮬레이션되어 무게감 있게 휘고 처지고 따라온다.
 */
public class KrakenMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        KrakenSounds.init();
        KrakenItems.init();
        KrakenNet.registerServer();
        KrakenLogic.init();
    }
}
