package net.skyhawk.client.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.skyhawk.item.BlasterItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1인칭: 주 손에 블래스터, 보조 손이 비었으면 보조 손에도 한 정을 그린다 (쌍권총). */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemOffhandBlasterMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void skyhawk$twin(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item,
                              float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (hand != Hand.OFF_HAND || !item.isEmpty() || player.isInvisible()) return;
        ItemStack main = player.getMainHandStack();
        if (!BlasterItem.isBlaster(main)) return;
        ((HeldItemRendererSkyhawkInvoker) (Object) this).skyhawk$renderFirstPersonItem(player, tickDelta, pitch, hand, 0f, main, 0f, matrices, vertexConsumers, light);
        ci.cancel();
    }
}
