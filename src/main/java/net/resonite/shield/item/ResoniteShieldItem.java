package net.resonite.shield.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;
import net.resonite.shield.entity.ResoniteShieldEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 레조나이트 방패.
 * <p>
 * 던져도 아이템은 인벤토리에 그대로 남고 "Thrown" 표시만 붙는다. 날아간 엔티티는 아이템을 들고 가지 않으므로
 * 복제나 분실이 생기지 않는다. 돌아오면 표시를 지운다. 엔티티가 사라졌는데 표시가 남아 있으면
 * {@link #inventoryTick} 이 스스로 지운다.
 */
public class ResoniteShieldItem extends Item {
    public static final String NBT_THROWN = "ResoniteThrown";
    public static final String NBT_ID = "ResoniteShieldId";
    public static final String NBT_TIME = "ResoniteThrownAt";

    public ResoniteShieldItem(Settings settings) {
        super(settings);
    }

    // ───────────────────────── 상태 헬퍼 ─────────────────────────

    public static boolean isThrown(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_THROWN);
    }

    public static void markThrown(ItemStack stack, UUID shieldId, long worldTime) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(NBT_THROWN, true);
        nbt.putUuid(NBT_ID, shieldId);
        nbt.putLong(NBT_TIME, worldTime);
    }

    public static void clearThrown(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;
        nbt.remove(NBT_THROWN);
        nbt.remove(NBT_ID);
        nbt.remove(NBT_TIME);
        if (nbt.isEmpty()) stack.setNbt(null);
    }

    @Nullable
    public static UUID getShieldId(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.containsUuid(NBT_ID) ? nbt.getUuid(NBT_ID) : null;
    }

    // ───────────────────────── 사용(방어) ─────────────────────────

    /** 던진 상태에서는 BLOCK 이 아니다. 대신 우클릭을 누르고 있으면 "캐치 대기" 가 되어 돌아오는 순간 즉시 방어로 이어진다. */
    @Override
    public UseAction getUseAction(ItemStack stack) {
        return isThrown(stack) ? UseAction.NONE : UseAction.BLOCK;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 72000;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /** NBT 가 바뀔 때마다 손의 아이템이 다시 올라오는 애니메이션을 막는다. (Fabric API FabricItem) */
    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    @Override
    public boolean allowContinuingBlockBreaking(PlayerEntity player, ItemStack oldStack, ItemStack newStack) {
        return true;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    // ───────────────────────── 자가 복구 ─────────────────────────

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || !(world instanceof ServerWorld serverWorld)) return;
        if (!isThrown(stack) || world.getTime() % 10 != 0) return;

        NbtCompound nbt = stack.getNbt();
        long thrownAt = nbt == null ? 0 : nbt.getLong(NBT_TIME);
        if (world.getTime() >= thrownAt && world.getTime() - thrownAt < 20) return; // 막 던진 직후는 건너뜀

        UUID id = getShieldId(stack);
        Entity flying = id == null ? null : serverWorld.getEntity(id);
        if (!(flying instanceof ResoniteShieldEntity shield) || !shield.isAlive() || shield.getOwner() != entity) {
            clearThrown(stack);
        }
    }

    // ───────────────────────── 툴팁 ─────────────────────────

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        if (isThrown(stack)) {
            tooltip.add(Text.translatable("tooltip.resonite_shield.in_flight").formatted(Formatting.AQUA));
        }
        tooltip.add(Text.translatable("tooltip.resonite_shield.guard").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.resonite_shield.throw").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.resonite_shield.bash").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.resonite_shield.recall").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.resonite_shield.catch").formatted(Formatting.DARK_AQUA));
        tooltip.add(Text.translatable("tooltip.resonite_shield.aim").formatted(Formatting.GOLD));
    }

    /** 이 엔티티가 지금 레조나이트 방패로 방어 자세인가 (던진 상태 제외). */
    public static boolean isGuarding(LivingEntity entity) {
        if (!entity.isUsingItem()) return false;
        ItemStack active = entity.getActiveItem();
        return active.getItem() instanceof ResoniteShieldItem && !isThrown(active);
    }
}
