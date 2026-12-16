package net.kraken.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.kraken.KrakenMod;
import net.kraken.item.KrakenRigItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;

public final class KrakenItems {
    private KrakenItems() {}

    public static final KrakenRigItem KRAKEN_RIG = register("kraken_rig",
            new KrakenRigItem(false, new FabricItemSettings().maxCount(1).rarity(Rarity.RARE)));
    public static final KrakenRigItem REINFORCED_KRAKEN_RIG = register("reinforced_kraken_rig",
            new KrakenRigItem(true, new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
    /** 철판을 프레스로 한 번 더 눌러 만든 촉수 원판 */
    public static final Item VERTEBRA_PLATE = register("vertebra_plate", new Item(new FabricItemSettings()));
    /** 원판 + 톱니로 엮은 촉수 한 가닥 */
    public static final Item KRAKEN_ARM = register("kraken_arm", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, KrakenMod.id(name), item);
    }

    public static void init() {
    }
}
