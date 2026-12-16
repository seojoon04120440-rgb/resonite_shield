package net.kraken.compat;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Curios(장신구) 선택 연동 — Fabric 포트(베타) 포함. 있으면 등(back) 슬롯에 낀 리그를 찾는다.
 * 컴파일 의존성 없이 리플렉션으로, 포트마다 조금씩 다른 반환형(Optional / LazyOptional, SlotResult / Pair)을 모두 받아 준다.
 * 실패하면 조용히 꺼진다. 슬롯·허용 아이템: data/curios/curios/slots/back.json, data/curios/curios/entities/hero_arsenal.json,
 * data/curios/tags/items/back.json
 */
public final class CuriosCompat {
    private CuriosCompat() {}

    private static boolean enabled = true;
    private static Method getInventory;

    public static ItemStack find(LivingEntity e, Predicate<ItemStack> pred) {
        if (!enabled) return ItemStack.EMPTY;
        try {
            if (getInventory == null) {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                Method m = null;
                for (String name : new String[]{"getCuriosInventory", "getCuriosHelper"}) {
                    try {
                        m = api.getMethod(name, LivingEntity.class);
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
                if (m == null) throw new IllegalStateException("no curios inventory getter");
                getInventory = m;
            }
            Object inv = unwrap(getInventory.invoke(null, e));
            if (inv == null) return ItemStack.EMPTY;
            for (String name : new String[]{"findFirstCurio", "findCurios"}) {
                Method fm;
                try {
                    fm = inv.getClass().getMethod(name, Predicate.class);
                } catch (NoSuchMethodException ex) {
                    continue;
                }
                Object r = unwrap(fm.invoke(inv, pred));
                ItemStack s = stackOf(r, pred);
                if (!s.isEmpty()) return s;
                if (r instanceof List<?> list) {
                    for (Object o : list) {
                        ItemStack si = stackOf(o, pred);
                        if (!si.isEmpty()) return si;
                    }
                }
            }
        } catch (ClassNotFoundException ex) {
            enabled = false;
        } catch (Throwable t) {
            enabled = false;
        }
        return ItemStack.EMPTY;
    }

    private static Object unwrap(Object o) throws Exception {
        if (o == null) return null;
        if (o instanceof Optional<?> opt) return opt.orElse(null);
        for (String name : new String[]{"resolve"}) {
            try {
                Method r = o.getClass().getMethod(name);
                return unwrap(r.invoke(o));
            } catch (NoSuchMethodException ignored) {
            }
        }
        return o;
    }

    private static ItemStack stackOf(Object o, Predicate<ItemStack> pred) throws Exception {
        if (o == null) return ItemStack.EMPTY;
        if (o instanceof ItemStack s) return pred.test(s) ? s : ItemStack.EMPTY;
        if (o instanceof net.minecraft.util.Pair<?, ?> pair && pair.getRight() instanceof ItemStack s) return pred.test(s) ? s : ItemStack.EMPTY;
        for (String name : new String[]{"stack", "getStack", "getRight"}) {
            try {
                Object v = o.getClass().getMethod(name).invoke(o);
                if (v instanceof ItemStack s && pred.test(s)) return s;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return ItemStack.EMPTY;
    }
}
