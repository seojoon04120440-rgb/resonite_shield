package net.speedster.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;
import net.speedster.SpeedsterMod;
import net.speedster.item.GogglesItem;
import net.speedster.item.SerumItem;

public final class SpeedsterItems {
    private SpeedsterItems() {}

    public static final SerumItem SPEEDSTER_SERUM = register("speedster_serum", new SerumItem(new FabricItemSettings().maxCount(1).rarity(Rarity.EPIC)));
    public static final GogglesItem SPEEDSTER_GOGGLES = register("speedster_goggles", new GogglesItem(new FabricItemSettings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item SERUM_STABILIZER = register("serum_stabilizer", new Item(new FabricItemSettings().rarity(Rarity.UNCOMMON)));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, SpeedsterMod.id(name), item);
    }

    public static void init() {
    }
}
