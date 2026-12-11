package net.resonite.shield.client.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.resonite.shield.client.anim.FirstPersonFx;
import net.resonite.shield.item.ResoniteShieldItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1인칭에서 방패를 그리기 전에 배시·캐치 움직임을 더한다. 대상을 못 찾아도 게임은 그대로 켜진다(require = 0). */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Unique
    private int resonite$pushed;

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), require = 0)
    private void resonite$before(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                 float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                 VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (!(item.getItem() instanceof ResoniteShieldItem)) return;
        matrices.push();
        resonite$pushed++;
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        FirstPersonFx.apply(matrices, arm == Arm.RIGHT, tickDelta);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 0)
    private void resonite$after(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (resonite$pushed > 0 && item.getItem() instanceof ResoniteShieldItem) {
            resonite$pushed--;
            matrices.pop();
        }
    }
}
