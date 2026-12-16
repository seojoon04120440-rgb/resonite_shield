package net.kraken.compat;

import net.kraken.item.KrakenRigItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 진단: 손·장신구 칸에서 리그를 어떻게 보고 있는지 줄 단위로 돌려준다 (/heroarsenal debug). */
public final class AccessoryDebug {
    private AccessoryDebug() {}

    public static List<String> report(PlayerEntity p) {
        List<String> out = new ArrayList<>();
        out.add("main=" + p.getMainHandStack().getItem() + " off=" + p.getOffHandStack().getItem());
        ItemStack held = KrakenRigItem.held(p);
        out.add("held=" + (held.isEmpty() ? "EMPTY" : held.getItem() + " nbt=" + held.getNbt()));
        try {
            Class<?> capI = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
            Object cap = capI.getMethod("get", net.minecraft.entity.LivingEntity.class).invoke(null, p);
            out.add("accessories cap=" + (cap == null ? "null" : cap.getClass().getSimpleName()));
            if (cap != null) {
                Map<?, ?> containers = (Map<?, ?>) capI.getMethod("getContainers").invoke(cap);
                Class<?> contI = Class.forName("io.wispforest.accessories.api.AccessoriesContainer");
                for (Map.Entry<?, ?> en : containers.entrySet()) {
                    Object c = en.getValue();
                    for (String kind : new String[]{"getAccessories", "getCosmeticAccessories"}) {
                        Object inv = contI.getMethod(kind).invoke(c);
                        if (inv instanceof net.minecraft.inventory.Inventory i) {
                            for (int k = 0; k < i.size(); k++) {
                                ItemStack s = i.getStack(k);
                                if (!s.isEmpty()) out.add(" slot " + en.getKey() + (kind.contains("Cosmetic") ? "(cosmetic)" : "") + "[" + k + "]=" + s.getItem());
                            }
                        }
                    }
                }
                Object first = capI.getMethod("getFirstEquipped", java.util.function.Predicate.class).invoke(cap, (java.util.function.Predicate<ItemStack>) KrakenRigItem::isRig);
                out.add("getFirstEquipped=" + first);
            }
        } catch (Throwable t) {
            out.add("accessories error: " + t);
            Throwable c = t.getCause();
            if (c != null) out.add(" cause: " + c);
        }
        out.add("trinkets available=" + TrinketsCompat.available());
        return out;
    }
}
