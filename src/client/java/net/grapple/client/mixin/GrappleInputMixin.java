package net.grapple.client.mixin;

import net.grapple.item.GrappleCuffsItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 커프를 주 손에 들면: 우클릭은 블록 사용(문·상자 열기)·아이템 사용 대신 줄 쏘기,
 * 좌클릭을 누르고 있어도 블록을 캐지 않는다 (좌클릭 = 결박·지퍼 줄).
 */
@Mixin(MinecraftClient.class)
public abstract class GrappleInputMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void grapple$noItemUse(CallbackInfo ci) {
        if (player != null && GrappleCuffsItem.isCuffs(player.getMainHandStack())) ci.cancel();
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void grapple$noMining(boolean breaking, CallbackInfo ci) {
        if (player != null && GrappleCuffsItem.isCuffs(player.getMainHandStack())) ci.cancel();
    }
}
