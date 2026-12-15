package net.orbitbands.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.orbitbands.OrbitBandsMod;
import net.orbitbands.entity.RingLashEntity;
import net.orbitbands.entity.RingProjectileEntity;
import net.orbitbands.entity.RingPulseEntity;
import net.orbitbands.entity.RingWhipEntity;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<RingProjectileEntity> RING = Registry.register(Registries.ENTITY_TYPE,
            OrbitBandsMod.id("ring"),
            FabricEntityTypeBuilder.<RingProjectileEntity>create(SpawnGroup.MISC, RingProjectileEntity::new)
                    .dimensions(EntityDimensions.fixed(0.5f, 0.5f))
                    .trackRangeBlocks(80).trackedUpdateRate(1).forceTrackedVelocityUpdates(true)
                    .disableSaving().build());

    public static final EntityType<RingWhipEntity> WHIP = Registry.register(Registries.ENTITY_TYPE,
            OrbitBandsMod.id("whip"),
            FabricEntityTypeBuilder.<RingWhipEntity>create(SpawnGroup.MISC, RingWhipEntity::new)
                    .dimensions(EntityDimensions.fixed(0.3f, 0.3f))
                    .trackRangeBlocks(80).trackedUpdateRate(1)
                    .disableSaving().build());

    public static final EntityType<RingLashEntity> LASH = Registry.register(Registries.ENTITY_TYPE,
            OrbitBandsMod.id("lash"),
            FabricEntityTypeBuilder.<RingLashEntity>create(SpawnGroup.MISC, RingLashEntity::new)
                    .dimensions(EntityDimensions.fixed(0.3f, 0.3f))
                    .trackRangeBlocks(80).trackedUpdateRate(1)
                    .disableSaving().build());

    public static final EntityType<RingPulseEntity> PULSE = Registry.register(Registries.ENTITY_TYPE,
            OrbitBandsMod.id("pulse"),
            FabricEntityTypeBuilder.<RingPulseEntity>create(SpawnGroup.MISC, RingPulseEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2f, 0.2f))
                    .trackRangeBlocks(64).trackedUpdateRate(20)
                    .disableSaving().build());

    public static void init() {
    }
}
