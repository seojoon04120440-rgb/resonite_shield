package net.gatering.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.gatering.GateRingMod;
import net.gatering.item.GateRingItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;

public final class GateItems {
    private GateItems() {}

    /** 엔더의 눈을 분쇄해 얻는 불꽃 조각 */
    public static final Item SPARK_SHARD = register("spark_shard", new Item(new FabricItemSettings()));
    /** 불꽃 조각을 녹인 비전 합금 */
    public static final Item MYSTIC_ALLOY_INGOT = register("mystic_alloy_ingot", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));
    /** 프레스로 편 천문 판 (천문반 재료) */
    public static final Item ASTRAL_PLATE = register("astral_plate", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));
    public static final GateRingItem GATE_RING = register("gate_ring",
            new GateRingItem(new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, GateRingMod.id(name), item);
    }

    public static void init() {
    }
}
