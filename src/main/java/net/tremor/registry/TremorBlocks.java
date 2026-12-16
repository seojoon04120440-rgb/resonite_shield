package net.tremor.registry;

import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.tremor.TremorMod;
import net.tremor.block.EmbeddedGauntletBlock;
import net.tremor.block.EmbeddedGauntletBlockEntity;

public final class TremorBlocks {
    private TremorBlocks() {}

    /** 크레이터 한가운데 박힌 건틀릿 잔해 (부술 수 없음, 우클릭으로 뽑기) */
    public static final EmbeddedGauntletBlock EMBEDDED_GAUNTLET = Registry.register(Registries.BLOCK, TremorMod.id("embedded_gauntlet"),
            new EmbeddedGauntletBlock(FabricBlockSettings.create().mapColor(MapColor.BLACK).strength(-1.0f, 3600000.0f)
                    .sounds(BlockSoundGroup.ANCIENT_DEBRIS).luminance(s -> 9).nonOpaque().dropsNothing()));
    /** 뽑힌 뒤 남는 운석 코어 (곡괭이로 캐면 외계 코어 파편) */
    public static final Block METEOR_CORE = Registry.register(Registries.BLOCK, TremorMod.id("meteor_core"),
            new Block(FabricBlockSettings.create().mapColor(MapColor.BLACK).strength(4.0f, 9.0f).requiresTool()
                    .sounds(BlockSoundGroup.ANCIENT_DEBRIS).luminance(s -> 5)));

    public static final BlockEntityType<EmbeddedGauntletBlockEntity> EMBEDDED_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE,
            TremorMod.id("embedded_gauntlet"),
            FabricBlockEntityTypeBuilder.create(EmbeddedGauntletBlockEntity::new, EMBEDDED_GAUNTLET).build());

    public static void init() {
    }
}
