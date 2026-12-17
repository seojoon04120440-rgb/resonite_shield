package net.skyhawk.client.render;

import net.skyhawk.client.geo.WingGeo;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 날개 도형 캐시: 자세 값을 잘게 반올림해서(눈에 안 보이는 차이) 같으면 지난 프레임에 구운 도형을 그대로 쓴다.
 * 서 있거나 일정하게 활공하는 동안엔 날개를 다시 계산하지 않는다. 등 팩은 자세와 무관해 한 번만 굽는다.
 */
public final class WingCache {
    private WingCache() {}

    private record E(long[] key, GeoRender.Baked baked) {}

    private static final Map<Integer, E> WINGS = new HashMap<>();
    private static GeoRender.Baked pack, packLod, item;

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

    /** 이 자세의 날개 도형 (key 단위 캐시, 플레이어마다 한 칸) */
    public static GeoRender.Baked wings(int id, WingGeo.Pose raw, boolean lod) {
        WingGeo.Pose q = new WingGeo.Pose();
        q.open = r(raw.open, 400);
        q.ground = r(raw.ground, 100);
        q.walk = r(raw.walk, 100);
        q.glide = r(raw.glide, 100);
        q.hover = r(raw.hover, 100);
        q.dive = r(raw.dive, 100);
        q.guard = r(raw.guard, 100);
        q.boost = r(raw.boost, 100);
        q.bank = r(raw.bank, 100);
        q.flap = q.hover > 0 ? r(raw.flap, 20) : 0;
        q.speed = r(raw.speed, 20);
        q.time = q.speed > 0 ? Math.floor(raw.time) : 0;
        q.lod = lod;
        long[] key = {Math.round(q.open * 400), Math.round(q.ground * 100), Math.round(q.walk * 100), Math.round(q.glide * 100),
                Math.round(q.hover * 100), Math.round(q.dive * 100), Math.round(q.guard * 100), Math.round(q.boost * 100),
                Math.round(q.bank * 100), Math.round(q.flap * 20), Math.round(q.speed * 20), (long) q.time, lod ? 1 : 0};
        E e = WINGS.get(id);
        if (e != null && Arrays.equals(e.key, key)) return e.baked;
        GeoRender.Baked b = GeoRender.bake(s -> {
            WingGeo.wing(s, 1, q);
            WingGeo.wing(s, -1, q);
        });
        WINGS.put(id, new E(key, b));
        return b;
    }

    public static void retain(Set<Integer> alive) {
        WINGS.keySet().retainAll(alive);
    }

    public static void clear() {
        WINGS.clear();
    }
}
