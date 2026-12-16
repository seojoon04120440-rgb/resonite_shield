package net.tremor.block;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.tremor.TremorConfig;
import net.tremor.entity.TremorWaveEntity;
import net.tremor.registry.TremorBlocks;
import net.tremor.registry.TremorItems;
import net.tremor.registry.TremorSounds;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 뽑기 시퀀스: 우클릭 → 0.8초 동안 잔해가 떠오르며 회전·충전 (렌더러) → 전방위 진동 링이 터지고 건틀릿 지급 →
 * 자리에는 운석 코어 블록이 남는다. 시작 시각은 클라이언트에도 보내 렌더러가 같은 시간축으로 그린다.
 */
public class EmbeddedGauntletBlockEntity extends BlockEntity {
    private long extractStart = -1;
    @Nullable private UUID extractor;

    public EmbeddedGauntletBlockEntity(BlockPos pos, BlockState state) {
        super(TremorBlocks.EMBEDDED_BE, pos, state);
    }

    public long getExtractStart() {
        return extractStart;
    }

    public void startExtract(PlayerEntity p) {
        if (extractStart >= 0 || world == null) return;
        extractStart = world.getTime();
        extractor = p.getUuid();
        markDirty();
        world.updateListeners(pos, getCachedState(), getCachedState(), 3);
        world.playSound(null, pos, TremorSounds.EXTRACT_CHARGE, SoundCategory.BLOCKS, 1.4f, 1.0f);
    }

    public static void serverTick(World world, BlockPos pos, BlockState state, EmbeddedGauntletBlockEntity be) {
        if (be.extractStart < 0 || !(world instanceof ServerWorld sw)) return;
        long t = world.getTime() - be.extractStart;
        Vec3d c = Vec3d.ofCenter(pos).add(0, 0.4 + t * 0.06, 0);
        if (t % 2 == 0) sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 6 + (int) t, 0.3, 0.3, 0.3, 0.2 + t * 0.03);
        if (t < TremorConfig.EXTRACT_TICKS) return;

        // 터짐: 주변을 밀어내는 진동 링 (피해 없음) + 건틀릿 지급
        Vec3d burst = Vec3d.ofCenter(pos).add(0, 1.2, 0);
        sw.spawnEntity(TremorWaveEntity.burst(sw, burst, 7f, false));
        for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, new Box(pos).expand(7), LivingEntity::isAlive)) {
            Vec3d away = e.getPos().subtract(burst);
            away = new Vec3d(away.x, 0, away.z);
            if (away.lengthSquared() < 1.0E-4) continue;
            away = away.normalize();
            double k = e.getUuid().equals(be.extractor) ? 0.35 : 1.2;
            e.takeKnockback(k, -away.x, -away.z);
            e.velocityModified = true;
        }
        sw.spawnParticles(ParticleTypes.FLASH, burst.x, burst.y, burst.z, 1, 0, 0, 0, 0);
        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, burst.x, burst.y, burst.z, 80, 1.2, 0.8, 1.2, 0.8);
        sw.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, burst.x, burst.y - 0.6, burst.z, 20, 1.5, 0.2, 1.5, 0.05);
        sw.playSound(null, pos, TremorSounds.EXTRACT_BURST, SoundCategory.BLOCKS, 2.0f, 1.0f);

        ItemStack gauntlet = new ItemStack(TremorItems.TREMOR_GAUNTLET);
        PlayerEntity p = be.extractor == null ? null : sw.getPlayerByUuid(be.extractor);
        if (p == null || !p.giveItemStack(gauntlet)) {
            ItemEntity drop = new ItemEntity(sw, burst.x, burst.y, burst.z, gauntlet);
            drop.setToDefaultPickupDelay();
            sw.spawnEntity(drop);
        }
        sw.setBlockState(pos, TremorBlocks.METEOR_CORE.getDefaultState());
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putLong("ExtractStart", extractStart);
        if (extractor != null) nbt.putUuid("Extractor", extractor);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        extractStart = nbt.contains("ExtractStart") ? nbt.getLong("ExtractStart") : -1;
        extractor = nbt.containsUuid("Extractor") ? nbt.getUuid("Extractor") : null;
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return createNbt();
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}
