package net.tempestmaul;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import net.tempestmaul.logic.MaulLogic;
import net.tempestmaul.network.MaulPackets;
import net.tempestmaul.registry.MaulEntities;
import net.tempestmaul.registry.MaulItems;
import net.tempestmaul.registry.MaulSounds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 폭풍추 (Tempest Maul): 영웅 무기고의 세 번째 무기.
 * 요청은 "묠니르"였지만 방패·고리처럼 생김새와 이름을 바꾼 오리지널 망치다.
 * 팔각 북통 모양 머리 + 룬 홈 + 금속 띠를 감은 자루 + 폭풍 결정 자루끝.
 */
public class TempestMaulMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";
    public static final Logger LOGGER = LoggerFactory.getLogger("tempest_maul");

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        MaulSounds.init();
        MaulItems.init();
        MaulEntities.init();
        MaulPackets.registerServer();
        MaulLogic.init();
        LOGGER.info("Tempest Maul loaded");
    }
}
