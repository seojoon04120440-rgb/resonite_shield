package net.tempestmaul.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.tempestmaul.logic.MaulLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 망치 비행·슬램 중과 그 뒤 착지까지 낙하 피해 없음 (궤도 고리와 같은 세 겹 방어). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void tempestMaul$noFallDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (source.isIn(DamageTypeTags.IS_FALL) && MaulLogic.ignoresFall((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void tempestMaul$skipFall(float fallDistance, float damageMultiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (MaulLogic.ignoresFall(self)) {
            self.fallDistance = 0f;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "computeFallDamage", at = @At("HEAD"), cancellable = true)
    private void tempestMaul$zeroFall(float fallDistance, float damageMultiplier, CallbackInfoReturnable<Integer> cir) {
        if (MaulLogic.ignoresFall((LivingEntity) (Object) this)) cir.setReturnValue(0);
    }
}
