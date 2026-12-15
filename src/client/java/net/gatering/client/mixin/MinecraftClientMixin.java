package net.gatering.client.mixin;

import net.gatering.item.GateRingItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 반지를 주 손에 들고 좌클릭을 누르고 있어도 블록을 캐지 않는다 (좌클릭 = 포털 깎기). */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void gateRing$noMining(boolean breaking, CallbackInfo ci) {
        if (player != null && GateRingItem.isRing(player.getMainHandStack())) ci.cancel();
    }
}
