package net.skyhawk.client.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 날개 비행 중 몸 전체 자세 (겉날개 자세를 쓰지 않고 직접): 몸 가운데를 축으로
 * 진행 각만큼 앞으로 숙이고(활공 ≈ 수평, 급강하 = 머리부터), 선회 방향으로 옆으로 기울인다. 틱 사이 보간으로 부드럽게.
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerAttitudeMixin {
    @Inject(method = "setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFF)V",
            at = @At("TAIL"))
    private void skyhawk$attitude(AbstractClientPlayerEntity p, MatrixStack m, float age, float bodyYaw, float td, CallbackInfo ci) {
        if (p.isFallFlying() || p.isInSwimmingPose() || p.hasVehicle()) return;
        // 인벤토리 화면의 내 캐릭터 미리보기는 똑바로
        if (p == net.minecraft.client.MinecraftClient.getInstance().player && net.minecraft.client.MinecraftClient.getInstance().currentScreen != null) return;
        WingGeo.Pose q = WingPoses.pose(p, td);
        if (q == null || (Math.abs(q.tilt) < 0.3 && Math.abs(q.roll) < 0.3)) return;
        m.translate(0, 0.9, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) -q.roll));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) -q.tilt));
        m.translate(0, -0.9, 0);
    }
}
