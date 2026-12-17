package net.skyhawk.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;

/**
 * Accessories 모드는 따로 그리는 방법을 등록하지 않은 장신구를 "아이템 모양 그대로" 몸에 작게 붙여 그린다
 * (날개를 접어도 옆구리에 작은 날개 아이콘이 보이던 원인). 우리 장비는 자체 3D 로 그리므로 그 기본 그림을 끈다.
 */
public final class AccessoryRenderCompat {
    private AccessoryRenderCompat() {}

    public static void disableDefaultRender(Item... items) {
        if (!FabricLoader.getInstance().isModLoaded("accessories")) return;
        try {
            Class<?> reg = Class.forName("io.wispforest.accessories.api.client.AccessoriesRendererRegistry");
            var m = reg.getMethod("registerNoRenderer", Item.class);
            for (Item i : items) m.invoke(null, i);
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("hero_arsenal/skyhawk").warn("[스카이호크] Accessories 기본 렌더 끄기 실패", t);
        }
    }
}
