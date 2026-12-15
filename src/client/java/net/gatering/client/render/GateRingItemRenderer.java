package net.gatering.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/** 손·인벤토리의 관문 반지. 천문반이 천천히 돌고 결정이 숨 쉬듯 빛난다. */
public class GateRingItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        m.push();
        m.translate(0.5, 0.42, 0.5);
        float s = 1.45f;
        m.scale(s, s, s);
        GateRingMesh.render(m, vcp, light, overlay, 0.75f + 0.25f * MathHelper.sin(t * 0.12f), t * 1.5f);
        m.pop();
    }
}
