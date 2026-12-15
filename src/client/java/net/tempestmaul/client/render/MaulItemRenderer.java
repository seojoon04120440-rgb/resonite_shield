package net.tempestmaul.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.tempestmaul.item.TempestMaulItem;

/**
 * 손·인벤토리·바닥·액자의 폭풍추. 모델 JSON 은 builtin/entity + 검(handheld)과 같은 표시 변환이라,
 * 여기서 망치를 16x16 칸 안에 검 그림처럼 대각선(왼쪽 아래 자루 → 오른쪽 위 머리)으로 눕혀 그린다.
 * 던져서 날아가 있는 동안 손에는 그리지 않는다 (인벤토리 칸에는 흐리게).
 */
public class MaulItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider vcp,
                       int light, int overlay) {
        boolean thrown = TempestMaulItem.isThrown(stack);
        boolean inHand = mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
        if (thrown && inHand) return;

        MinecraftClient client = MinecraftClient.getInstance();
        float time = client.world == null ? 0 : client.world.getTime() + client.getTickDelta();
        float glow = thrown ? 0.15f : 0.6f + 0.25f * MathHelper.sin(time * 0.15f);
        if (TempestMaulItem.isFlying(stack)) glow = 1.2f;
        if (inHand && client.player != null && client.player.isUsingItem() && TempestMaulItem.isMaul(client.player.getActiveItem())) {
            glow = 1.0f + 0.3f * MathHelper.sin(time * 0.9f); // 던지려고 당기는 중엔 룬이 끓어오른다
        }

        matrices.push();
        matrices.translate(3.4 / 16.0, 3.4 / 16.0, 8 / 16.0);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45f));
        float s = 0.9f;
        matrices.scale(s, s, s);
        MaulMesh.render(matrices, vcp, light, overlay, glow);
        matrices.pop();
    }
}
