package net.kraken.client.mixin;

import net.kraken.item.KrakenRigItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 리그를 주 손에 들거나 (등에 끼고 촉수를 편 채 빈손이면) 우클릭은 블록 사용 대신 집게, 촉수를 편 상태에선 좌클릭을 눌러도 블록을 캐지 않는다. */
@Mixin(MinecraftClient.class)
public abstract class KrakenInputMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void kraken$noItemUse(CallbackInfo ci) {
        if (player == null) return;
        if (KrakenRigItem.isRig(player.getMainHandStack()) || (player.getMainHandStack().isEmpty() && KrakenRigItem.deployed(player))) ci.cancel();
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void kraken$noMining(boolean breaking, CallbackInfo ci) {
        if (player == null) return;
        if (KrakenRigItem.isDeployed(player.getMainHandStack()) || (player.getMainHandStack().isEmpty() && KrakenRigItem.deployed(player))) ci.cancel();
    }
}
