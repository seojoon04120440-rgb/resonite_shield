package net.resonite.shield.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.resonite.shield.item.ResoniteShieldItem;

/**
 * 손, 인벤토리, 바닥, 액자에 보이는 방패. 모델 JSON 은 builtin/entity + 표시 변환만 갖고, 실제 모양은 {@link ShieldMesh}.
 * 던져서 날아가 있는 동안에는 손에 아무것도 그리지 않는다 (인벤토리 칸에는 그대로 보임).
 */
public class ResoniteShieldItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        boolean thrown = ResoniteShieldItem.isThrown(stack);
        if (thrown && mode != ModelTransformationMode.GUI && mode != ModelTransformationMode.FIXED) {
            return;
        }

        float time = 0f;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null) {
            time = client.world.getTime() + client.getTickDelta();
        }
        // 공명 코어가 천천히 숨 쉬듯 밝아졌다 어두워진다. 날아가 있는 동안(인벤토리 아이콘)은 흐리게.
        float glow = thrown ? 0.25f : 0.75f + 0.25f * MathHelper.sin(time * 0.12f);

        matrices.push();
        ShieldMesh.render(matrices, vertexConsumers, light, overlay, glow, true);
        matrices.pop();
    }
}
