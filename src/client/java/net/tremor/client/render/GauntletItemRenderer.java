package net.tremor.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.tremor.item.TremorGauntletItem;

/** 인벤토리·바닥·액자의 건틀릿. 손에 낀 모습은 GauntletWorn 이 팔에 그린다. */
public class GauntletItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        if (mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) return;
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        boolean oc = TremorGauntletItem.isOverclocked(stack);
        m.push();
        m.translate(0.5, 0.5, 0.5);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-40f));
        m.translate(0, -7.8 / 16.0, 0);
        float s = 1.05f;
        m.scale(s, s, s);
        GauntletMesh.render(m, vcp, light, overlay, false, oc ? GauntletWorn.GOLD : GauntletWorn.CYAN, 0.7f + 0.2f * MathHelper.sin(t * 0.2f));
        m.pop();
    }
}
