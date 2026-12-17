package net.skyhawk.client.render;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 날개 도형 캐시.
 * 도형은 틱마다 많아야 한 번(틱 끝 자세)만 계산하고, 프레임 사이에는 지난 틱 도형과 꼭짓점 보간으로 부드럽게 그린다.
 * 자세가 그대로면(서 있기·일정한 활공) 아예 다시 계산하지 않는다. 등 팩·아이템은 한 번만 굽는다.
 */
public final class WingCache {
    private WingCache() {}

    private static final class E {
        long tick = Long.MIN_VALUE;
        boolean lod;
        GeoRender.Baked a, b;
        long[] ka, kb;
    }

    private static final Map<Integer, E> WINGS = new HashMap<>();
    private static GeoRender.Baked pack, packLod, item;
    /** 진단용: 이번 프레임까지 구운 횟수 */
    public static int builds;

    public static GeoRender.Baked pack(boolean lod) {
        if (lod) {
            if (packLod == null) packLod = GeoRender.bake(s -> WingGeo.pack(s, new WingGeo.Pose(), false));
            return packLod;
        }
        if (pack == null) pack = GeoRender.bake(s -> WingGeo.pack(s, new WingGeo.Pose(), true));
        return pack;
    }

    public static GeoRender.Baked item() {
        if (item == null) {
            WingGeo.Pose q = new WingGeo.Pose();
            item = GeoRender.bake(s -> WingGeo.all(s, q, false));
        }
        return item;
    }

    private static double r(double v, double steps) {
        return Math.round(v * steps) / steps;
    }

    private static WingGeo.Pose quant(WingGeo.Pose raw, boolean lod) {
        WingGeo.Pose q = new WingGeo.Pose();
        q.open = r(raw.open, 1000);
        q.ground = r(raw.ground, 400);
        q.walk = r(raw.walk, 400);
        q.glide = r(raw.glide, 400);
        q.hover = r(raw.hover, 400);
        q.dive = r(raw.dive, 400);
        q.guard = r(raw.guard, 400);
        q.boost = r(raw.boost, 400);
        q.bank = r(raw.bank, 400);
        q.flap = q.hover > 0 ? r(raw.flap, 100) : 0;
        q.speed = r(raw.speed, 50);
        q.time = q.speed > 0 ? Math.floor(raw.time) : 0;
        q.lod = lod;
        return q;
    }

    private static long[] key(WingGeo.Pose q) {
        return new long[]{Math.round(q.open * 1000), Math.round(q.ground * 400), Math.round(q.walk * 400), Math.round(q.glide * 400),
                Math.round(q.hover * 400), Math.round(q.dive * 400), Math.round(q.guard * 400), Math.round(q.boost * 400),
                Math.round(q.bank * 400), Math.round(q.flap * 100), Math.round(q.speed * 50), (long) q.time, q.lod ? 1 : 0};
    }

    private static GeoRender.Baked build(WingGeo.Pose q) {
        builds++;
        return GeoRender.bake(s -> {
            WingGeo.wing(s, 1, q);
            WingGeo.wing(s, -1, q);
        });
    }

    /** 이 플레이어의 날개를 지금 프레임 보간 위치로 그린다 (행렬은 몸통 px 좌표) */
    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p, float td, boolean lod) {
        long tick = p.getWorld().getTime();
        E e = WINGS.computeIfAbsent(p.getId(), k -> new E());
        if (e.tick != tick || e.lod != lod) {
            WingGeo.Pose pa = WingPoses.pose(p, 0f), pb = WingPoses.pose(p, 1f);
            if (pa == null || pb == null) return;
            WingGeo.Pose qa = quant(pa, lod), qb = quant(pb, lod);
            long[] ka = key(qa), kb = key(qb);
            boolean same = e.lod == lod;
            if (same && e.b != null && Arrays.equals(e.kb, ka)) {
                e.a = e.b;
                e.ka = e.kb;
            } else if (!same || e.a == null || !Arrays.equals(e.ka, ka)) {
                e.a = qa.open < 0.02 ? null : build(qa);
                e.ka = ka;
            }
            if (Arrays.equals(ka, kb)) {
                e.b = e.a;
                e.kb = ka;
            } else {
                e.b = qb.open < 0.02 ? null : build(qb);
                e.kb = kb;
            }
            e.tick = tick;
            e.lod = lod;
        }
        if (e.b == null) return;
        if (e.a == null) GeoRender.draw(m, vcp, light, OverlayTexture.DEFAULT_UV, e.b);
        else GeoRender.drawLerp(m, vcp, light, OverlayTexture.DEFAULT_UV, e.a, e.b, td);
    }

    public static void retain(Set<Integer> alive) {
        WINGS.keySet().retainAll(alive);
    }

    public static void clear() {
        WINGS.clear();
    }
}
