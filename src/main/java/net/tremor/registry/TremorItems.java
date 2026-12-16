package net.tremor.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Rarity;
import net.tremor.TremorMod;
import net.tremor.item.TremorGauntletItem;

public final class TremorItems {
    private TremorItems() {}

    public static final TremorGauntletItem TREMOR_GAUNTLET = register("tremor_gauntlet",
            new TremorGauntletItem(false, new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.RARE)));
    public static final TremorGauntletItem OVERCLOCKED_GAUNTLET = register("overclocked_tremor_gauntlet",
            new TremorGauntletItem(true, new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));
    /** 운석 코어를 캐서 얻는 외계 코어 파편 (오버클럭 재료) */
    public static final Item XENO_CORE_SHARD = register("xeno_core_shard", new Item(new FabricItemSettings().fireproof().rarity(Rarity.UNCOMMON)));
    public static final Item EMBEDDED_GAUNTLET_ITEM = register("embedded_gauntlet", new BlockItem(TremorBlocks.EMBEDDED_GAUNTLET, new FabricItemSettings()));
    public static final Item METEOR_CORE_ITEM = register("meteor_core", new BlockItem(TremorBlocks.METEOR_CORE, new FabricItemSettings()));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, TremorMod.id(name), item);
    }

    public static void init() {
    }
}
