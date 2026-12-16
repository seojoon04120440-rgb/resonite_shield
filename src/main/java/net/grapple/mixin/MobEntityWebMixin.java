package net.grapple.mixin;

import net.grapple.combat.WebbedEffectHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 결박·감전된 몹은 근접 공격을 하지 못한다. */
@Mixin(MobEntity.class)
public abstract class MobEntityWebMixin {
    @Inject(method = "tryAttack", at = @At("HEAD"), cancellable = true)
    private void grapple$noAttack(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (WebbedEffectHandler.isHeld((MobEntity) (Object) this)) cir.setReturnValue(false);
    }
}
