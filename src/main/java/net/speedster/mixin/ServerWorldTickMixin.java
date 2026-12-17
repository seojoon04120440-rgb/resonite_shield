package net.speedster.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.speedster.logic.BlitzState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 블리츠 반경 안의 몹·투사체·아이템·TNT 등은 20틱 중 1틱만 흐른다 (사실상 정지). */
@Mixin(ServerWorld.class)
public abstract class ServerWorldTickMixin {
    @Inject(method = "tickEntity", at = @At("HEAD"), cancellable = true)
    private void hero$blitzFreeze(Entity entity, CallbackInfo ci) {
        if (BlitzState.frozen((ServerWorld) (Object) this, entity)) ci.cancel();
    }
}
