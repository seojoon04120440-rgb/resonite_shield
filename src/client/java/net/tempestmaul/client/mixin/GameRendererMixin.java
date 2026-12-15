package net.tempestmaul.client.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.tempestmaul.client.render.CameraShake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 시점 기울이기(맞았을 때 흔들림) 자리에 폭풍추 화면 흔들림을 더한다. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"))
    private void tempestMaul$shake(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        CameraShake.apply(matrices, tickDelta);
    }
}
