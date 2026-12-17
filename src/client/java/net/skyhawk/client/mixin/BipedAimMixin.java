package net.skyhawk.client.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.skyhawk.client.SkyhawkFx;
import net.skyhawk.client.anim.SkyhawkAnimations;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 블래스터 연사 중: 두 팔을 시선 방향으로 나란히 뻗어 겨눈다 (쏠 때마다 그 팔만 살짝 튐). */
@Mixin(BipedEntityModel.class)
public abstract class BipedAimMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skyhawk$aim(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayerEntity p) || !SkyhawkAnimations.aiming(p)) return;
        BipedEntityModel<?> m = (BipedEntityModel<?>) (Object) this;
        float td = net.minecraft.client.MinecraftClient.getInstance().getTickDelta();
        boolean rightMain = p.getMainArm() == Arm.RIGHT;
        float rR = SkyhawkFx.recoil(p.getId(), rightMain ? 0 : 1, td), rL = SkyhawkFx.recoil(p.getId(), rightMain ? 1 : 0, td);
        float hp = m.head.pitch, hy = m.head.yaw;
        if (p.isFallFlying()) hp = 0;
        m.rightArm.pitch = -1.5708f + hp - rR * 0.28f;
        m.rightArm.yaw = hy - 0.1f;
        m.rightArm.roll = 0;
        m.leftArm.pitch = -1.5708f + hp - rL * 0.28f;
        m.leftArm.yaw = hy + 0.1f;
        m.leftArm.roll = 0;
    }
}
