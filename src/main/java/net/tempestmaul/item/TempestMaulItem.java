package net.tempestmaul.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.entity.MaulEntity;
import net.tempestmaul.logic.MaulLogic;
import net.tempestmaul.logic.Worthy;
import net.tempestmaul.registry.MaulItems;
import net.tempestmaul.registry.MaulSounds;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 폭풍추 본체.
 * 상태는 아이템 NBT 에 둔다 (장비 동기화로 다른 사람 화면에도 전달):
 *  - MaulOwner / MaulOwnerName : 주인 각인. 비어 있으면 처음 손에 넣은 플레이어가 주인이 된다
 *  - MaulThrown / MaulEntity / MaulThrownAt : 던져서 날아가 있거나 박혀 있음 (아이템은 인벤토리에 남는다 → 복제·분실 없음)
 *  - MaulFly : 망치 끌기 비행 중 (3인칭 자세·연출용)
 */
public class TempestMaulItem extends Item {
    public static final String NBT_OWNER = "MaulOwner";
    public static final String NBT_OWNER_NAME = "MaulOwnerName";
    public static final String NBT_THROWN = "MaulThrown";
    public static final String NBT_ENTITY = "MaulEntity";
    public static final String NBT_THROWN_AT = "MaulThrownAt";
    public static final String NBT_FLY = "MaulFly";

    private final Multimap<EntityAttribute, EntityAttributeModifier> modifiers;

    public TempestMaulItem(Settings settings) {
        super(settings);
        ImmutableMultimap.Builder<EntityAttribute, EntityAttributeModifier> b = ImmutableMultimap.builder();
        b.put(EntityAttributes.GENERIC_ATTACK_DAMAGE, new EntityAttributeModifier(ATTACK_DAMAGE_MODIFIER_ID, "Maul damage",
                MaulConfig.ATTACK_DAMAGE_BONUS, EntityAttributeModifier.Operation.ADDITION));
        b.put(EntityAttributes.GENERIC_ATTACK_SPEED, new EntityAttributeModifier(ATTACK_SPEED_MODIFIER_ID, "Maul speed",
                MaulConfig.ATTACK_SPEED, EntityAttributeModifier.Operation.ADDITION));
        this.modifiers = b.build();
    }

    // ───────────────────────── NBT ─────────────────────────

    public static boolean isMaul(ItemStack s) {
        return s.isOf(MaulItems.TEMPEST_MAUL);
    }

    /** 이 생물이 들고 있는 폭풍추 (주 손 우선). */
    public static ItemStack held(LivingEntity e) {
        if (isMaul(e.getMainHandStack())) return e.getMainHandStack();
        if (isMaul(e.getOffHandStack())) return e.getOffHandStack();
        return ItemStack.EMPTY;
    }

    @Nullable
    public static Hand heldHand(LivingEntity e) {
        if (isMaul(e.getMainHandStack())) return Hand.MAIN_HAND;
        if (isMaul(e.getOffHandStack())) return Hand.OFF_HAND;
        return null;
    }

    @Nullable
    public static UUID getOwner(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n != null && n.containsUuid(NBT_OWNER) ? n.getUuid(NBT_OWNER) : null;
    }

    public static String getOwnerName(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n == null ? "" : n.getString(NBT_OWNER_NAME);
    }

    public static void setOwner(ItemStack s, PlayerEntity p) {
        NbtCompound n = s.getOrCreateNbt();
        n.putUuid(NBT_OWNER, p.getUuid());
        n.putString(NBT_OWNER_NAME, p.getGameProfile().getName());
    }

    public static boolean isThrown(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n != null && n.getBoolean(NBT_THROWN);
    }

    @Nullable
    public static UUID getEntityId(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n != null && n.containsUuid(NBT_ENTITY) ? n.getUuid(NBT_ENTITY) : null;
    }

    public static void markThrown(ItemStack s, UUID entityId, long time) {
        NbtCompound n = s.getOrCreateNbt();
        n.putBoolean(NBT_THROWN, true);
        n.putUuid(NBT_ENTITY, entityId);
        n.putLong(NBT_THROWN_AT, time);
    }

    public static void clearThrown(ItemStack s) {
        NbtCompound n = s.getNbt();
        if (n == null) return;
        n.remove(NBT_THROWN);
        n.remove(NBT_ENTITY);
        n.remove(NBT_THROWN_AT);
    }

    public static boolean isFlying(ItemStack s) {
        NbtCompound n = s.getNbt();
        return n != null && n.getBoolean(NBT_FLY);
    }

