package net.skyhawk.mixin;

import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.skyhawk.item.WingRigItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 날개를 편 채 떠 있을 때 "비행 금지" 서버에서 쫓겨나지 않게 공중 시간 카운터를 0 으로. */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerSkyhawkMixin {
    @Shadow public ServerPlayerEntity player;
    @Shadow private int floatingTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void skyhawk$noFlyKick(CallbackInfo ci) {
        if (player != null && WingRigItem.deployed(player)) floatingTicks = 0;
    }
}
