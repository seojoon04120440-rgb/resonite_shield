package net.skyhawk.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import net.skyhawk.client.geo.WingGeo;

/** 아이템: 날개를 활짝 편 비행 팩을 등 쪽에서 본 모습 (손·땅·액자에서도 같은 3D). */
public class WingItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        WingGeo.Pose pose = new WingGeo.Pose();
        pose.open = 1;
        pose.ground = 1;
        boolean gui = mode == ModelTransformationMode.GUI;
        m.push();
        m.translate(0.5, 0.5, 0.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
        float s = gui ? 1 / 70f : 1 / 52f;
        m.scale(s, -s, s);
        m.translate(0, -4.5, -4);
        GeoRender.draw(m, vcp, light, overlay, sk -> WingGeo.all(sk, pose, false));
        m.pop();
    }
}
