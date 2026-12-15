package net.tempestmaul.logic;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.network.MaulPackets;
import net.tempestmaul.registry.MaulSounds;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 주인 각인 (Worthy) 판정.
 *  - 주인이 없으면 누구나 (처음 쥔 사람이 주인이 된다)
 *  - 주인이 있으면 주인만. 크리에이티브 모드는 예외 (관리·시험용)
 * 자격 없는 자가 휘두르기·던지기·비행·벼락을 시도하면 망치가 거부한다: 뒤로 튕겨 나가고 짓눌린다.
 */
public final class Worthy {
    private Worthy() {}

    /** 클라이언트가 채워 넣는다 (툴팁에서 "지금 보는 사람"이 주인인지 보여 주려고). 서버에서는 null. */
    public static Supplier<PlayerEntity> CLIENT_PLAYER = () -> null;

    private static final Map<UUID, Long> LAST_REJECT = new HashMap<>();

    public static boolean canWield(PlayerEntity p, ItemStack stack) {
        UUID owner = TempestMaulItem.getOwner(stack);
        return owner == null || owner.equals(p.getUuid()) || p.isCreative();
    }

    @Nullable
    public static Boolean clientViewerWorthy(ItemStack stack) {
        PlayerEntity p = CLIENT_PLAYER.get();
        return p == null ? null : canWield(p, stack);
    }

    /** 자격 없는 자의 시도를 거부한다. 0.5초에 한 번만 반응 (연타 방지). */
    public static void reject(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        Long last = LAST_REJECT.get(p.getUuid());
        if (last != null && now - last < 10 && now >= last) return;
        LAST_REJECT.put(p.getUuid(), now);

        Vec3d look = p.getRotationVec(1f);
        p.setVelocity(-look.x * MaulConfig.UNWORTHY_PUSH, 0.45, -look.z * MaulConfig.UNWORTHY_PUSH);
        p.velocityModified = true;
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, MaulConfig.UNWORTHY_SLOW_TICKS, 3, false, false, true));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, MaulConfig.UNWORTHY_SLOW_TICKS, 1, false, false, true));
        p.stopUsingItem();
        Vec3d hand = p.getPos().add(look.x * 0.6, p.getHeight() * 0.55, look.z * 0.6);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 30, 0.3, 0.3, 0.3, 0.6);
        world.spawnParticles(ParticleTypes.FLASH, hand.x, hand.y, hand.z, 1, 0, 0, 0, 0);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.UNWORTHY, SoundCategory.PLAYERS, 1.0f, 0.9f + world.random.nextFloat() * 0.15f);
        p.sendMessage(Text.translatable("message.tempest_maul.unworthy", TempestMaulItem.getOwnerName(stack)).formatted(Formatting.RED), true);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_UNWORTHY);
    }

    /** 주인으로 인정받을 때: 작은 벼락이 주인에게 떨어지지만 해치지 않는다. */
    public static void imprintFx(ServerWorld world, PlayerEntity p) {
        Lightning.visualBolt(world, p.getPos(), 0.6f);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.0, p.getZ(), 40, 0.5, 0.8, 0.5, 0.4);
    }
}
