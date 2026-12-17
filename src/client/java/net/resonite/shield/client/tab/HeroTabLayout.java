package net.resonite.shield.client.tab;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 영웅 무기고 크리에이티브 탭 분류: 장비마다 한 구역 + 마지막에 재료 구역.
 * 구역마다 한 줄을 비워 두고(화면에서는 그 줄에 배너를 그린다), 아이템은 구역별로 새 줄에서 시작한다.
 */
public final class HeroTabLayout {
    private HeroTabLayout() {}

    public static final int COLUMNS = 9;

    /** 위에서부터 보이는 순서 */
    public enum Section {
        SHIELD, BANDS, MAUL, GATE, TREMOR, GRAPPLE, KRAKEN, SPEEDSTER, SKYHAWK, MATERIALS;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "itemGroup.hero_arsenal.section." + id();
        }
    }

    public static List<Item> items(Section s) {
        return switch (s) {
            case SHIELD -> List.of(net.resonite.shield.registry.ModItems.RESONITE_SHIELD);
            case BANDS -> List.of(net.orbitbands.registry.ModItems.ORBIT_BANDS);
            case MAUL -> List.of(net.tempestmaul.registry.MaulItems.TEMPEST_MAUL);
            case GATE -> List.of(net.gatering.registry.GateItems.GATE_RING);
            case TREMOR -> List.of(net.tremor.registry.TremorItems.TREMOR_GAUNTLET, net.tremor.registry.TremorItems.OVERCLOCKED_GAUNTLET,
                    net.tremor.registry.TremorItems.EMBEDDED_GAUNTLET_ITEM);
            case GRAPPLE -> List.of(net.grapple.registry.GrappleItems.GRAPPLE_CUFFS);
            case KRAKEN -> List.of(net.kraken.registry.KrakenItems.KRAKEN_RIG, net.kraken.registry.KrakenItems.REINFORCED_KRAKEN_RIG);
            case SPEEDSTER -> List.of(net.speedster.registry.SpeedsterItems.SPEEDSTER_SERUM, net.speedster.registry.SpeedsterItems.SPEEDSTER_GOGGLES);
            case SKYHAWK -> List.of(net.skyhawk.registry.SkyhawkItems.SKYHAWK_WINGS, net.skyhawk.registry.SkyhawkItems.TWIN_BLASTERS,
                    net.skyhawk.registry.SkyhawkItems.WINGMAN_DRONE);
            // 재료: 장비 순서대로
            case MATERIALS -> List.of(
                    net.resonite.shield.registry.ModItems.RAW_RESONITE, net.resonite.shield.registry.ModItems.RESONITE_INGOT,
                    net.resonite.shield.registry.ModItems.RESONITE_SHEET,
                    net.orbitbands.registry.ModItems.EMBERITE_DUST, net.orbitbands.registry.ModItems.EMBERITE_INGOT,
                    net.orbitbands.registry.ModItems.EMBERITE_BAND,
                    net.tempestmaul.registry.MaulItems.STORM_DUST, net.tempestmaul.registry.MaulItems.STORMSTEEL_INGOT,
                    net.tempestmaul.registry.MaulItems.STORMSTEEL_PLATE,
                    net.gatering.registry.GateItems.SPARK_SHARD, net.gatering.registry.GateItems.MYSTIC_ALLOY_INGOT,
                    net.gatering.registry.GateItems.ASTRAL_PLATE,
                    net.tremor.registry.TremorItems.XENO_CORE_SHARD, net.tremor.registry.TremorItems.METEOR_CORE_ITEM,
                    net.grapple.registry.GrappleItems.TENSION_SPOOL, net.grapple.registry.GrappleItems.NANO_FIBER,
                    net.kraken.registry.KrakenItems.VERTEBRA_PLATE, net.kraken.registry.KrakenItems.KRAKEN_ARM,
                    net.speedster.registry.SpeedsterItems.SERUM_STABILIZER,
                    net.skyhawk.registry.SkyhawkItems.WING_BLADE, net.skyhawk.registry.SkyhawkItems.JET_THRUSTER);
        };
    }

    /** 어느 구역에도 없는 아이템(다른 모드가 탭에 넣은 것 등)은 재료 구역으로 본다. */
    public static Section sectionOf(Item item) {
        for (Section s : Section.values()) if (items(s).contains(item)) return s;
        return Section.MATERIALS;
    }

    /** 탭의 아이템을 화면 배치로 바꾼다. 빈 칸은 ItemStack.EMPTY, 완전히 빈 줄은 배너 줄뿐. 구역 안 순서는 위 목록 순서. */
    public static List<ItemStack> arrange(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (Section s : Section.values()) {
            List<Item> order = items(s);
            List<ItemStack> own = new ArrayList<>(stacks.stream().filter(st -> !st.isEmpty() && sectionOf(st.getItem()) == s).toList());
            if (own.isEmpty()) continue;
            own.sort((a, b) -> {
                int ia = order.indexOf(a.getItem()), ib = order.indexOf(b.getItem());
                return Integer.compare(ia < 0 ? 999 : ia, ib < 0 ? 999 : ib);
            });
            while (out.size() % COLUMNS != 0) out.add(ItemStack.EMPTY);
            for (int i = 0; i < COLUMNS; i++) out.add(ItemStack.EMPTY);
            out.addAll(own);
        }
        return out;
    }
}
