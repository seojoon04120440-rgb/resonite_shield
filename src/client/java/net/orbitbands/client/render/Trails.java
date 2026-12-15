package net.orbitbands.client.render;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 손목 고리가 움직일 때 뒤로 휘날리는 빛 꼬리 (영상에서 말 달릴 때 팔에서 흩날리는 빛).
 * 매 틱 양 손목 위치를 기록해 두고, 빨리 움직인 구간만 밝게 그린다.
 *  - 금빛: 넓고 부드러운 불꽃 띠 (끝으로 갈수록 노랗게)
 *  - 푸른빛: 가는 띠 + 그 위를 따라 지직거리는 번개
 */
public final class Trails {
    private Trails() {}

    private static final int LEN = 10;
    private static final Map<Integer, ArrayDeque<Vec3d[]>> HISTORY = new HashMap<>();

    /** 클라이언트 틱 끝에서 플레이어마다 부른다. */
    public static void tick(AbstractClientPlayerEntity p) {
        ItemStack s = OrbitBandsItem.held(p);
        if (s.isEmpty() || p.isInvisible()) {
            HISTORY.remove(p.getId());
            return;
        }
        ArrayDeque<Vec3d[]> h = HISTORY.computeIfAbsent(p.getId(), k -> new ArrayDeque<>());
        h.addFirst(new Vec3d[]{BandsLogic.handPosition(p, false), BandsLogic.handPosition(p, true)});
        while (h.size() > LEN) h.removeLast();
    }

    public static void prune(java.util.Set<Integer> alive) {
        HISTORY.keySet().retainAll(alive);
    }

    public static void render(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                              float td, float time, int tint, boolean worn) {
        ArrayDeque<Vec3d[]> h = HISTORY.get(p.getId());
        if (h == null || h.size() < 3) return;
        boolean azure = tint == OrbitBandsItem.TINT_AZURE;
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        int arms = worn ? 2 : 1;
        for (int arm = 0; arm < arms; arm++) {
            Vec3d[] pts = new Vec3d[h.size() + 1];
            // 첫 점: 최신 기록을 지금 렌더 위치만큼 옮긴 것 (몸 이동 보간)
            pts[0] = h.peekFirst()[arm].add(p.getLerpedPos(td).subtract(p.getPos()));
            int i = 1;
            Iterator<Vec3d[]> it = h.iterator();
            while (it.hasNext()) pts[i++] = it.next()[arm];
            int n = pts.length;
            for (int k = 0; k < n - 1; k++) {
                Vec3d a = pts[k], b = pts[k + 1];
                double speed = a.distanceTo(b);
                float strength = (float) MathHelper.clamp((speed - 0.04) / 0.22, 0.0, 1.0);   // 걷기만 해도 보이게
                if (strength <= 0.01f) continue;
                float fa = (1f - k / (float) (n - 1)), fb = (1f - (k + 1) / (float) (n - 1));
                if (azure) {
                    Fx.strip(vc, mat, a, b, cam, 0.16 * fa + 0.03, core, 0.75f * fa * strength, 0.75f * fb * strength);
                } else {
                    float[] c = new float[]{MathHelper.lerp(1f - fa, core[0], edge[0]), MathHelper.lerp(1f - fa, core[1], edge[1]),
                            MathHelper.lerp(1f - fa, core[2], edge[2])};
                    Fx.strip(vc, mat, a, b, cam, 0.3 * fa + 0.05, c, 0.7f * fa * strength, 0.7f * fb * strength);
                }
            }
            if (azure) {
                // 꼬리를 따라 달리는 번개 (빨리 움직일 때만)
                double total = 0;
                for (int k = 0; k < Math.min(5, n - 1); k++) total += pts[k].distanceTo(pts[k + 1]);
                if (total > 0.4) {
                    long seed = (long) (time / 2) * 53L + p.getId() * 7L + arm;
                    for (int k = 0; k < Math.min(5, n - 1); k++) {
                        Fx.lightning(vc, mat, pts[k], pts[k + 1], cam, 0.18, 0.025, Fx.WHITE_HOT, edge,
                                0.8f * (1f - k / 5f), seed + k, 3);
                    }
                }
            }
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }
}
