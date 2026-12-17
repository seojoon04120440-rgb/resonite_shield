package net.speedster.client.mixin;

import net.minecraft.client.particle.ParticleManager;
import net.speedster.SpeedsterConfig;
import net.speedster.client.SpeedsterClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 시간이 멈춘 동안 불꽃·연기·파편 파티클도 20틱 중 1틱만 움직인다 (영상처럼 공중에 떠 있는 불길·유리 조각). */
@Mixin(ParticleManager.class)
public abstract class ParticleManagerMixin {
    @Unique
    private int hero$skip;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void hero$slowParticles(CallbackInfo ci) {
        if (!SpeedsterClientState.worldSlowed()) return;
        if (++hero$skip % SpeedsterConfig.SLOW_DIV != 0) ci.cancel();
    }
}
