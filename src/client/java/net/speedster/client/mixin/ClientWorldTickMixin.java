package net.speedster.client.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.speedster.logic.BlitzState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 클라이언트에서도 같은 엔티티를 멈춘다 (화살이 클라이언트 예측으로 혼자 날아가지 않게). */
@Mixin(ClientWorld.class)
public abstract class ClientWorldTickMixin {
    @Inject(method = "tickEntity", at = @At("HEAD"), cancellable = true)
    private void hero$blitzFreeze(Entity entity, CallbackInfo ci) {
        if (BlitzState.frozen((ClientWorld) (Object) this, entity)) ci.cancel();
    }
}
