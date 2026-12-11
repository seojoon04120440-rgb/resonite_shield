package net.resonite.shield.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.resonite.shield.item.ResoniteShieldItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {

    /** 도끼에 맞아도 레조나이트 방패는 풀리지 않는다. */
    @Inject(method = "disableShield", at = @At("HEAD"), cancellable = true)
    private void resonite$unbreakableGuard(boolean sprinting, CallbackInfo ci) {
        if (ResoniteShieldItem.isGuarding((PlayerEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
