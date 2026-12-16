package net.grapple.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.grapple.GrappleConfig;
import net.grapple.api.GrappleModules;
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
 * 그래플 커프. 손에 들면 양 손목에 끼워진 모습으로 보인다 (1인칭·3인칭 모두).
 * 우클릭(꾹) = 스윙 / 지면 슬링샷, 좌클릭 = 결박·당기기·지퍼 당김, 근접 = 맨손보다 센 펀치.
 * 입력은 클라이언트에서 가로채 패킷으로 보낸다 (GrappleClient), 그래서 use() 는 아무 것도 하지 않는다.
 */
public class GrappleCuffsItem extends Item {
    private final Multimap<EntityAttribute, EntityAttributeModifier> attributes;

    public GrappleCuffsItem(Settings settings) {
        super(settings);
        attributes = ImmutableMultimap.<EntityAttribute, EntityAttributeModifier>builder()
                .put(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(ATTACK_DAMAGE_MODIFIER_ID, "Cuffs damage",
                        GrappleConfig.ATTACK_DAMAGE, EntityAttributeModifier.Operation.ADDITION))
                .put(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(ATTACK_SPEED_MODIFIER_ID, "Cuffs speed",
                        -1.2, EntityAttributeModifier.Operation.ADDITION))
                .build();
    }

    public static net.grapple.combat.CombatWebMode getMode(ItemStack s) {
        return net.grapple.combat.CombatWebMode.byIndex(s.hasNbt() ? s.getNbt().getInt("CombatMode") : 0);
    }

    public static void setMode(ItemStack s, net.grapple.combat.CombatWebMode m) {
        s.getOrCreateNbt().putInt("CombatMode", m.ordinal());
    }

    public static boolean isCuffs(ItemStack s) {
        return s.getItem() instanceof GrappleCuffsItem;
    }

    /** 주 손 또는 보조 손에 든 커프 (없으면 EMPTY) */
    public static ItemStack held(PlayerEntity p) {
        if (isCuffs(p.getMainHandStack())) return p.getMainHandStack();
        if (isCuffs(p.getOffHandStack())) return p.getOffHandStack();
        return ItemStack.EMPTY;
    }

    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? attributes : super.getAttributeModifiers(slot);
    }

    @Override
    public boolean canMine(net.minecraft.block.BlockState state, World world, net.minecraft.util.math.BlockPos pos, PlayerEntity miner) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.grapple.desc").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.grapple.mode", getMode(stack).displayName()).formatted(Formatting.GRAY));
        for (String k : new String[]{"swing", "reel", "sling", "strand", "combo", "mode", "combat"}) {
            tooltip.add(Text.translatable("tooltip.grapple.ctrl." + k).formatted(Formatting.DARK_AQUA));
        }
        net.minecraft.entity.player.PlayerEntity p = world != null && world.isClient ? clientPlayer() : null;
        if (p != null) {
            int n = GrappleModules.suitPieces(p);
            if (n >= 2) tooltip.add(Text.translatable(n >= 4 ? "tooltip.grapple.suit_full" : "tooltip.grapple.suit").formatted(Formatting.GOLD));
        }
    }

    /** 툴팁에서 슈트 연동 여부를 보여 주려고 현재 플레이어를 얻는다 (클라이언트 전용 훅, 서버에서는 null). */
    public static java.util.function.Supplier<PlayerEntity> CLIENT_PLAYER = () -> null;

    private static PlayerEntity clientPlayer() {
        return CLIENT_PLAYER.get();
    }
}
