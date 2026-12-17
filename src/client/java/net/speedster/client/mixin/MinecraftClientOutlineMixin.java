package net.speedster.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.speedster.client.SpeedsterClientState;
import net.speedster.item.GogglesItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 고글을 쓰고 블리츠 중이면 멈춘 투사체·적의 윤곽이 보인다. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientOutlineMixin {
    @Inject(method = "hasOutline", at = @At("RETURN"), cancellable = true)
    private void hero$gogglesOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        MinecraftClient c = (MinecraftClient) (Object) this;
        if (c.player == null || !SpeedsterClientState.localActive() || !GogglesItem.wearing(c.player)) return;
        if ((entity instanceof ProjectileEntity || entity instanceof Monster) && entity.squaredDistanceTo(c.player) < 32 * 32) cir.setReturnValue(true);
    }
}
