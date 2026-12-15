package net.orbitbands.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.BandsLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /** 회전 방어는 드는 즉시 막는다 (바닐라 방패는 5틱 뒤부터). */
    @Inject(method = "isBlocking", at = @At("HEAD"), cancellable = true)
    private void orbitBands$instantGuard(CallbackInfoReturnable<Boolean> cir) {
        if (OrbitBandsItem.isGuarding((LivingEntity) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "damage", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;damageShield(F)V"))
    private void orbitBands$onBlock(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (OrbitBandsItem.isGuarding(self)) BandsLogic.onBlocked(self);
    }
}
