package net.tempestmaul.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.tempestmaul.TempestMaulMod;
import net.tempestmaul.entity.MaulEntity;
import net.tempestmaul.entity.StormArcEntity;

public final class MaulEntities {
    private MaulEntities() {}

    public static final EntityType<MaulEntity> MAUL = Registry.register(Registries.ENTITY_TYPE,
            TempestMaulMod.id("tempest_maul"),
            FabricEntityTypeBuilder.<MaulEntity>create(SpawnGroup.MISC, MaulEntity::new)
                    .dimensions(EntityDimensions.fixed(0.7f, 0.7f))
                    .trackRangeBlocks(96).trackedUpdateRate(1).forceTrackedVelocityUpdates(true)
                    .disableSaving().build());

    public static final EntityType<StormArcEntity> ARC = Registry.register(Registries.ENTITY_TYPE,
            TempestMaulMod.id("storm_arc"),
            FabricEntityTypeBuilder.<StormArcEntity>create(SpawnGroup.MISC, StormArcEntity::new)
                    .dimensions(EntityDimensions.fixed(0.2f, 0.2f))
                    .trackRangeBlocks(128).trackedUpdateRate(20)
                    .disableSaving().build());

    public static void init() {
    }
}
