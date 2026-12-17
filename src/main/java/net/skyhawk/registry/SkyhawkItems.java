package net.skyhawk.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;
import net.skyhawk.SkyhawkMod;
import net.skyhawk.item.BlasterItem;
import net.skyhawk.item.DroneItem;
import net.skyhawk.item.WingRigItem;

public final class SkyhawkItems {
    private SkyhawkItems() {}

    public static final WingRigItem SKYHAWK_WINGS = register("skyhawk_wings",
            new WingRigItem(new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
    public static final BlasterItem TWIN_BLASTERS = register("twin_blasters",
            new BlasterItem(new FabricItemSettings().maxCount(1).rarity(Rarity.RARE)));
    public static final DroneItem WINGMAN_DRONE = register("wingman_drone",
            new DroneItem(new FabricItemSettings().maxCount(1).rarity(Rarity.RARE)));
    /** 철판을 한 번 더 눌러 만든 각진 날개 깃판 */
    public static final Item WING_BLADE = register("wing_blade", new Item(new FabricItemSettings()));
    /** 황동 판·프로펠러·전자관으로 엮은 소형 제트 추진기 */
    public static final Item JET_THRUSTER = register("jet_thruster", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, SkyhawkMod.id(name), item);
    }

    public static void init() {
    }
}
