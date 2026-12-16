package net.kraken.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Trinkets(장신구 슬롯) 선택 연동. Trinkets 가 깔려 있으면 등(chest/back) 슬롯에 낀 리그를 찾는다.
 * 컴파일 의존성 없이 리플렉션으로 부른다 (Trinkets 가 없으면 아무 일도 하지 않음).
 * 슬롯 정의·허용 아이템은 데이터 파일: data/trinkets/slots/chest/back.json, data/trinkets/tags/items/chest/back.json,
 * data/trinkets/entities/hero_arsenal.json
 */
public final class TrinketsCompat {
    private TrinketsCompat() {}

    private static boolean enabled = FabricLoader.getInstance().isModLoaded("trinkets");
    private static Method getComponent;

    public static boolean available() {
        return enabled;
    }

    public static ItemStack find(LivingEntity e, Predicate<ItemStack> pred) {
        if (!enabled) return ItemStack.EMPTY;
        try {
            if (getComponent == null) {
                Class<?> api = Class.forName("dev.emi.trinkets.api.TrinketsApi");
                getComponent = api.getMethod("getTrinketComponent", LivingEntity.class);
            }
            Optional<?> opt = (Optional<?>) getComponent.invoke(null, e);
            if (opt == null || opt.isEmpty()) return ItemStack.EMPTY;
            Object comp = opt.get();
            Method getEquipped = Class.forName("dev.emi.trinkets.api.TrinketComponent").getMethod("getEquipped", Predicate.class);
            List<?> list = (List<?>) getEquipped.invoke(comp, pred);
            for (Object o : list) {
                if (o instanceof net.minecraft.util.Pair<?, ?> pair && pair.getRight() instanceof ItemStack s && pred.test(s)) return s;
            }
        } catch (Throwable t) {
            enabled = false;
        }
        return ItemStack.EMPTY;
    }
}
