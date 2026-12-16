package net.tremor.registry;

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
import net.tremor.TremorMod;
import net.tremor.world.MeteorCraterFeature;

/**
 * 운석 크레이터: 코드로 땅을 파는 Feature + data/hero_arsenal/worldgen/{configured_feature,placed_feature}/meteor_crater.json.
 * 바다·강·동굴 바이옴을 뺀 지상 오버월드에 드물게 (약 240청크에 하나).
 * 시험할 때: /place feature hero_arsenal:meteor_crater
 */
public final class TremorWorldgen {
    private TremorWorldgen() {}

    public static final Feature<DefaultFeatureConfig> METEOR_CRATER = Registry.register(Registries.FEATURE,
            TremorMod.id("meteor_crater"), new MeteorCraterFeature(DefaultFeatureConfig.CODEC));
    public static final RegistryKey<PlacedFeature> PLACED = RegistryKey.of(RegistryKeys.PLACED_FEATURE, TremorMod.id("meteor_crater"));

    public static void init() {
        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld()
                        .and(BiomeSelectors.tag(BiomeTags.IS_OCEAN).negate())
                        .and(BiomeSelectors.tag(BiomeTags.IS_RIVER).negate()),
                GenerationStep.Feature.SURFACE_STRUCTURES, PLACED);
    }
}
