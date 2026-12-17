package net.skyhawk.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.skyhawk.SkyhawkMod;
import net.skyhawk.entity.WingmanDroneEntity;

public final class SkyhawkEntities {
    private SkyhawkEntities() {}

    public static final EntityType<WingmanDroneEntity> WINGMAN_DRONE = Registry.register(Registries.ENTITY_TYPE, SkyhawkMod.id("wingman_drone"),
            FabricEntityTypeBuilder.<WingmanDroneEntity>create(SpawnGroup.MISC, WingmanDroneEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 0.25f)).trackRangeBlocks(96).trackedUpdateRate(1)
                    .disableSaving().build());

    public static void init() {
    }
}
