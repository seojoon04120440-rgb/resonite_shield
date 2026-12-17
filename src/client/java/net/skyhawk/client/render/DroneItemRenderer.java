package net.skyhawk.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.skyhawk.client.geo.DroneGeo;

/** 드론 아이템: 접힌 채 손에 든 작은 드론 (팬이 천천히 돈다). */
public class DroneItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        var w = MinecraftClient.getInstance().world;
        double t = w == null ? 0 : w.getTime() + MinecraftClient.getInstance().getTickDelta();
        m.push();
        m.translate(0.5, 0.5, 0.5);
        float s = mode == ModelTransformationMode.GUI ? 1 / 13f : 1 / 16f;
        m.scale(s, s, s);
        GeoRender.draw(m, vcp, light, overlay, DroneRenderer.body());
        GeoRender.draw(m, vcp, light, overlay, sk -> DroneGeo.moving(sk, t * 0.15, 1));
        m.pop();
    }
}
