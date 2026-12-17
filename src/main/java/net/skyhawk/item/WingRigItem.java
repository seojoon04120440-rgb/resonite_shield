package net.skyhawk.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.kraken.compat.AccessoryCompat;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Equipment;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import net.skyhawk.registry.SkyhawkSounds;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 스카이호크 기계 날개: 가슴 칸에 입거나 (겉옷처럼, 방어 5), 장신구 모드가 있으면 등(back) 칸에 낀다.
 * NBT "Deployed" = 날개를 편 상태 (C 키로 전환). 다른 플레이어에게도 장비 동기화로 그대로 보인다.
 */
public class WingRigItem extends Item implements Equipment {
    private static final UUID ARMOR_ID = UUID.fromString("7b2e9d41-3c5a-4f18-a6e2-19d0c4b8f5a3");
    private final Multimap<EntityAttribute, EntityAttributeModifier> attributes;

    public WingRigItem(Settings settings) {
        super(settings);
        attributes = ImmutableMultimap.<EntityAttribute, EntityAttributeModifier>builder()
                .put(EntityAttributes.GENERIC_ARMOR, new EntityAttributeModifier(ARMOR_ID, "Wing rig armor", 5, EntityAttributeModifier.Operation.ADDITION))
                .put(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, new EntityAttributeModifier(ARMOR_ID, "Wing rig toughness", 1, EntityAttributeModifier.Operation.ADDITION))
                .build();
    }

    private static final java.util.function.Predicate<ItemStack> IS = WingRigItem::isWings;

    public static boolean isWings(ItemStack s) {
        return s.getItem() instanceof WingRigItem;
    }

    /** 입은 날개 (가슴 칸 → 장신구 칸 순) */
    public static ItemStack worn(LivingEntity e) {
        ItemStack chest = e.getEquippedStack(EquipmentSlot.CHEST);
        if (isWings(chest)) return chest;
        return AccessoryCompat.find(e, IS).stack();
    }

    public static boolean wearing(LivingEntity e) {
        return !worn(e).isEmpty();
    }

    public static boolean isDeployed(ItemStack s) {
        return isWings(s) && s.hasNbt() && s.getNbt().getBoolean("Deployed");
    }

    public static boolean deployed(LivingEntity e) {
        return isDeployed(worn(e));
    }

    /** 펴기/접기: 가슴 칸은 그 자리에서, 장신구 칸은 고친 복사본을 다시 넣는다 (저장·동기화) */
    public static void setDeployed(PlayerEntity p, boolean v) {
        ItemStack chest = p.getEquippedStack(EquipmentSlot.CHEST);
        if (isWings(chest)) {
            chest.getOrCreateNbt().putBoolean("Deployed", v);
            return;
        }
        AccessoryCompat.Worn w = AccessoryCompat.find(p, IS);
        if (w.stack().isEmpty()) return;
        ItemStack copy = w.stack().copy();
        copy.getOrCreateNbt().putBoolean("Deployed", v);
        w.writer().accept(copy);
    }

    @Override
    public EquipmentSlot getSlotType() {
        return EquipmentSlot.CHEST;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SkyhawkSounds.EQUIP;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return equipAndSwap(this, world, user, hand);
    }

    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.CHEST ? attributes : super.getAttributeModifiers(slot);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.skyhawk.wings").formatted(Formatting.GRAY));
        for (String k : new String[]{"deploy", "takeoff", "glide", "boost", "turn", "hover", "dive", "guard", "fall", "slot"}) {
            tooltip.add(Text.translatable("tooltip.skyhawk.ctrl." + k).formatted(Formatting.AQUA));
        }
    }
}
