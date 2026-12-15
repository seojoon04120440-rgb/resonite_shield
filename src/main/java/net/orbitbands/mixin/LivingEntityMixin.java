package net.orbitbands.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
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

    /** 푸른빛 번개 돔은 반구라서 앞뒤 가리지 않고 사방의 공격을 막는다. */
    @Inject(method = "blockedByShield", at = @At("HEAD"), cancellable = true, require = 0)
    private void orbitBands$domeBlocksAllSides(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!OrbitBandsItem.isGuarding(self)) return;
        ItemStack s = OrbitBandsItem.held(self);
        if (s.isEmpty() || !OrbitBandsItem.isAzure(s)) return;
        if (source.isIn(DamageTypeTags.BYPASSES_SHIELD) || source.getPosition() == null) return;
        cir.setReturnValue(true);
    }

    @Inject(method = "damage", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;damageShield(F)V"))
    private void orbitBands$onBlock(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (OrbitBandsItem.isGuarding(self)) BandsLogic.onBlocked(self, source);
    }

    /** 뇌격 강하로 내리꽂은 착지는 낙하 피해가 없다. */
    @Inject(method = "computeFallDamage", at = @At("HEAD"), cancellable = true)
    private void orbitBands$slamNoFall(float fallDistance, float damageMultiplier, CallbackInfoReturnable<Integer> cir) {
        if (BandsLogic.ignoresFall((LivingEntity) (Object) this)) cir.setReturnValue(0);
    }
}
