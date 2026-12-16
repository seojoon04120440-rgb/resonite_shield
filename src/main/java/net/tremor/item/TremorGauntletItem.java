package net.tremor.item;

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
import net.tremor.logic.TremorLogic;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 진동 건틀릿 (기본 / 오버클럭). 우클릭을 짧게 = 단발 블래스트, 꾹 = 1~3단계 차징 후 메가 쇼크.
 * 가까운 블록·땅을 향해 쏘면 반동으로 튕겨 나가고, 공중에서 아래로 쏘면 공중 강타.
 * 손에 드는 물건이 아니라 팔에 끼는 장비라, 손·1인칭 모습은 GauntletWorn 이 팔 위에 그린다.
 */
public class TremorGauntletItem extends Item {
    public final boolean overclocked;

    public TremorGauntletItem(boolean overclocked, Settings settings) {
        super(settings);
        this.overclocked = overclocked;
    }

    public static boolean isGauntlet(ItemStack s) {
        return s.getItem() instanceof TremorGauntletItem;
    }

    public static boolean isOverclocked(ItemStack s) {
        return s.getItem() instanceof TremorGauntletItem g && g.overclocked;
    }

    public static ItemStack held(LivingEntity e) {
        if (isGauntlet(e.getMainHandStack())) return e.getMainHandStack();
        if (isGauntlet(e.getOffHandStack())) return e.getOffHandStack();
        return ItemStack.EMPTY;
    }

    /** 당긴 시간 → 단계 (0 = 단발, 1~3 = 차징). */
    public static int stage(int heldTicks) {
        return Math.min(3, heldTicks / net.tremor.TremorConfig.STAGE_TICKS);   // 0.9초 전에 놓으면 단발
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 72000;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        user.setCurrentHand(hand);
        return TypedActionResult.consume(user.getStackInHand(hand));
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!world.isClient && user instanceof ServerPlayerEntity p) TremorLogic.chargeTick(p, stack, getMaxUseTime(stack) - remainingUseTicks);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!world.isClient && user instanceof ServerPlayerEntity p) TremorLogic.release(p, stack, getMaxUseTime(stack) - remainingUseTicks);
    }

    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        if (overclocked) tooltip.add(Text.translatable("tooltip.tremor.overclocked").formatted(Formatting.GOLD));
        for (String k : new String[]{"blast", "charge", "recoil", "slam", "punch"}) {
            tooltip.add(Text.translatable("tooltip.tremor.ctrl." + k).formatted(Formatting.DARK_GRAY));
        }
    }
}
