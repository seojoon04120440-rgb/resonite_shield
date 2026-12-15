package net.gatering.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.gatering.GateRingMod;
import net.gatering.entity.PortalEntity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class GateEntities {
    private GateEntities() {}

    public static final EntityType<PortalEntity> PORTAL = Registry.register(Registries.ENTITY_TYPE,
            GateRingMod.id("gate_portal"),
            FabricEntityTypeBuilder.<PortalEntity>create(SpawnGroup.MISC, PortalEntity::new)
                    .dimensions(EntityDimensions.fixed(0.4f, 0.4f))
                    .trackRangeBlocks(96).trackedUpdateRate(20)
                    .disableSaving().build());

    public static void init() {
    }
}
