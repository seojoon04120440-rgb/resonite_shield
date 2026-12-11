package net.resonite.shield.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.util.math.MathHelper;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.logic.ShieldActions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /** 바닐라 방패는 들고 5틱 뒤부터 막는다. 레조나이트 방패는 드는 즉시 막는다 → 돌아오는 방패를 우클릭으로 받으면 바로 방어. */
    @Inject(method = "isBlocking", at = @At("HEAD"), cancellable = true)
    private void resonite$instantGuard(CallbackInfoReturnable<Boolean> cir) {
        if (ResoniteShieldItem.isGuarding((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    /** 방어 자세로 떨어지면 낙하 피해를 크게 줄이고, 착지 충격파를 낸다. */
    @Inject(method = "computeFallDamage", at = @At("RETURN"), cancellable = true)
    private void resonite$shieldLanding(float fallDistance, float damageMultiplier, CallbackInfoReturnable<Integer> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        int original = cir.getReturnValueI();
        if (original <= 0 || !ResoniteShieldItem.isGuarding(self)) return;

        cir.setReturnValue(MathHelper.floor(original * ShieldConfig.FALL_DAMAGE_MULTIPLIER));
        if (!self.getWorld().isClient) {
            ShieldActions.onShieldLanding(self, fallDistance);
        }
    }

    /** 방패로 막는 순간 (바닐라 damageShield 호출 지점): 공명 사운드와 반발. */
    @Inject(method = "damage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;damageShield(F)V"))
    private void resonite$onShieldBlock(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (ResoniteShieldItem.isGuarding(self)) {
            ShieldActions.onBlocked(self, source.getAttacker(), source.isIn(DamageTypeTags.IS_PROJECTILE));
        }
    }
}
