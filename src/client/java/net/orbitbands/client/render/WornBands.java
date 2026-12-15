package net.orbitbands.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.Targets;

/**
 * 손목 착용 상태: 양쪽 전완부에 고리가 다섯 개씩 감긴다 (날아간 만큼 빠짐).
 * 3인칭은 FeatureRenderer, 1인칭 팔은 PlayerEntityRendererMixin 이 같은 함수를 부른다.
 */
public class WornBands extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    /** 팔 길이 방향(px) 위치. 아래쪽 전완부에 1px 간격. */
    private static final float[] SLOTS_Y = {5.4f, 6.4f, 7.4f, 8.4f, 9.4f};

    public WornBands(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        PlayerEntityModel<AbstractClientPlayerEntity> model = getContextModel();
        renderOnArm(matrices, vcp, light, player, model.rightArm, false);
        renderOnArm(matrices, vcp, light, player, model.leftArm, true);
    }

    /** 이 팔에 감긴 고리 수. 오른팔이 먼저 채워진다. */
    public static int countOnArm(ItemStack stack, boolean leftArm) {
        int avail = OrbitBandsItem.available(stack);
        int right = (avail + 1) / 2;
        return leftArm ? avail - right : right;
    }

    public static boolean showWorn(AbstractClientPlayerEntity p, ItemStack stack) {
        if (stack.isEmpty() || OrbitBandsItem.getForm(stack) != OrbitBandsItem.FORM_WORN) return false;
        if (OrbitBandsItem.isGuarding(p)) return false;            // 고리가 방어진으로 나가 있다
        return !FormationRenderer.isCharging(p, stack);              // 일제 사격 진형으로 나가 있다
    }

    /**
     * 팔에 감긴 고리 사이의 기운 (영상 클로즈업처럼).
     *  - 푸른빛: 고리와 고리 사이를 번개가 잇고, 바깥으로 가는 번개 가지가 튄다 (2틱마다 모양 바뀜)
     *  - 금빛: 고리 가장자리에서 불씨 같은 가는 빛이 피어올랐다 꺼진다
     * 좌표는 팔 모델 좌표 (블록 단위, +Y 가 손 쪽).
     */
    private static void crackle(MatrixStack matrices, VertexConsumerProvider vcp, AbstractClientPlayerEntity player, int n,
                                float cx, float radius, int tint, float time, boolean leftArm) {
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        net.minecraft.client.render.VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        org.joml.Matrix4f mat = matrices.peek().getPositionMatrix();
        long seed = (long) (time / 2) * 97L + player.getId() * 13L + (leftArm ? 5 : 0);
        java.util.Random r = new java.util.Random(seed);
        double rad = radius * 1.05;
        if (tint == OrbitBandsItem.TINT_AZURE) {
            for (int i = 0; i < n - 1; i++) {
                double a0 = r.nextDouble() * Math.PI * 2, a1 = a0 + (r.nextDouble() - 0.5) * 2.0;
                net.minecraft.util.math.Vec3d p0 = new net.minecraft.util.math.Vec3d(cx + Math.cos(a0) * rad, SLOTS_Y[i] / 16f, Math.sin(a0) * rad);
                net.minecraft.util.math.Vec3d p1 = new net.minecraft.util.math.Vec3d(cx + Math.cos(a1) * rad, SLOTS_Y[i + 1] / 16f, Math.sin(a1) * rad);
                Fx.lightning(vc, mat, p0, p1, null, 0.03, 0.006, Fx.WHITE_HOT, edge, 0.95f, seed + i, 3);
            }
            int branches = 1 + r.nextInt(3);
            for (int k = 0; k < branches && n > 0; k++) {
                int i = r.nextInt(n);
                double a = r.nextDouble() * Math.PI * 2;
                net.minecraft.util.math.Vec3d p0 = new net.minecraft.util.math.Vec3d(cx + Math.cos(a) * rad, SLOTS_Y[i] / 16f, Math.sin(a) * rad);
                double out = 0.12 + r.nextDouble() * 0.22;
                net.minecraft.util.math.Vec3d p1 = p0.add(Math.cos(a) * out, (r.nextDouble() - 0.3) * 0.25, Math.sin(a) * out);
                Fx.lightning(vc, mat, p0, p1, null, 0.04, 0.005, Fx.WHITE_HOT, edge, 0.85f, seed * 3 + k, 3);
            }
        } else {
            for (int k = 0; k < 3 && n > 0; k++) {
                int i = r.nextInt(n);
                double a = r.nextDouble() * Math.PI * 2;
                float life = (float) ((time * 0.25 + k * 0.33) % 1.0);
                net.minecraft.util.math.Vec3d p0 = new net.minecraft.util.math.Vec3d(cx + Math.cos(a) * rad, SLOTS_Y[i] / 16f, Math.sin(a) * rad);
                // 팔 좌표에서 -Y 가 어깨 쪽 → 어깨 쪽 + 바깥으로 피어오름
                net.minecraft.util.math.Vec3d p1 = p0.add(Math.cos(a) * 0.08, -0.1 - 0.12 * life, Math.sin(a) * 0.08);
                Fx.crossStrip(vc, mat, p0, p1, 0.02, edge, 0.7f * (1f - life), 0f);
                Fx.crossStrip(vc, mat, p0, p1, 0.007, core, 0.9f * (1f - life), 0f);
            }
        }
    }

    public static void renderOnArm(MatrixStack matrices, VertexConsumerProvider vcp, int light,
                                   AbstractClientPlayerEntity player, ModelPart arm, boolean leftArm) {
        if (player.isInvisible()) return;
        ItemStack stack = OrbitBandsItem.held(player);
        if (!showWorn(player, stack)) return;
        int n = Math.min(SLOTS_Y.length, countOnArm(stack, leftArm));
        if (n <= 0) return;

        boolean slim = "slim".equals(player.getModel());
        boolean armor = !player.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        float cx = (slim ? 0.5f : 1.0f) * (leftArm ? 1f : -1f);
        float radiusPx = armor ? 3.35f : (slim ? 2.6f : 2.95f);
        int tint = OrbitBandsItem.getTint(stack);
        float[] rgb = Targets.core(tint);
        float time = MinecraftClient.getInstance().world == null ? 0 : MinecraftClient.getInstance().world.getTime();

        matrices.push();
        arm.rotate(matrices);
        for (int i = 0; i < n; i++) {
            matrices.push();
            matrices.translate(cx / 16f, SLOTS_Y[i] / 16f, 0f);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));
            // 고리마다 살짝 다른 각도로 비틀어 문양이 엇갈려 보이게
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(i * 36f + time * 0.6f * (i % 2 == 0 ? 1 : -1)));
            float s = radiusPx / 16f;
            matrices.scale(s, s, s);
            float pulse = 0.55f + 0.2f * (float) Math.sin(time * 0.15 + i * 0.9);
            RingMesh.render(matrices, vcp, light, rgb, pulse, 24);
            matrices.pop();
        }
        crackle(matrices, vcp, player, n, cx / 16f, radiusPx / 16f, tint, time, leftArm);
        matrices.pop();
    }
}
