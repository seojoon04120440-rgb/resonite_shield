package net.speedster.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;

/** 인벤토리·손·바닥: 고글을 앞에서 본 모습. 머리에 쓴 모습은 GogglesFeature 가 그린다 (머리 슬롯 기본 렌더는 생략). */
public class GogglesItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        if (mode == ModelTransformationMode.HEAD) return;
        m.push();
        m.translate(0.5, 0.5, 0.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));
        float s = mode == ModelTransformationMode.GUI ? 1.7f : 1.3f;
        m.scale(s, -s, s);
        m.translate(0, 4.35 / 16.0, 3.6 / 16.0);
        GogglesMesh.render(m, vcp, light, false);
        m.pop();
    }
}
