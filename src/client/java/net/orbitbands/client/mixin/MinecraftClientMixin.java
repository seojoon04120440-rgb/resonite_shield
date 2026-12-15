package net.orbitbands.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.orbitbands.client.OrbitBandsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 고리를 들고 좌클릭을 꾹 누르면 연사가 나가므로, 그동안 블록이 캐지지 않게 막는다. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true, require = 0)
    private void orbitBands$noMining(boolean breaking, CallbackInfo ci) {
        MinecraftClient self = (MinecraftClient) (Object) this;
        if (self.player != null && OrbitBandsClient.leftClickFires(self.player)) {
            if (self.interactionManager != null) self.interactionManager.cancelBlockBreaking();
            ci.cancel();
        }
    }
}
