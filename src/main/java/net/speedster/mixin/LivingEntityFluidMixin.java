package net.speedster.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.speedster.logic.BlitzState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 수면 질주: 블리츠 중에는 물 위를 땅처럼 달린다 (웅크리면 가라앉음). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityFluidMixin {
    @Inject(method = "canWalkOnFluid", at = @At("HEAD"), cancellable = true)
    private void hero$waterRun(FluidState state, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity p && !p.isSneaking() && state.isIn(FluidTags.WATER) && BlitzState.isActive(p)) cir.setReturnValue(true);
    }
}
