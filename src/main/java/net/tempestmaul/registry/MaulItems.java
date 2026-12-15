package net.tempestmaul.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;
import net.tempestmaul.TempestMaulMod;
import net.tempestmaul.item.TempestMaulItem;

public final class MaulItems {
    private MaulItems() {}

    /** 피뢰침을 분쇄해 얻는, 번개 기운이 밴 가루 */
    public static final Item STORM_DUST = register("storm_dust", new Item(new FabricItemSettings().fireproof()));
    /** 가루를 녹여 만든 뇌강 */
    public static final Item STORMSTEEL_INGOT = register("stormsteel_ingot",
            new Item(new FabricItemSettings().fireproof().rarity(Rarity.UNCOMMON)));
    /** 프레스로 눌러 편 뇌강 판 (망치 머리 재료) */
    public static final Item STORMSTEEL_PLATE = register("stormsteel_plate",
            new Item(new FabricItemSettings().fireproof().rarity(Rarity.UNCOMMON)));
    /** 폭풍추 본체 */
    public static final TempestMaulItem TEMPEST_MAUL = register("tempest_maul",
            new TempestMaulItem(new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, TempestMaulMod.id(name), item);
    }

    /** 크리에이티브 탭은 영웅 무기고 탭을 같이 쓴다 (net.resonite.shield.registry.ModItems). */
    public static void init() {
    }
}
