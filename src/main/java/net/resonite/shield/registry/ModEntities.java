package net.resonite.shield.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.resonite.shield.ResoniteShieldMod;
import net.resonite.shield.entity.ResoniteShieldEntity;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<ResoniteShieldEntity> RESONITE_SHIELD = Registry.register(
            Registries.ENTITY_TYPE,
            ResoniteShieldMod.id("resonite_shield"),
            FabricEntityTypeBuilder.<ResoniteShieldEntity>create(SpawnGroup.MISC, ResoniteShieldEntity::new)
                    .dimensions(EntityDimensions.fixed(0.8f, 0.3f))
                    .trackRangeBlocks(80)
                    .trackedUpdateRate(1)          // 매 틱 위치 갱신 → 도탄이 끊기지 않게
                    .forceTrackedVelocityUpdates(true)
                    .disableSaving()               // 방패 본체는 인벤토리에 남아 있으므로 저장하지 않는다
                    .build());

    public static void init() {
        // 클래스 로딩으로 등록된다.
    }
}
