package net.grapple.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.grapple.GrappleMod;
import net.grapple.item.GrappleCuffsItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;

public final class GrappleItems {
    private GrappleItems() {}

    public static final GrappleCuffsItem GRAPPLE_CUFFS = register("grapple_cuffs",
            new GrappleCuffsItem(new FabricItemSettings().maxCount(1).rarity(Rarity.RARE)));
    /** 실 + 슬라임을 Create 믹서로 꼬아 만든 나노 섬유 */
    public static final Item NANO_FIBER = register("nano_fiber", new Item(new FabricItemSettings()));
    /** 황동 판 + 톱니 + 나노 섬유로 감은 장력 실패 */
    public static final Item TENSION_SPOOL = register("tension_spool", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, GrappleMod.id(name), item);
    }

    public static void init() {
    }
}
