package net.tremor.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.tremor.TremorConfig;
import net.tremor.item.TremorGauntletItem;
import org.joml.Matrix4f;

/**
 * 건틀릿을 팔에 낀 모습 (3인칭 FeatureRenderer + 1인칭 맨팔 위, PlayerEntityRendererMixin 에서 호출).
 * 방사기 앞에는 늘 은은한 진동 고리가 퍼지고, 차징 중이면 단계마다 고리가 늘고 빨라지며 아크가 튄다.
 */
public class GauntletWorn extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public static final float[] CYAN = {0.62f, 0.92f, 1.0f};
    public static final float[] BLUE = {0.35f, 0.6f, 1.0f};
    public static final float[] GOLD = {1.0f, 0.76f, 0.28f};

    public GauntletWorn(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        renderOnArm(m, vcp, light, p, getContextModel().rightArm, false);
        renderOnArm(m, vcp, light, p, getContextModel().leftArm, true);
    }

    private static ItemStack onArm(AbstractClientPlayerEntity p, boolean leftArm) {
        Hand hand = (leftArm ? Arm.LEFT : Arm.RIGHT) == p.getMainArm() ? Hand.MAIN_HAND : Hand.OFF_HAND;
        ItemStack s = p.getStackInHand(hand);
        return TremorGauntletItem.isGauntlet(s) ? s : ItemStack.EMPTY;
    }

    public static void renderOnArm(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                                   ModelPart arm, boolean leftArm) {
        if (p.isInvisible()) return;
        ItemStack s = onArm(p, leftArm);
        if (s.isEmpty()) return;
        boolean oc = TremorGauntletItem.isOverclocked(s);
        boolean slim = "slim".equals(p.getModel());
        boolean armor = !p.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        float cx = (slim ? 0.5f : 1.0f) * (leftArm ? 1f : -1f);
        MinecraftClient c = MinecraftClient.getInstance();
        float t = c.world == null ? 0 : c.world.getTime() + c.getTickDelta();
        int held = p.isUsingItem() && p.getActiveItem() == s ? p.getItemUseTime() : -1;
        int stage = held < 0 ? -1 : TremorGauntletItem.stage(held);

        m.push();
        arm.rotate(m);
        m.translate(cx / 16f, 0, 0);
        float k = (slim ? 0.85f : 1f) * (armor ? 1.08f : 1f);
        m.scale(k, 1, k);
        float glow = 0.6f + 0.25f * MathHelper.sin(t * 0.2f) + (stage > 0 ? stage * 0.2f : 0);
        GauntletMesh.render(m, vcp, light, OverlayTexture.DEFAULT_UV, !leftArm, oc ? GOLD : CYAN, glow);

        // 방사기 앞 진동 고리
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Vec3d axis = new Vec3d(0, 1, 0);
        int rings = stage < 0 ? 2 : 3 + stage * 2;
        float speed = stage < 0 ? 0.05f : 0.12f + stage * 0.07f;
        for (int i = 0; i < rings; i++) {
            float ph = (t * speed + i / (float) rings) % 1f;
            double r = (2.6 + ph * (3.5 + Math.max(0, stage) * 1.5)) / 16.0;
            double y = (12.2 + ph * (3 + Math.max(0, stage) * 2)) / 16.0;
            float a = (1f - ph) * (stage < 0 ? 0.25f : 0.5f);
            Fx.softRing(vc, mat, new Vec3d(0, y, 0), axis, r, 0.25 / 16.0, oc && (i & 1) == 1 ? GOLD : (oc ? BLUE : CYAN), a, 24, 0);
        }
        if (stage >= 1) {
            long seed = (long) (t / 2) * 37 + p.getId();
            Vec3d tip = new Vec3d(0, 12.0 / 16.0, 0);
            java.util.Random r = new java.util.Random(seed);
            for (int i = 0; i < stage * 2; i++) {
                Vec3d to = tip.add((r.nextDouble() - 0.5) * 0.6, r.nextDouble() * 0.4, (r.nextDouble() - 0.5) * 0.6);
                Fx.lightning(vc, mat, tip, to, null, 0.06, 0.012, Fx.WHITE_HOT, oc && (i & 1) == 0 ? GOLD : BLUE, 0.9f, seed + i, 4);
            }
        }
        m.pop();
    }
}
