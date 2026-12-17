package net.skyhawk.mixin;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.skyhawk.logic.SkyhawkLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 플레이어는 handleFallDamage 를 따로 갖고 있어 여기서도 막는다. */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntitySkyhawkMixin {
    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void skyhawk$skipFall(float fallDistance, float damageMultiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (SkyhawkLogic.ignoresFall(self)) {
            self.fallDistance = 0f;
            cir.setReturnValue(false);
        }
    }
}
