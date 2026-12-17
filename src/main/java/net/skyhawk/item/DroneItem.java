package net.skyhawk.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import net.skyhawk.logic.DroneLogic;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 윙맨 드론: 우클릭(또는 M 키)으로 띄우고, 다시 누르면 불러들인다. 아이템은 그대로 남는다. */
public class DroneItem extends Item {
    public DroneItem(Settings settings) {
        super(settings);
    }

    public static boolean isDrone(ItemStack s) {
        return s.getItem() instanceof DroneItem;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) DroneLogic.toggle(sp);
        user.getItemCooldownManager().set(this, 10);
        return TypedActionResult.success(s, world.isClient);
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.skyhawk.drone").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.skyhawk.drone2").formatted(Formatting.RED));
    }
}
