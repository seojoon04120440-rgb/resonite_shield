package net.grapple;

import net.fabricmc.api.ModInitializer;
import net.grapple.api.GrappleModules;
import net.grapple.logic.GrappleLogic;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleEffects;
import net.grapple.registry.GrappleEntities;
import net.grapple.registry.GrappleItems;
import net.grapple.registry.GrappleSounds;
import net.minecraft.util.Identifier;

/**
 * 그래플 커프 (Grapple Cuffs): 영웅 무기고의 여섯 번째 장비.
 * 요청은 "천재 공학도의 기계식 웹 슈터"였지만 이름·생김새를 바꾼 오리지널:
 * Create 공정으로 깎은 황동 손목 커프 + 팔 바깥쪽 장력 실패(스풀) + 손목 안쪽 공압 노즐, 나노 섬유 줄.
 * 경험치·카트리지 소모 없음. 줄은 실제 지형 블록에만 걸린다 (허공·구름에는 절대 안 걸림).
 */
public class GrappleMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        GrappleSounds.init();
        GrappleEffects.init();
        GrappleItems.init();
        GrappleEntities.init();
        GrappleModules.init();
        GrappleNet.registerServer();
        GrappleLogic.init();
    }
}
