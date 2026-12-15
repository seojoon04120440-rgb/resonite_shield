package net.orbitbands.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;
import net.orbitbands.BandsConfig;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.registry.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 궤도 고리 열 개 한 벌.
 * 상태는 아이템 NBT 에 둔다 → 다른 플레이어 화면에도 장비 동기화로 자동 전달된다.
 *  - Form  : 0 손목 착용, 1 공중 부유(등 뒤 궤도)
 *  - Tint  : 0 금빛(주황/금색), 1 푸른빛(각성)
 *  - Out   : 지금 날아가 있는 고리 수 (서버가 실제 엔티티 수로 계속 맞춘다)
 *  - ChargeStart : 일제 사격 충전을 시작한 월드 시간 (0 이면 충전 중 아님)
 *  - Slam  : 뇌격 강하 단계 (0 없음, 1 도약, 2 내리꽂기) — 다른 사람 화면의 연출용
 * 고리 엔티티는 아이템을 들고 가지 않으므로 복제·분실이 생기지 않는다.
 */
public class OrbitBandsItem extends Item {
    public static final String NBT_FORM = "Form";
    public static final String NBT_TINT = "Tint";
    public static final String NBT_OUT = "Out";
    public static final String NBT_CHARGE = "ChargeStart";
    public static final String NBT_SLAM = "Slam";
    public static final int SLAM_NONE = 0, SLAM_LEAP = 1, SLAM_DIVE = 2;

    public static final int FORM_WORN = 0, FORM_ORBIT = 1;
    public static final int TINT_EMBER = 0, TINT_AZURE = 1;

    public OrbitBandsItem(Settings settings) {
        super(settings);
    }

    // ───────────────────────── 상태 ─────────────────────────

    private static int getInt(ItemStack s, String key) {
        NbtCompound n = s.getNbt();
        return n == null ? 0 : n.getInt(key);
    }

    /** 값이 바뀔 때만 NBT 를 건드린다 (불필요한 장비 동기화 방지). 0 은 키를 지워서 저장한다. */
    private static void setInt(ItemStack s, String key, int v) {
        NbtCompound n = s.getNbt();
        if (v == 0) {
            if (n != null && n.contains(key)) {
                n.remove(key);
                if (n.isEmpty()) s.setNbt(null);
            }
        } else if (n == null || !n.contains(key) || n.getInt(key) != v) {
            s.getOrCreateNbt().putInt(key, v);
        }
    }

    public static int getForm(ItemStack s) { return getInt(s, NBT_FORM); }
    public static void setForm(ItemStack s, int v) { setInt(s, NBT_FORM, v); }
    public static int getTint(ItemStack s) { return getInt(s, NBT_TINT); }
    public static void setTint(ItemStack s, int v) { setInt(s, NBT_TINT, v); }
    public static int getOut(ItemStack s) { return Math.max(0, Math.min(BandsConfig.RING_COUNT, getInt(s, NBT_OUT))); }
    public static void setOut(ItemStack s, int v) { setInt(s, NBT_OUT, Math.max(0, Math.min(BandsConfig.RING_COUNT, v))); }
    public static int available(ItemStack s) { return BandsConfig.RING_COUNT - getOut(s); }
    public static int getSlam(ItemStack s) { return getInt(s, NBT_SLAM); }
    public static void setSlam(ItemStack s, int v) { setInt(s, NBT_SLAM, v); }
    public static boolean isAzure(ItemStack s) { return getTint(s) == TINT_AZURE; }

    public static long getChargeStart(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n == null ? 0L : n.getLong(NBT_CHARGE);
    }

    public static void setChargeStart(ItemStack s, long time) {
        if (time == 0L) {
            NbtCompound n = s.getNbt();
            if (n != null) {
                n.remove(NBT_CHARGE);
                if (n.isEmpty()) s.setNbt(null);
            }
        } else {
            s.getOrCreateNbt().putLong(NBT_CHARGE, time);
        }
    }

    public static boolean isBands(ItemStack s) {
        return s.isOf(ModItems.ORBIT_BANDS);
    }

    /** 이 생물이 들고 있는 궤도 고리 (주 손 우선). 없으면 빈 스택. */
    public static ItemStack held(LivingEntity e) {
        if (isBands(e.getMainHandStack())) return e.getMainHandStack();
        if (isBands(e.getOffHandStack())) return e.getOffHandStack();
        return ItemStack.EMPTY;
    }

    @Nullable
    public static Hand heldHand(LivingEntity e) {
        if (isBands(e.getMainHandStack())) return Hand.MAIN_HAND;
        if (isBands(e.getOffHandStack())) return Hand.OFF_HAND;
        return null;
    }

    /** 회전 방어 중인가. */
    public static boolean isGuarding(LivingEntity e) {
        return e.isUsingItem() && isBands(e.getActiveItem());
    }

    // ───────────────────────── 사용 (회전 방어) ─────────────────────────

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BLOCK;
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

    /** 서버: 날아간 고리 수를 실제 엔티티 수와 맞춘다 (사라진 고리는 자동으로 돌아온 것으로 처리). */
    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || world.getTime() % 5 != 0 || !(entity instanceof PlayerEntity player)) return;
        int out = BandsLogic.ringsOut(player);
        if (getOut(stack) != out) setOut(stack, out);
        if (getChargeStart(stack) != 0L && !BandsLogic.isCharging(player)) setChargeStart(stack, 0L);
        if (getSlam(stack) != SLAM_NONE && !BandsLogic.isSlamming(player)) setSlam(stack, SLAM_NONE);
    }

    // ───────────────────────── 툴팁 ─────────────────────────

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable(getForm(stack) == FORM_ORBIT ? "tooltip.orbit_bands.form.orbit" : "tooltip.orbit_bands.form.worn")
                .append(" · ")
                .append(Text.translatable(getTint(stack) == TINT_AZURE ? "tooltip.orbit_bands.tint.azure" : "tooltip.orbit_bands.tint.ember"))
                .formatted(getTint(stack) == TINT_AZURE ? Formatting.AQUA : Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.orbit_bands.rings", available(stack), BandsConfig.RING_COUNT).formatted(Formatting.GRAY));
        boolean azure = getTint(stack) == TINT_AZURE;
        String set = azure ? "azure" : "ember";
        tooltip.add(Text.translatable("tooltip.orbit_bands.set." + set).formatted(azure ? Formatting.AQUA : Formatting.GOLD));
        for (String k : new String[]{"fire", "guard", "volley", "whip"}) {
            tooltip.add(Text.translatable("tooltip.orbit_bands.ctrl." + set + "." + k).formatted(Formatting.DARK_GRAY));
        }
        for (String k : new String[]{"air", "form", "tint"}) {
            tooltip.add(Text.translatable("tooltip.orbit_bands.ctrl." + k).formatted(Formatting.DARK_GRAY));
        }
    }
}
