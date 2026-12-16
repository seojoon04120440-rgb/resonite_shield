package net.orbitbands.client.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.orbitbands.item.OrbitBandsItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1인칭: 고리를 든 손은 아이템 대신 맨팔을 그린다 (팔 위 고리는 PlayerEntityRendererMixin 이 그림).
 * 주 손에 고리를 들고 보조 손이 비어 있으면 보조 팔도 그려서 양손목의 고리가 다 보이게 한다.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void orbitBands$bareArms(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand,
                                     float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                     VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (player.isInvisible() || player.isUsingSpyglass()) return;
        // 고리·관문 반지·진동 건틀릿은 손에 끼는 것이라 1인칭에서 맨팔을 그리고 팔 위에 따로 그린다
        boolean bandsHere = OrbitBandsItem.isBands(item) || net.gatering.item.GateRingItem.isRing(item)
                || net.tremor.item.TremorGauntletItem.isGauntlet(item)
                || net.grapple.item.GrappleCuffsItem.isCuffs(item)
                || net.kraken.item.KrakenRigItem.isRig(item);
        boolean bareOffhand = hand == Hand.OFF_HAND && item.isEmpty() && (OrbitBandsItem.isBands(player.getMainHandStack())
                || net.grapple.item.GrappleCuffsItem.isCuffs(player.getMainHandStack()));
        if (!bandsHere && !bareOffhand) return;
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        matrices.push();
        ((HeldItemRendererInvoker) (Object) this).orbitBands$renderArmHoldingItem(matrices, vertexConsumers, light, equipProgress, swingProgress, arm);
        matrices.pop();
        ci.cancel();
    }
}
