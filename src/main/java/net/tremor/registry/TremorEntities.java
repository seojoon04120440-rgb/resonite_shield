package net.tremor.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.tremor.TremorMod;
import net.tremor.entity.TremorWaveEntity;

public final class TremorEntities {
    private TremorEntities() {}

    public static final EntityType<TremorWaveEntity> WAVE = Registry.register(Registries.ENTITY_TYPE, TremorMod.id("tremor_wave"),
            FabricEntityTypeBuilder.<TremorWaveEntity>create(SpawnGroup.MISC, TremorWaveEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5f, 0.5f)).trackRangeBlocks(96).trackedUpdateRate(1)
                    .forceTrackedVelocityUpdates(true).disableSaving().build());

    public static void init() {
    }
}
