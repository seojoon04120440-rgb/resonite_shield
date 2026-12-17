package net.speedster.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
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
import net.speedster.registry.SpeedsterSounds;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 스피드스터 방풍 고글: 머리 슬롯 장착 (우클릭으로 바로 씀). 쓰고 블리츠를 켜면 맞바람 방해 없음 + 최고 속도. */
public class GogglesItem extends Item implements Equipment {
    public GogglesItem(Settings settings) {
        super(settings);
    }

    public static boolean wearing(PlayerEntity p) {
        return p.getEquippedStack(EquipmentSlot.HEAD).getItem() instanceof GogglesItem;
    }

    @Override
    public EquipmentSlot getSlotType() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SpeedsterSounds.GOGGLES;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return equipAndSwap(this, world, user, hand);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.speedster.goggles").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.speedster.goggles2").formatted(Formatting.AQUA));
    }
}
