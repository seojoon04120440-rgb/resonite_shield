package net.speedster.item;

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
import net.speedster.logic.SpeedsterHolder;
import net.speedster.logic.SpeedsterLogic;
import net.speedster.registry.SpeedsterSounds;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 스피드스터 혈청 (실험 주사기). 꾹 눌러 1.5초 투여 → 각성 연출 후 영구 능력.
 * 투여 중: 심장 박동이 점점 빨라짐(클라이언트). 끝나면 은빛 섬광·신경 스파크·잠깐의 느려짐.
 */
public class SerumItem extends Item {
    public SerumItem(Settings settings) {
        super(settings);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 30;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof SpeedsterHolder h && h.hero$isSpeedster()) {
            if (!world.isClient) user.sendMessage(Text.translatable("message.speedster.already"), true);
            return TypedActionResult.fail(user.getStackInHand(hand));
        }
        user.setCurrentHand(hand);
        if (!world.isClient) world.playSound(null, user.getX(), user.getY(), user.getZ(), SpeedsterSounds.INJECT,
                net.minecraft.sound.SoundCategory.PLAYERS, 0.9f, 1f);
        return TypedActionResult.consume(user.getStackInHand(hand));
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (!world.isClient && user instanceof ServerPlayerEntity p) {
            SpeedsterLogic.awaken(p);
            if (!p.getAbilities().creativeMode) stack.decrement(1);
        }
        return stack;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.speedster.serum").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.speedster.serum2").formatted(Formatting.AQUA));
    }
}
