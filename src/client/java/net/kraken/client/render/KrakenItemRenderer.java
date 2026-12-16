package net.kraken.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.kraken.item.KrakenRigItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** 인벤토리·바닥·액자: 하네스에서 4개 촉수가 나선으로 말려 나온 모습. 손에 든 모습은 등 하네스 + 월드 촉수가 대신한다. */
public class KrakenItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    private static final Vec3d[][] CURLS = new Vec3d[4][];

    static {
        for (int i = 0; i < 4; i++) {
            int n = 18;
            Vec3d[] pts = new Vec3d[n];
            double sx = (i % 2 == 0) ? 1 : -1, sy = i < 2 ? 1 : -1;
            for (int j = 0; j < n; j++) {
                double t = j / (n - 1.0);
                double ang = t * Math.PI * 1.6;
                double rad = 0.42 * (1 - t * 0.55);
                pts[j] = new Vec3d(sx * (0.12 + Math.sin(ang) * rad), sy * (0.1 + (1 - Math.cos(ang)) * rad * 0.8), 0.05 + t * 0.12);
            }
            CURLS[i] = pts;
        }
    }

    private static final float[] EYE = {1.0f, 0.16f, 0.1f};
    private static final float[] EYE_R = {0.3f, 0.85f, 1.0f};

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        if (mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) return;
        boolean rf = KrakenRigItem.isReinforced(stack);
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        m.push();
        m.translate(0.5, 0.5, 0.5);
        if (mode != ModelTransformationMode.GUI) m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * 2f));
        for (int i = 0; i < 4; i++) {
            TentacleMesh.chain(m, vcp, CURLS[i], 0.06, 0.035, p -> light, 0, rf, 0.5f, i, rf ? EYE_R : EYE);
        }
        m.push();
        m.translate(0, 0.3, -0.12);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180));
        m.scale(0.55f, 0.55f, 0.55f);
        TentacleMesh.harness(m, vcp, light, rf);
        m.pop();
        m.pop();
    }
}
