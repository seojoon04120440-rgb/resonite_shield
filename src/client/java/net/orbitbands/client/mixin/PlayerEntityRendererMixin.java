package net.orbitbands.client.mixin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.orbitbands.client.render.WornBands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1인칭 맨팔(renderArm)에도 손목 고리를 그린다. */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {

    @Inject(method = "renderArm", at = @At("TAIL"), require = 0)
    private void orbitBands$bandsOnArm(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                       AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        boolean left = arm == ((PlayerEntityRenderer) (Object) this).getModel().leftArm;
        WornBands.renderOnArm(matrices, vertexConsumers, light, player, arm, left);
        net.gatering.client.render.GateRingWorn.renderOnArm(matrices, vertexConsumers, light, player, arm, left);
        net.tremor.client.render.GauntletWorn.renderOnArm(matrices, vertexConsumers, light, player, arm, left);
        net.grapple.client.render.CuffsWorn.renderOnArm(matrices, vertexConsumers, light, player, arm, left);
    }
}
