package net.grapple.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.grapple.GrappleMod;
import net.grapple.entity.GrappleLineEntity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class GrappleEntities {
    private GrappleEntities() {}

    public static final EntityType<GrappleLineEntity> LINE = Registry.register(Registries.ENTITY_TYPE, GrappleMod.id("grapple_line"),
            FabricEntityTypeBuilder.<GrappleLineEntity>create(SpawnGroup.MISC, GrappleLineEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25f, 0.25f)).trackRangeBlocks(96).trackedUpdateRate(1)
                    .disableSaving().disableSummon().build());

    public static final EntityType<net.grapple.entity.CombatWebProjectileEntity> COMBAT_WEB = Registry.register(Registries.ENTITY_TYPE, GrappleMod.id("combat_web"),
            FabricEntityTypeBuilder.<net.grapple.entity.CombatWebProjectileEntity>create(SpawnGroup.MISC, net.grapple.entity.CombatWebProjectileEntity::new)
                    .dimensions(EntityDimensions.fixed(0.3f, 0.3f)).trackRangeBlocks(96).trackedUpdateRate(1)
                    .forceTrackedVelocityUpdates(true).disableSaving().build());

    public static void init() {
    }
}
