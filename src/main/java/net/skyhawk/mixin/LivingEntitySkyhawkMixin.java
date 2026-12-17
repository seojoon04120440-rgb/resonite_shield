package net.skyhawk.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.skyhawk.logic.SkyhawkLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 날개를 입으면 낙하 피해 없음 (세 겹), 날개 가드 중 정면 피해 처리.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySkyhawkMixin {
    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void skyhawk$damage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof PlayerEntity p)) return;
        if (source.isIn(DamageTypeTags.IS_FALL) && SkyhawkLogic.ignoresFall(p)) {
            cir.setReturnValue(false);
            return;
        }
        if (SkyhawkLogic.guard(p, source, amount)) cir.setReturnValue(false);
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void skyhawk$skipFall(float fallDistance, float damageMultiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (SkyhawkLogic.ignoresFall(self)) {
            self.fallDistance = 0f;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "computeFallDamage", at = @At("HEAD"), cancellable = true)
    private void skyhawk$zeroFall(float fallDistance, float damageMultiplier, CallbackInfoReturnable<Integer> cir) {
        if (SkyhawkLogic.ignoresFall((LivingEntity) (Object) this)) cir.setReturnValue(0);
    }
}
