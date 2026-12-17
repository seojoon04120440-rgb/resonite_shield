package net.skyhawk.client.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.client.FlightController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 내 플레이어가 날개를 펴고 공중에 있으면 바닐라 이동 대신 날개 비행 물리. */
@Mixin(PlayerEntity.class)
public abstract class PlayerTravelMixin {
    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3d skyhawk$guardSlow(Vec3d movementInput) {
        return FlightController.groundInput((PlayerEntity) (Object) this, movementInput);
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void skyhawk$fly(Vec3d movementInput, CallbackInfo ci) {
        if (FlightController.travel((PlayerEntity) (Object) this)) ci.cancel();
    }
}
