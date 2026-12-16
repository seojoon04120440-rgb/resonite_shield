package net.grapple.api;

import net.grapple.GrappleMod;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 모듈 등록소. 기본으로 "나노테크 슈트" 모듈 하나가 들어 있다:
 * 아이템 태그 {@code hero_arsenal:nanotech_suit} 에 든 갑옷을 2벌 이상 입으면 켜지고, 4벌이면 더 세진다.
 * 지금은 태그가 비어 있으니, 슈트 아이템을 만들면 그 태그에 넣기만 하면 바로 연동된다.
 */
public final class GrappleModules {
    private GrappleModules() {}

    public static final TagKey<Item> NANOTECH_SUIT = TagKey.of(RegistryKeys.ITEM, GrappleMod.id("nanotech_suit"));

    private static final Map<Identifier, GrappleModule> MODULES = new LinkedHashMap<>();

    public static void register(Identifier id, GrappleModule module) {
        MODULES.put(id, module);
    }

    public static Map<Identifier, GrappleModule> all() {
        return Collections.unmodifiableMap(MODULES);
    }

    public static List<GrappleModule> active(PlayerEntity p) {
        List<GrappleModule> out = new ArrayList<>(2);
        for (GrappleModule m : MODULES.values()) if (m.isActive(p)) out.add(m);
        return out;
    }

    public static GrappleStats stats(PlayerEntity p) {
        GrappleStats s = GrappleStats.base();
        for (GrappleModule m : MODULES.values()) if (m.isActive(p)) m.modify(p, s);
        return s;
    }

    public static void forEachActive(PlayerEntity p, Consumer<GrappleModule> f) {
        for (GrappleModule m : MODULES.values()) if (m.isActive(p)) f.accept(m);
    }

    public static int suitPieces(PlayerEntity p) {
        int n = 0;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getEquippedStack(s).isIn(NANOTECH_SUIT)) n++;
        }
        return n;
    }

    public static void init() {
        register(GrappleMod.id("nanotech_suit"), new GrappleModule() {
            @Override
            public boolean isActive(PlayerEntity player) {
                return suitPieces(player) >= 2;
            }

            @Override
            public void modify(PlayerEntity player, GrappleStats s) {
                boolean full = suitPieces(player) >= 4;
                s.range *= full ? 1.35 : 1.15;
                s.strandRange *= full ? 1.3 : 1.1;
                s.swingPower *= full ? 1.3 : 1.12;
                s.reelSpeed *= full ? 1.4 : 1.15;
                s.maxSpeed *= full ? 1.2 : 1.08;
                s.slingPower *= full ? 1.2 : 1.08;
                s.zipSpeed *= full ? 1.3 : 1.1;
                s.bindTicks += full ? 40 : 15;
                s.punchBonus += full ? 3f : 1f;
                s.maxCombo += full ? 2 : 1;
                s.assistWiden = full ? 1.6 : 1.25;
                s.lineColor = full ? new float[]{1.0f, 0.82f, 0.4f} : new float[]{0.95f, 0.9f, 0.8f};
            }
        });
    }
}
