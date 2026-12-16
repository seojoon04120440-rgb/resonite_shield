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

    public static boolean isRig(ItemStack s) {
        return s.getItem() instanceof KrakenRigItem;
    }

    public static boolean isReinforced(ItemStack s) {
        return s.getItem() instanceof KrakenRigItem k && k.reinforced;
    }

    public static ItemStack held(PlayerEntity p) {
        if (isRig(p.getMainHandStack())) return p.getMainHandStack();
        if (isRig(p.getOffHandStack())) return p.getOffHandStack();
        ItemStack t = net.kraken.compat.TrinketsCompat.find(p, KrakenRigItem::isRig);
        if (!t.isEmpty()) return t;
        return net.kraken.compat.CuriosCompat.find(p, KrakenRigItem::isRig);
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
