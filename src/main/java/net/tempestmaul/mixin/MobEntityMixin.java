package net.tempestmaul.mixin;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.tempestmaul.item.TempestMaulItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 좀비 같은 몹은 폭풍추를 주워 들 수 없다. */
@Mixin(MobEntity.class)
public abstract class MobEntityMixin {
    @Inject(method = "canPickupItem", at = @At("HEAD"), cancellable = true)
    private void tempestMaul$mobsCannotLift(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (TempestMaulItem.isMaul(stack)) cir.setReturnValue(false);
    }
}