    public static void setFlying(ItemStack s, boolean v) {
        NbtCompound n = s.getNbt();
        if (v) {
            if (n == null || !n.getBoolean(NBT_FLY)) s.getOrCreateNbt().putBoolean(NBT_FLY, true);
        } else if (n != null && n.contains(NBT_FLY)) {
            n.remove(NBT_FLY);
        }
    }

    // ───────────────────────── 공격력 ─────────────────────────

    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? modifiers : super.getAttributeModifiers(slot);
    }

    /** 던져서 손에 없을 때는 맨손 공격력. (Fabric 의 스택별 공격력 훅) */
    @Override
    public Multimap<EntityAttribute, EntityAttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot) {
        if (slot != EquipmentSlot.MAINHAND || isThrown(stack)) return ImmutableMultimap.of();
        return modifiers;
    }

    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return !miner.isCreative();
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        return true; // 내구도 없음
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    // ───────────────────────── 투척 (우클릭 꾹 → 놓기) / 귀환 ─────────────────────────

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return isThrown(stack) ? UseAction.NONE : UseAction.SPEAR;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 72000;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!Worthy.canWield(user, stack)) {
            if (!world.isClient) Worthy.reject((ServerPlayerEntity) user, stack);
            return TypedActionResult.fail(stack);
        }
        if (isThrown(stack)) {
            if (!world.isClient) MaulLogic.recall((ServerPlayerEntity) user, stack);
            return TypedActionResult.success(stack, false);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (world.isClient || !(user instanceof ServerPlayerEntity p)) return;
        int held = getMaxUseTime(stack) - remainingUseTicks;
        MaulLogic.throwMaul(p, stack, held);
    }

    // ───────────────────────── 매 틱 (서버) ─────────────────────────

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || !(world instanceof ServerWorld sw) || !(entity instanceof PlayerEntity player)) return;

        // 주인 각인: 아직 주인이 없으면 처음 가진 플레이어가 주인 (기계 조합대에서 꺼낸 사람 = 제작자)
        if (getOwner(stack) == null && !player.isSpectator()) {
            setOwner(stack, player);
            sw.playSound(null, player.getX(), player.getY(), player.getZ(), MaulSounds.IMPRINT, SoundCategory.PLAYERS, 1.0f, 1.0f);
            player.sendMessage(Text.translatable("message.tempest_maul.imprint").formatted(Formatting.AQUA), true);
            Worthy.imprintFx(sw, player);
        }

        // 자격 없는 자가 들고 있으면 짓눌린다
        if (selected && !Worthy.canWield(player, stack) && world.getTime() % 20 == 0) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 3, false, false, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 30, 2, false, false, true));
            player.sendMessage(Text.translatable("message.tempest_maul.too_heavy", getOwnerName(stack)).formatted(Formatting.RED), true);
        }

        // 날아가 있는 망치가 사라졌으면 (서버 재시작, 차원 이동 등) 손으로 돌아온 것으로 친다
        if (isThrown(stack) && world.getTime() % 10 == 0) {
            NbtCompound n = stack.getNbt();
            long at = n == null ? 0 : n.getLong(NBT_THROWN_AT);
            boolean justThrown = world.getTime() >= at && world.getTime() - at < 20;
            UUID id = getEntityId(stack);
            Entity e = id == null ? null : sw.getEntity(id);
            if (!justThrown && (!(e instanceof MaulEntity m) || !m.isAlive() || m.getOwner() != player)) clearThrown(stack);
        }
        if (isFlying(stack) && !MaulLogic.isFlying(player)) setFlying(stack, false);
    }

    // ───────────────────────── 툴팁 ─────────────────────────

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        UUID owner = getOwner(stack);
        if (owner == null) {
            tooltip.add(Text.translatable("tooltip.tempest_maul.unclaimed").formatted(Formatting.GRAY));
        } else {
            tooltip.add(Text.translatable("tooltip.tempest_maul.owner", getOwnerName(stack)).formatted(Formatting.AQUA));
            Boolean worthy = Worthy.clientViewerWorthy(stack);
            if (worthy != null) {
                tooltip.add(Text.translatable(worthy ? "tooltip.tempest_maul.worthy" : "tooltip.tempest_maul.unworthy")
                        .formatted(worthy ? Formatting.GREEN : Formatting.RED));
            }
        }
        if (isThrown(stack)) tooltip.add(Text.translatable("tooltip.tempest_maul.thrown").formatted(Formatting.YELLOW));
        for (String k : new String[]{"melee", "throw", "recall", "thunder", "fly", "slam"}) {
            tooltip.add(Text.translatable("tooltip.tempest_maul.ctrl." + k).formatted(Formatting.DARK_GRAY));
        }
    }
}
