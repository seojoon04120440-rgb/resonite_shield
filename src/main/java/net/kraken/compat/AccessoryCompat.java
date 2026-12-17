package net.kraken.compat;

import net.minecraft.entity.LivingEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 장신구 슬롯 연동 통합: Accessories(wisp-forest, Trinkets/Curios 호환 레이어 포함) → Trinkets → Curios 순서로 찾는다.
 * 찾은 아이템과 함께 "그 칸에 다시 써 넣는 함수"를 돌려준다: 장신구 칸은 아이템을 그 자리에서 고치면
 * 저장·동기화가 안 되는 경우가 있어서(전개 상태가 안 바뀌던 원인), 고친 복사본을 칸에 다시 넣어야 한다.
 * 컴파일 의존성 없이 리플렉션. 각 모드 자체 메서드 이름만 이름으로 부르고, 마인크래프트 메서드는 직접 호출한다.
 */
public final class AccessoryCompat {
    private AccessoryCompat() {}

    public record Worn(ItemStack stack, Consumer<ItemStack> writer) {
        public static final Worn NONE = new Worn(ItemStack.EMPTY, s -> { });
    }

    private static boolean accessories = true, trinkets = true;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("hero_arsenal/kraken");

    private static void fail(String what, Throwable t) {
        if (t instanceof ClassNotFoundException) return;
        LOG.warn("[크라켄 리그] {} 장신구 연동 실패 — 이 경로는 끕니다", what, t);
    }
    private static Method accGet, accFirst, entryStack, entryRef, refSet;

    /**
     * 같은 틱 안의 반복 조회는 캐시 (렌더·이동·서버 틱이 틱마다 여러 번 부르는데 매번 리플렉션이라 무거움).
     * 클라이언트·서버 스레드가 따로 쓰므로 맵도 따로. 칸에 다시 써 넣으면 그 엔티티 캐시를 지운다.
     */
    private record Cached(int age, Predicate<ItemStack> pred, Worn worn) {}
    private static final java.util.Map<LivingEntity, java.util.List<Cached>> CACHE_C = new java.util.WeakHashMap<>(), CACHE_S = new java.util.WeakHashMap<>();

    private static java.util.Map<LivingEntity, java.util.List<Cached>> cache(LivingEntity e) {
        return e.getWorld().isClient ? CACHE_C : CACHE_S;
    }

    public static void invalidate(LivingEntity e) {
        cache(e).remove(e);
    }

    public static Worn find(LivingEntity e, Predicate<ItemStack> pred) {
        var map = cache(e);
        var list = map.get(e);
        if (list != null) {
            for (Cached c : list) if (c.age == e.age && c.pred == pred) return c.worn;
            if (!list.isEmpty() && list.get(0).age != e.age) list.clear();
        } else {
            list = new java.util.ArrayList<>(2);
            map.put(e, list);
        }
        Worn w = findUncached(e, pred);
        Worn wrapped = w.stack().isEmpty() ? w : new Worn(w.stack(), n -> {
            invalidate(e);
            w.writer().accept(n);
        });
        list.add(new Cached(e.age, pred, wrapped));
        return wrapped;
    }

    private static Worn findUncached(LivingEntity e, Predicate<ItemStack> pred) {
        Worn w = accessories(e, pred);
        if (!w.stack().isEmpty()) return w;
        w = trinkets(e, pred);
        if (!w.stack().isEmpty()) return w;
        ItemStack c = CuriosCompat.find(e, pred);
        if (!c.isEmpty()) {
            ItemStack ref = c;
            return new Worn(c, n -> ref.setNbt(n.getNbt() == null ? null : n.getNbt().copy()));
        }
        return Worn.NONE;
    }

    private static Worn accessories(LivingEntity e, Predicate<ItemStack> pred) {
        if (!accessories) return Worn.NONE;
        try {
            if (accGet == null) {
                // 구현 클래스가 아니라 공개 인터페이스·레코드에서 메서드를 얻는다 (접근 오류 방지)
                Class<?> capI = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
                Class<?> entryC = Class.forName("io.wispforest.accessories.api.slot.SlotEntryReference");
                Class<?> refI = Class.forName("io.wispforest.accessories.api.slot.SlotReference");
                accFirst = capI.getMethod("getFirstEquipped", Predicate.class);
                entryStack = entryC.getMethod("stack");
                entryRef = entryC.getMethod("reference");
                refSet = refI.getMethod("setStack", ItemStack.class);
                accGet = capI.getMethod("get", LivingEntity.class);
            }
            Object cap = accGet.invoke(null, e);
            if (cap == null) return Worn.NONE;
            Object entry = accFirst.invoke(cap, pred);
            if (entry == null) return Worn.NONE;
            ItemStack s = (ItemStack) entryStack.invoke(entry);
            Object ref = entryRef.invoke(entry);
            Method set = refSet;
            if (s == null || !pred.test(s)) return Worn.NONE;
            return new Worn(s, n -> {
                try {
                    set.invoke(ref, n);
                } catch (Throwable t) {
                    s.setNbt(n.getNbt());
                }
            });
        } catch (Throwable t) {
            accessories = false;
            fail("Accessories", t);
        }
        return Worn.NONE;
    }

    private static Worn trinkets(LivingEntity e, Predicate<ItemStack> pred) {
        if (!trinkets || !TrinketsCompat.available()) return Worn.NONE;
        try {
            Class<?> api = Class.forName("dev.emi.trinkets.api.TrinketsApi");
            Optional<?> opt = (Optional<?>) api.getMethod("getTrinketComponent", LivingEntity.class).invoke(null, e);
            if (opt == null || opt.isEmpty()) return Worn.NONE;
            Object comp = opt.get();
            List<?> list = (List<?>) Class.forName("dev.emi.trinkets.api.TrinketComponent").getMethod("getEquipped", Predicate.class).invoke(comp, pred);
            for (Object o : list) {
                if (!(o instanceof net.minecraft.util.Pair<?, ?> pair) || !(pair.getRight() instanceof ItemStack s) || !pred.test(s)) continue;
                Object ref = pair.getLeft();
                Class<?> refC = Class.forName("dev.emi.trinkets.api.SlotReference");
                Object inv = refC.getMethod("inventory").invoke(ref);
                int index = (Integer) refC.getMethod("index").invoke(ref);
                return new Worn(s, n -> {
                    if (inv instanceof Inventory i) i.setStack(index, n);
                    else s.setNbt(n.getNbt());
                });
            }
        } catch (Throwable t) {
            trinkets = false;
            fail("Trinkets", t);
        }
        return Worn.NONE;
    }
}
