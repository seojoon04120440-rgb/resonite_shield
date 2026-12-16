package net.grapple.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

/** 인벤토리·바닥·액자: 커프 한 쌍을 비스듬히 겹쳐 놓는다. 손에 낀 모습은 CuffsWorn 이 팔에 그린다. */
public class CuffsItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        if (mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) return;
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        float spin = mode == ModelTransformationMode.GUI ? 0f : t * 0.05f;
        for (int i = 0; i < 2; i++) {
            m.push();
            m.translate(0.5 + (i == 0 ? -0.17 : 0.17), 0.5 + (i == 0 ? 0.06 : -0.06), 0.5);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(i == 0 ? -28f : 152f));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i == 0 ? 25f : -25f));
            m.translate(0, -7.75 / 16.0, 0);
            float s = 1.25f;
            m.scale(s, s, s);
            CuffMesh.render(m, vcp, light, overlay, i == 1, spin, 0.6f);
            m.pop();
        }
    }
}
