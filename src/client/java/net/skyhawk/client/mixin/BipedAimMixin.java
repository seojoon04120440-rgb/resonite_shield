package net.skyhawk.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.skyhawk.client.SkyhawkFx;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.anim.SkyhawkAnimations;
import net.skyhawk.client.geo.WingGeo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 날개 비행 중 몸을 숙이면 머리는 그만큼 들어 앞을 보게 하고,
 * 블래스터 연사 중엔 두 팔을 시선 방향으로 나란히 뻗어 겨눈다 (쏠 때마다 그 팔만 살짝 튐).
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedAimMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skyhawk$aim(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof AbstractClientPlayerEntity p)) return;
        BipedEntityModel<?> m = (BipedEntityModel<?>) (Object) this;
        float td = MinecraftClient.getInstance().getTickDelta();
        WingGeo.Pose q = WingPoses.pose(p, td);
        boolean preview = p == MinecraftClient.getInstance().player && MinecraftClient.getInstance().currentScreen != null;
        if (q != null && q.tilt > 1 && !p.isFallFlying() && !preview) {
            m.head.pitch = MathHelper.clamp(m.head.pitch - (float) Math.toRadians(q.tilt) * 0.85f, -2.6f, 1.2f);
            m.hat.copyTransform(m.head);
        }
        if (!SkyhawkAnimations.aiming(p)) return;
        boolean rightMain = p.getMainArm() == Arm.RIGHT;
        float rR = SkyhawkFx.recoil(p.getId(), rightMain ? 0 : 1, td), rL = SkyhawkFx.recoil(p.getId(), rightMain ? 1 : 0, td);
        float hp = m.head.pitch, hy = m.head.yaw;
        m.rightArm.pitch = -1.5708f + hp - rR * 0.28f;
        m.rightArm.yaw = hy - 0.1f;
        m.rightArm.roll = 0;
        m.leftArm.pitch = -1.5708f + hp - rL * 0.28f;
        m.leftArm.yaw = hy + 0.1f;
        m.leftArm.roll = 0;
    }
}
