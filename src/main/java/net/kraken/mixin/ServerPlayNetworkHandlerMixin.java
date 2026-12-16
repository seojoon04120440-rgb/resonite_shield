package net.kraken.mixin;

import net.kraken.item.KrakenRigItem;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 촉수로 떠서 걷거나 벽을 탈 때, 그래플 줄에 매달렸을 때 "비행 금지" 서버(allow-flight=false)에서 쫓겨나지 않게
 * 공중에 떠 있는 시간 카운터를 0 으로 둔다.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow public ServerPlayerEntity player;
    @Shadow private int floatingTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void kraken$noFlyKick(CallbackInfo ci) {
        if (player == null) return;
        if (KrakenRigItem.deployed(player) || !net.grapple.item.GrappleCuffsItem.held(player).isEmpty()) floatingTicks = 0;
    }
}
