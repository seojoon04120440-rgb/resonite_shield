package net.skyhawk.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import net.skyhawk.item.BlasterItem;

/** 3인칭: 주 손에 블래스터를 들고 보조 손이 비었으면 보조 손에도 한 정 (쌍권총). */
public class OffhandBlasterFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public OffhandBlasterFeature(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        ItemStack main = p.getMainHandStack();
        if (!BlasterItem.isBlaster(main) || !p.getOffHandStack().isEmpty() || p.isInvisible()) return;
        Arm arm = p.getMainArm().getOpposite();
        boolean left = arm == Arm.LEFT;
        m.push();
        getContextModel().setArmAngle(arm, m);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180f));
        m.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
        MinecraftClient.getInstance().getEntityRenderDispatcher().getHeldItemRenderer().renderItem(p, main,
                left ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND, left, m, vcp, light);
        m.pop();
    }
}
