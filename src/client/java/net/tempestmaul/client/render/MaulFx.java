package net.tempestmaul.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.logic.MaulLogic;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * 폭풍추를 든 플레이어 주변 연출 (모든 플레이어, 월드 좌표).
 *  - 던지려고 당기는 중: 치켜든 망치 머리 주변으로 번개가 감기고, 몸 둘레로 정전기가 튄다
 *  - 망치 끌기 비행: 몸 뒤로 길게 늘어지는 푸른 리본 + 리본을 따라 달리는 번개, 앞으로 뻗은 망치에서 튀는 번개
 */
public final class MaulFx {
    private MaulFx() {}

    private static final float[] CORE = {0.42f, 0.78f, 1.0f};
    private static final float[] EDGE = {0.62f, 0.5f, 1.0f};
    private static final int TRAIL = 16;
    private static final Map<Integer, ArrayDeque<Vec3d>> HISTORY = new HashMap<>();

    /** 클라이언트 틱 끝: 비행 중인 플레이어의 몸 위치 기록. */
    public static void tick(AbstractClientPlayerEntity p) {
        ItemStack s = TempestMaulItem.held(p);
        if (s.isEmpty() || !TempestMaulItem.isFlying(s)) {
            ArrayDeque<Vec3d> h = HISTORY.get(p.getId());
            if (h != null) {
                if (!h.isEmpty()) h.removeLast();
                if (h.isEmpty()) HISTORY.remove(p.getId());
            }
            return;
        }
        ArrayDeque<Vec3d> h = HISTORY.computeIfAbsent(p.getId(), k -> new ArrayDeque<>());
        h.addFirst(p.getPos().add(0, p.getHeight() * 0.45, 0));
        while (h.size() > TRAIL) h.removeLast();
    }

    public static void prune(Set<Integer> alive) {
        HISTORY.keySet().retainAll(alive);
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || ctx.matrixStack() == null) return;
        float td = ctx.tickDelta();
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = client.getBufferBuilders().getEntityVertexConsumers();
        float time = client.world.getTime() + td;
        boolean any = false;

        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        for (AbstractClientPlayerEntity p : client.world.getPlayers()) {
            if (p.isInvisible() || p.isSpectator() || p.squaredDistanceTo(cam) > 128 * 128) continue;
            ItemStack s = TempestMaulItem.held(p);
            boolean firstPersonSelf = p == client.player && client.options.getPerspective().isFirstPerson();
            Vec3d shift = p.getLerpedPos(td).subtract(p.getPos());
            long seed = (long) (time / 2) * 131L + p.getId();

            // 비행 리본 (기록이 남아 있으면 비행이 끝난 뒤에도 꼬리가 줄어들며 사라진다)
            ArrayDeque<Vec3d> h = HISTORY.get(p.getId());
            if (h != null && h.size() >= 2 && !firstPersonSelf) {
                any = true;
                Vec3d prev = h.peekFirst().add(shift);
                int i = 0, n = h.size();
                Iterator<Vec3d> it = h.iterator();
                it.next();
                while (it.hasNext()) {
                    Vec3d q = it.next();
                    float fa = 1f - i / (float) n, fb = 1f - (i + 1) / (float) n;
                    Fx.strip(vc, mat, prev, q, cam, 0.45 * fa + 0.05, CORE, 0.4f * fa, 0.4f * fb);
                    Fx.strip(vc, mat, prev, q, cam, 0.12 * fa + 0.02, Fx.WHITE_HOT, 0.6f * fa, 0.6f * fb);
                    if (i < 8) Fx.lightning(vc, mat, prev, q, cam, 0.35, 0.025, Fx.WHITE_HOT, EDGE, 0.75f * fa, seed + i, 4);
                    prev = q;
                    i++;
                }
            }
            if (s.isEmpty() || TempestMaulItem.isThrown(s)) continue;

            Vec3d hand = MaulLogic.handPosition(p).add(shift);
            if (TempestMaulItem.isFlying(s)) {
                any = true;
                // 앞으로 뻗은 망치 머리 근처에서 튀는 번개
                Vec3d look = p.getRotationVec(td);
                Vec3d head = hand.add(look.multiply(1.1)).add(0, 0.55, 0);
                java.util.Random r = new java.util.Random(seed);
                for (int k = 0; k < 3; k++) {
                    Vec3d to = head.add((r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 1.6);
                    Fx.lightning(vc, mat, head, to, cam, 0.25, 0.025, Fx.WHITE_HOT, EDGE, 0.85f, seed * 3 + k, 4);
                }
                Fx.glowBall(vc, mat, head, cam, 0.6, CORE, 0.35f);
            } else if (p.isUsingItem() && TempestMaulItem.isMaul(p.getActiveItem())) {
                any = true;
                // 당길수록 커지는 정전기
                float charge = MathHelper.clamp(p.getItemUseTime() / 10f, 0f, 1f);
                Vec3d head = firstPersonSelf ? hand.add(0, 0.6, 0) : hand.add(0, 1.05, 0).subtract(p.getRotationVec(td).multiply(0.35));
                java.util.Random r = new java.util.Random(seed);
                int n = 2 + (int) (charge * 4);
                for (int k = 0; k < n; k++) {
                    Vec3d to = head.add((r.nextDouble() - 0.5) * (0.8 + charge), (r.nextDouble() - 0.5) * (0.8 + charge),
                            (r.nextDouble() - 0.5) * (0.8 + charge));
                    Fx.lightning(vc, mat, head, to, cam, 0.2, 0.02, Fx.WHITE_HOT, EDGE, 0.6f + 0.4f * charge, seed * 5 + k, 4);
                }
                if (!firstPersonSelf && charge > 0.6f) {
                    // 몸 둘레 정전기
                    Vec3d body = p.getLerpedPos(td).add(0, p.getHeight() * 0.5, 0);
                    for (int k = 0; k < 2; k++) {
                        Vec3d a = body.add((r.nextDouble() - 0.5) * 0.9, (r.nextDouble() - 0.5) * 1.6, (r.nextDouble() - 0.5) * 0.9);
                        Vec3d b = a.add((r.nextDouble() - 0.5) * 0.8, (r.nextDouble() - 0.5) * 0.8, (r.nextDouble() - 0.5) * 0.8);
                        Fx.lightning(vc, mat, a, b, cam, 0.15, 0.015, Fx.WHITE_HOT, EDGE, 0.7f, seed * 11 + k, 3);
                    }
                }
                Fx.glowBall(vc, mat, head, cam, 0.35 + 0.4 * charge, CORE, 0.3f + 0.3f * charge);
            }
        }
        m.pop();
        if (any) imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }
}
