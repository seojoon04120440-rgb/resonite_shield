package net.resonite.shield.registry;

import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;
import net.resonite.shield.ResoniteShieldMod;
import net.resonite.shield.item.ResoniteShieldItem;

public final class ModItems {
    private ModItems() {}

    public static final Item RAW_RESONITE = register("raw_resonite",
            new Item(new FabricItemSettings().fireproof()));
    public static final Item RESONITE_INGOT = register("resonite_ingot",
            new Item(new FabricItemSettings().fireproof().rarity(Rarity.UNCOMMON)));
    public static final Item RESONITE_SHEET = register("resonite_sheet",
            new Item(new FabricItemSettings().fireproof().rarity(Rarity.UNCOMMON)));
    public static final ResoniteShieldItem RESONITE_SHIELD = register("resonite_shield",
            new ResoniteShieldItem(new FabricItemSettings().maxCount(1).fireproof().rarity(Rarity.EPIC)));

    public static final RegistryKey<ItemGroup> GROUP = RegistryKey.of(RegistryKeys.ITEM_GROUP, ResoniteShieldMod.id("main"));

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(Registries.ITEM, ResoniteShieldMod.id(name), item);
    }

    public static void init() {
        Registry.register(Registries.ITEM_GROUP, GROUP, FabricItemGroup.builder()
                .icon(() -> new ItemStack(RESONITE_SHIELD))
                .displayName(Text.translatable("itemGroup.hero_arsenal.main"))
                .entries((context, entries) -> {
                    entries.add(RESONITE_SHIELD);
                    entries.add(RAW_RESONITE);
                    entries.add(RESONITE_INGOT);
                    entries.add(RESONITE_SHEET);
                    entries.add(net.orbitbands.registry.ModItems.ORBIT_BANDS);
                    entries.add(net.orbitbands.registry.ModItems.EMBERITE_DUST);
                    entries.add(net.orbitbands.registry.ModItems.EMBERITE_INGOT);
                    entries.add(net.orbitbands.registry.ModItems.EMBERITE_BAND);
                    entries.add(net.tempestmaul.registry.MaulItems.TEMPEST_MAUL);
                    entries.add(net.tempestmaul.registry.MaulItems.STORM_DUST);
                    entries.add(net.tempestmaul.registry.MaulItems.STORMSTEEL_INGOT);
                    entries.add(net.tempestmaul.registry.MaulItems.STORMSTEEL_PLATE);
                    entries.add(net.gatering.registry.GateItems.GATE_RING);
                    entries.add(net.gatering.registry.GateItems.SPARK_SHARD);
                    entries.add(net.gatering.registry.GateItems.MYSTIC_ALLOY_INGOT);
                    entries.add(net.gatering.registry.GateItems.ASTRAL_PLATE);
                    entries.add(net.tremor.registry.TremorItems.TREMOR_GAUNTLET);
                    entries.add(net.tremor.registry.TremorItems.OVERCLOCKED_GAUNTLET);
                    entries.add(net.tremor.registry.TremorItems.XENO_CORE_SHARD);
                    entries.add(net.tremor.registry.TremorItems.EMBEDDED_GAUNTLET_ITEM);
                    entries.add(net.tremor.registry.TremorItems.METEOR_CORE_ITEM);
                    entries.add(net.grapple.registry.GrappleItems.GRAPPLE_CUFFS);
                    entries.add(net.grapple.registry.GrappleItems.TENSION_SPOOL);
                    entries.add(net.grapple.registry.GrappleItems.NANO_FIBER);
                    entries.add(net.kraken.registry.KrakenItems.KRAKEN_RIG);
                    entries.add(net.kraken.registry.KrakenItems.REINFORCED_KRAKEN_RIG);
                    entries.add(net.kraken.registry.KrakenItems.KRAKEN_ARM);
                    entries.add(net.kraken.registry.KrakenItems.VERTEBRA_PLATE);
                    entries.add(net.speedster.registry.SpeedsterItems.SPEEDSTER_SERUM);
                    entries.add(net.speedster.registry.SpeedsterItems.SPEEDSTER_GOGGLES);
                    entries.add(net.speedster.registry.SpeedsterItems.SERUM_STABILIZER);
                    entries.add(net.skyhawk.registry.SkyhawkItems.SKYHAWK_WINGS);
                    entries.add(net.skyhawk.registry.SkyhawkItems.TWIN_BLASTERS);
                    entries.add(net.skyhawk.registry.SkyhawkItems.WINGMAN_DRONE);
                    entries.add(net.skyhawk.registry.SkyhawkItems.JET_THRUSTER);
                    entries.add(net.skyhawk.registry.SkyhawkItems.WING_BLADE);
                })
                .build());
    }
}
