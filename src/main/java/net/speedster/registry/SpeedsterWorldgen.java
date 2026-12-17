package net.speedster.registry;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BiomeTags;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.speedster.SpeedsterMod;
import net.speedster.world.SecretLabFeature;

/** 비밀 연구실: 지상(평원·숲·구릉 등, 바다·강·해변 제외)에 드물게. 시험: /place feature hero_arsenal:secret_lab */
public final class SpeedsterWorldgen {
    private SpeedsterWorldgen() {}

    public static final Feature<DefaultFeatureConfig> SECRET_LAB = Registry.register(Registries.FEATURE,
            SpeedsterMod.id("secret_lab"), new SecretLabFeature(DefaultFeatureConfig.CODEC));
    public static final RegistryKey<PlacedFeature> PLACED = RegistryKey.of(RegistryKeys.PLACED_FEATURE, SpeedsterMod.id("secret_lab"));

    public static void init() {
        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld()
                        .and(BiomeSelectors.tag(BiomeTags.IS_OCEAN).negate())
                        .and(BiomeSelectors.tag(BiomeTags.IS_RIVER).negate())
                        .and(BiomeSelectors.tag(BiomeTags.IS_BEACH).negate()),
                GenerationStep.Feature.SURFACE_STRUCTURES, PLACED);
    }
}
