package net.grapple.combat;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * 결박(webbed) / 감전 경직(shocked). 둘 다:
 *  - 이동 속도 0 (속성 -100%), 점프 불가 (LivingEntityWebMixin), 몹은 길찾기·목표·근접 공격 중지 (MobEntityWebMixin)
 *  - 날던 몹도 수평으로 멈추고 아래로 떨어진다
 * 결박은 몸에 고치가 감겨 보이고, 경직은 푸른 스파크가 튄다 (클라이언트 CombatFxClient).
 */
public class WebbedEffect extends StatusEffect {
    public WebbedEffect(int color, String uuid) {
        super(StatusEffectCategory.HARMFUL, color);
        addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, uuid, -1.0, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
        addAttributeModifier(EntityAttributes.GENERIC_FLYING_SPEED, uuid, -1.0, EntityAttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return true;
    }

    @Override
    public void applyUpdateEffect(LivingEntity e, int amplifier) {
        if (e.getWorld().isClient) return;
        Vec3d v = e.getVelocity();
        e.setVelocity(0, Math.min(v.y, e.isOnGround() ? 0 : -0.06), 0);
        if (e instanceof PlayerEntity) {
            e.velocityModified = true;
        } else if (e instanceof MobEntity mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAttacking(false);
            mob.setJumping(false);
            mob.getMoveControl().moveTo(mob.getX(), mob.getY(), mob.getZ(), 0);
        }
    }
}
