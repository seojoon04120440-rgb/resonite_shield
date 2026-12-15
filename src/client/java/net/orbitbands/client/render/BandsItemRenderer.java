package net.orbitbands.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.Targets;

/**
 * 인벤토리·바닥·액자에서는 세 고리가 엇갈려 겹친 모습.
 * 손에 들었을 때(1·3인칭)는 아무것도 그리지 않는다 — 고리는 팔(손목)이나 몸 주위에 그려진다.
 */
public class BandsItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider vcp,
                       int light, int overlay) {
        if (mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND || mode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND || mode == ModelTransformationMode.HEAD) {
            return;
        }
        float[] rgb = Targets.core(OrbitBandsItem.getTint(stack));
        float time = MinecraftClient.getInstance().world == null ? 0 : MinecraftClient.getInstance().world.getTime()
                + MinecraftClient.getInstance().getTickDelta();
        float glow = 0.7f + 0.2f * (float) Math.sin(time * 0.12);

        matrices.push();
        matrices.translate(0.5, 0.5, 0.5);
        float[][] tilt = {{0f, 0f, 0.0f}, {62f, 20f, -0.06f}, {-62f, -20f, 0.06f}};
        for (float[] t : tilt) {
            matrices.push();
            matrices.translate(0, t[2], 0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t[0]));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t[1]));
            matrices.scale(0.36f, 0.36f, 0.36f);
            RingMesh.render(matrices, vcp, light, rgb, glow, 40);
            matrices.pop();
        }
        matrices.pop();
    }
}
