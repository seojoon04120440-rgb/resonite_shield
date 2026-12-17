package net.skyhawk;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import net.skyhawk.logic.SkyhawkLogic;
import net.skyhawk.network.SkyhawkNet;
import net.skyhawk.registry.SkyhawkEntities;
import net.skyhawk.registry.SkyhawkItems;
import net.skyhawk.registry.SkyhawkSounds;

/**
 * 스카이호크 (Skyhawk Wing Rig): 영웅 무기고의 아홉 번째 장비.
 * 요청은 영화 속 기계 날개 영웅이었지만 이름·생김새를 바꾼 오리지널:
 *  - 스카이호크 기계 날개: 등 포드 두 개에서 3마디 뼈대와 깃판 17장씩이 펼쳐지는 가변익 (가슴 칸 또는 등 장신구 칸)
 *  - 쌍연사 블래스터: 양손 경량 연사 화기 (탄약 무한, 과열만 자동 관리)
 *  - 윙맨 드론: 머리 위를 따라다니며 적을 표시하고 펄스를 쏘는 소형 드론
 * 비행 물리는 플레이어 이동을 정하는 클라이언트가 계산하고, 서버는 상태·피해·연출을 맡는다.
 */
public class SkyhawkMod implements ModInitializer {
    public static final String MOD_ID = "hero_arsenal";

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        SkyhawkSounds.init();
        SkyhawkItems.init();
        SkyhawkEntities.init();
        SkyhawkNet.registerServer();
        SkyhawkLogic.init();
    }
}
