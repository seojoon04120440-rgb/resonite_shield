package net.tempestmaul.mixin;

import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.logic.Worthy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 바닥에 떨어진 폭풍추는 주인만 주울 수 있다 (남에게는 너무 무겁다). */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Shadow public abstract ItemStack getStack();

    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void tempestMaul$onlyOwnerPicksUp(PlayerEntity player, CallbackInfo ci) {
        ItemStack s = getStack();
        if (!TempestMaulItem.isMaul(s) || Worthy.canWield(player, s)) return;
        ci.cancel();
        if (!player.getWorld().isClient && player.age % 40 == 0) {
            player.sendMessage(Text.translatable("message.tempest_maul.cannot_lift", TempestMaulItem.getOwnerName(s)).formatted(Formatting.RED), true);
        }
    }
}
