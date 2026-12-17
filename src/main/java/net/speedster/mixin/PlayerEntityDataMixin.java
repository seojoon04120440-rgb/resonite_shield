package net.speedster.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.speedster.logic.SpeedsterHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 스피드스터 각성 여부를 플레이어 NBT 에 영구 저장 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityDataMixin implements SpeedsterHolder {
    @Unique
    private boolean hero$speedster;

    @Override
    public boolean hero$isSpeedster() {
        return hero$speedster;
    }

    @Override
    public void hero$setSpeedster(boolean value) {
        hero$speedster = value;
    }

    @Inject(method = "writeCustomDataToNbt", at = @At("TAIL"))
    private void hero$write(NbtCompound nbt, CallbackInfo ci) {
        nbt.putBoolean("HeroArsenalSpeedster", hero$speedster);
    }

    @Inject(method = "readCustomDataFromNbt", at = @At("TAIL"))
    private void hero$read(NbtCompound nbt, CallbackInfo ci) {
        hero$speedster = nbt.getBoolean("HeroArsenalSpeedster");
    }
}
