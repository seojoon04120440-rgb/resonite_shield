package net.skyhawk.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;
import net.skyhawk.logic.BlasterLogic;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 쌍연사 마이크로 블래스터: 주 손에 들면 양손에 한 정씩 쥔다 (보조 손이 비어 있을 때 왼손 총도 보임).
 * 우클릭을 누르고 있으면 좌우 번갈아 연사. 탄약·내구도 없음, 오래 쏘면 잠깐 과열될 뿐.
 */
public class BlasterItem extends Item {
    public BlasterItem(Settings settings) {
        super(settings);
    }

    public static boolean isBlaster(ItemStack s) {
        return s.getItem() instanceof BlasterItem;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(s);
        if (!world.isClient && BlasterLogic.overheated(user)) return TypedActionResult.fail(s);
        user.setCurrentHand(hand);
        return TypedActionResult.consume(s);
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remaining) {
        if (!world.isClient && user instanceof ServerPlayerEntity sp) BlasterLogic.fireTick(sp, getMaxUseTime(stack) - remaining);
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.skyhawk.blasters").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.skyhawk.blasters2").formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.skyhawk.blasters3").formatted(Formatting.GOLD));
    }
}
