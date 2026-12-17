package net.kraken.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.kraken.KrakenConfig;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 크라켄 리그. 주 손이나 보조 손에 들거나, Trinkets 가 있으면 등(back) 장신구 슬롯에 끼면 하네스가 메이고 촉수가 보인다.
 * 등에 꼈을 때는 손이 자유롭다: 빈손이면 좌·우클릭이 촉수 조작, 다른 걸 들면 R·G·점프·벽 타기만.
 * NBT "Deployed" = 촉수 전개 상태 (R 로 전환, 장착한 다른 플레이어에게도 보임).
 * 입력은 클라이언트에서 가로채 패킷으로 보낸다 (KrakenController).
 */
public class KrakenRigItem extends Item {
    private final boolean reinforced;
    private final Multimap<EntityAttribute, EntityAttributeModifier> attributes;

    public KrakenRigItem(boolean reinforced, Settings settings) {
        super(settings);
        this.reinforced = reinforced;
        attributes = ImmutableMultimap.<EntityAttribute, EntityAttributeModifier>builder()
                .put(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(ATTACK_DAMAGE_MODIFIER_ID, "Rig damage",
                        KrakenConfig.ATTACK_DAMAGE, EntityAttributeModifier.Operation.ADDITION))
                .build();
    }

    private static final java.util.function.Predicate<ItemStack> IS = KrakenRigItem::isRig;

    public static boolean isRig(ItemStack s) {
        return s.getItem() instanceof KrakenRigItem;
    }

    public static boolean isReinforced(ItemStack s) {
        return s.getItem() instanceof KrakenRigItem k && k.reinforced;
    }

    public static ItemStack held(PlayerEntity p) {
        if (isRig(p.getMainHandStack())) return p.getMainHandStack();
        if (isRig(p.getOffHandStack())) return p.getOffHandStack();
        return net.kraken.compat.AccessoryCompat.find(p, IS).stack();
    }

    /** 전개 상태 바꾸기: 손에 든 건 그 자리에서, 장신구 칸에 낀 건 고친 복사본을 칸에 다시 넣는다 (저장·동기화되도록). */
    public static void setDeployed(PlayerEntity p, boolean v) {
        if (isRig(p.getMainHandStack())) {
            setDeployed(p.getMainHandStack(), v);
        } else if (isRig(p.getOffHandStack())) {
            setDeployed(p.getOffHandStack(), v);
        } else {
            net.kraken.compat.AccessoryCompat.Worn w = net.kraken.compat.AccessoryCompat.find(p, IS);
            if (w.stack().isEmpty()) return;
            ItemStack copy = w.stack().copy();
            setDeployed(copy, v);
            w.writer().accept(copy);
        }
    }

    /** 손이 아니라 장신구(등) 슬롯에 낀 상태인가 */
    public static boolean worn(PlayerEntity p) {
        return !isRig(p.getMainHandStack()) && !isRig(p.getOffHandStack()) && isRig(held(p));
    }

    public static boolean isDeployed(ItemStack s) {
        return isRig(s) && s.hasNbt() && s.getNbt().getBoolean("Deployed");
    }

    public static void setDeployed(ItemStack s, boolean v) {
        s.getOrCreateNbt().putBoolean("Deployed", v);
    }

    /** 이 플레이어가 촉수를 펼친 리그를 들고 있나 */
    public static boolean deployed(PlayerEntity p) {
        return isDeployed(held(p));
    }

    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? attributes : super.getAttributeModifiers(slot);
    }

    @Override
    public boolean canMine(net.minecraft.block.BlockState state, World world, net.minecraft.util.math.BlockPos pos, PlayerEntity miner) {
        return !isDeployed(miner.getMainHandStack());
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable(reinforced ? "tooltip.kraken.desc_reinforced" : "tooltip.kraken.desc").formatted(Formatting.GRAY));
        for (String k : new String[]{"deploy", "strike", "grab", "throw", "sweep", "move", "climb", "trinket"}) {
            tooltip.add(Text.translatable("tooltip.kraken.ctrl." + k).formatted(reinforced ? Formatting.GOLD : Formatting.DARK_AQUA));
        }
    }
}
