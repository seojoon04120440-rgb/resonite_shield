package net.grapple.mixin;

import net.grapple.combat.WebbedEffectHandler;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 결박·감전 중에는 점프할 수 없다 (서버의 몹, 클라이언트의 내 플레이어 모두). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityWebMixin {
    @Inject(method = "getJumpVelocity", at = @At("RETURN"), cancellable = true)
    private void grapple$noJump(CallbackInfoReturnable<Float> cir) {
        if (WebbedEffectHandler.isHeld((LivingEntity) (Object) this)) cir.setReturnValue(0f);
    }
}
