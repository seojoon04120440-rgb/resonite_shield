package net.tremor.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.tempestmaul.logic.Lightning;
import net.tempestmaul.logic.MaulLogic;
import net.tremor.TremorConfig;
import net.tremor.entity.TremorWaveEntity;
import net.tremor.item.TremorGauntletItem;
import net.tremor.network.TremorNet;
import net.tremor.registry.TremorSounds;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 진동 건틀릿 서버 동작: 차징, 단발/메가 쇼크 발사, 반동 도약, 공중 강타, 진동 펀치. */
public final class TremorLogic {
    private TremorLogic() {}

    private static final Map<UUID, Long> LAST_BLAST = new HashMap<>();
    private static final Map<UUID, Long> SLAMMING = new HashMap<>();
    /** 반동으로 떠 있는 중 (착지하면 지움) — 이때 근접 타격은 공중 강타가 된다. */
    private static final Map<UUID, Long> RECOIL_AIR = new HashMap<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(TremorLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            SLAMMING.remove(h.player.getUuid());
            RECOIL_AIR.remove(h.player.getUuid());
        });
        AttackEntityCallback.EVENT.register(TremorLogic::onAttack);
    }

    /** 건틀릿을 낀 손의 방사기 위치. */
    public static Vec3d emitter(PlayerEntity p) {
        Hand hand = TremorGauntletItem.isGauntlet(p.getMainHandStack()) ? Hand.MAIN_HAND : Hand.OFF_HAND;
        Arm arm = hand == Hand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        Vec3d look = p.getRotationVec(1f);
        float yaw = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(yaw), 0, -MathHelper.sin(yaw));
        return p.getEyePos().add(look.multiply(0.8)).add(right.multiply(arm == Arm.RIGHT ? 0.3 : -0.3)).add(0, -0.3, 0);
    }

    // ───────────────────────── 차징 ─────────────────────────

    public static void chargeTick(ServerPlayerEntity p, ItemStack stack, int held) {
        ServerWorld w = p.getServerWorld();
        int st = TremorGauntletItem.stage(held);
        Vec3d e = emitter(p);
        if (held % 3 == 0) {
            w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, e.x, e.y, e.z, 2 + st * 3, 0.15 + st * 0.12, 0.15 + st * 0.12, 0.15 + st * 0.12, 0.05 + st * 0.05);
        }
        for (int k = 1; k <= 3; k++) {
            if (held == TremorConfig.STAGE_TICKS * k) {
                w.playSound(null, p.getX(), p.getY(), p.getZ(), TremorSounds.CHARGE, SoundCategory.PLAYERS, 0.8f + k * 0.2f, 0.7f + k * 0.25f);
                w.spawnParticles(ParticleTypes.SONIC_BOOM, e.x, e.y, e.z, 1, 0, 0, 0, 0);
                TremorNet.broadcastAnimation(p, TremorNet.ANIM_STAGE1 + k - 1);
            }
        }
    }

    // ───────────────────────── 발사 ─────────────────────────

    public static void release(ServerPlayerEntity p, ItemStack stack, int held) {
        ServerWorld w = p.getServerWorld();
        int st = TremorGauntletItem.stage(held);
        boolean oc = TremorGauntletItem.isOverclocked(stack);
        long now = w.getTime();
        if (st == 0) {
            Long last = LAST_BLAST.get(p.getUuid());
            if (last != null && now - last < TremorConfig.BLAST_INTERVAL && now >= last) return;
            LAST_BLAST.put(p.getUuid(), now);
        }
        Vec3d look = p.getRotationVec(1f);

        // 공중에서 아래를 향해 쏘면 공중 강타
        if (!p.isOnGround() && p.getPitch() > 40 && !SLAMMING.containsKey(p.getUuid()) && !p.isTouchingWater()) {
            startSlam(p);
            return;
        }

        Vec3d muzzle = emitter(p);
        if (st == 0) {
            w.spawnEntity(TremorWaveEntity.blast(w, p, muzzle, look, oc));
            w.playSound(null, p.getX(), p.getY(), p.getZ(), TremorSounds.BLAST, SoundCategory.PLAYERS, 1.0f, 0.9f + w.random.nextFloat() * 0.2f);
            TremorNet.broadcastAnimation(p, TremorNet.ANIM_BLAST);
        } else {
            w.spawnEntity(TremorWaveEntity.mega(w, p, muzzle, look, st, oc));
            w.playSound(null, p.getX(), p.getY(), p.getZ(), TremorSounds.MEGA, SoundCategory.PLAYERS, 1.2f + st * 0.3f, 1.15f - st * 0.15f);
            w.spawnParticles(ParticleTypes.EXPLOSION, muzzle.x, muzzle.y, muzzle.z, st, 0.2, 0.2, 0.2, 0);
            TremorNet.broadcastAnimation(p, TremorNet.ANIM_MEGA);
        }

        // 가까운 블록·땅을 향해 쐈으면 반동 도약
        Vec3d eye = p.getEyePos();
        BlockHitResult hit = w.raycast(new RaycastContext(eye, eye.add(look.multiply(TremorConfig.RECOIL_CHECK)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK && !p.hasVehicle()) {
            double power = (TremorConfig.RECOIL_BASE + TremorConfig.RECOIL_PER_STAGE * st) * (oc ? 1.15 : 1);
            Vec3d v = look.multiply(-power);
            if (v.y < 0.35) v = new Vec3d(v.x, Math.max(v.y, 0) + 0.35, v.z);
            p.setVelocity(p.getVelocity().multiply(0.3).add(v));
            p.velocityModified = true;
            p.fallDistance = 0f;
            MaulLogic.grantSafeFall(p);   // 착지할 때까지 낙하 피해 없음
            RECOIL_AIR.put(p.getUuid(), w.getTime());
            Vec3d at = hit.getPos();
            BlockState g = w.getBlockState(hit.getBlockPos());
            if (!g.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, g), at.x, at.y, at.z, 24, 0.5, 0.2, 0.5, 0.3);
            w.spawnParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 10, 0.4, 0.1, 0.4, 0.08);
            w.playSound(null, p.getX(), p.getY(), p.getZ(), TremorSounds.RECOIL, SoundCategory.PLAYERS, 1.0f, 1.0f);
            TremorNet.broadcastAnimation(p, TremorNet.ANIM_RECOIL);
        }
    }

    // ───────────────────────── 공중 강타 ─────────────────────────

    private static void startSlam(ServerPlayerEntity p) {
        SLAMMING.put(p.getUuid(), p.getWorld().getTime());
        MaulLogic.grantSafeFall(p);
        Vec3d look = p.getRotationVec(1f);
        p.setVelocity(look.x * 0.3, -TremorConfig.SLAM_DIVE, look.z * 0.3);
        p.velocityModified = true;
        p.fallDistance = 0f;
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), TremorSounds.BLAST, SoundCategory.PLAYERS, 1.0f, 0.6f);
        TremorNet.broadcastAnimation(p, TremorNet.ANIM_SLAM);
    }

    private static void slamImpact(ServerPlayerEntity p, boolean oc) {
        ServerWorld w = p.getServerWorld();
        SLAMMING.remove(p.getUuid());
        RECOIL_AIR.remove(p.getUuid());
        MaulLogic.grantSafeFall(p);
        p.fallDistance = 0f;
        p.setVelocity(0, 0.05, 0);
        p.velocityModified = true;
        Vec3d c = p.getPos();
        double r = TremorConfig.SLAM_RADIUS * (oc ? TremorConfig.OC_SIZE : 1);
        shock(w, p, c, r, TremorConfig.SLAM_DAMAGE * (oc ? TremorConfig.OC_DAMAGE : 1), TremorConfig.SLAM_KNOCKBACK * (oc ? TremorConfig.OC_KNOCKBACK : 1), 0.7);
        w.spawnEntity(TremorWaveEntity.burst(w, c.add(0, 0.2, 0), (float) r, oc));
        w.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 0.2, c.z, 1, 0, 0, 0, 0);
        BlockState g = w.getBlockState(BlockPos.ofFloored(c.x, c.y - 0.2, c.z));
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40, rr = 0.6 + w.random.nextDouble() * r * 0.6;
            double x = c.x + Math.cos(a) * rr, z = c.z + Math.sin(a) * rr;
            if (!g.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, g), x, c.y + 0.1, z, 2, Math.cos(a) * 0.3, 0.4, Math.sin(a) * 0.3, 0.3);
            w.spawnParticles(ParticleTypes.CLOUD, x, c.y + 0.2, z, 0, Math.cos(a) * 0.55, 0.05, Math.sin(a) * 0.55, 1.0);
        }
        w.playSound(null, c.x, c.y, c.z, TremorSounds.SLAM, SoundCategory.PLAYERS, 1.8f, 1.0f);
        TremorNet.broadcastAnimation(p, TremorNet.ANIM_SLAM_LAND);
    }

    /** 원형 충격: 반경 안의 것을 바깥으로 밀고 위로 띄운다. 적에게만 피해. */
    private static void shock(ServerWorld w, PlayerEntity p, Vec3d c, double r, float damage, double kb, double lift) {
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r, 3, r).offset(c.subtract(p.getPos())),
                le -> Lightning.canPush(le, p))) {
            Vec3d to = e.getPos().subtract(c);
            double d = Math.sqrt(to.x * to.x + to.z * to.z);
            if (d > r) continue;
            Vec3d out = d < 0.3 ? p.getRotationVec(1f) : new Vec3d(to.x / d, 0, to.z / d);
            float f = (float) (1 - 0.5 * d / r);
            if (Lightning.canHurt(e, p)) {
                e.timeUntilRegen = 0;
                e.damage(w.getDamageSources().playerAttack(p), damage * f);
            }
            e.takeKnockback(kb * f, -out.x, -out.z);
            e.addVelocity(0, lift * f, 0);
            e.velocityModified = true;
        }
    }

    // ───────────────────────── 진동 펀치 ─────────────────────────

    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target, EntityHitResult hit) {
        if (world.isClient || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        ItemStack s = player.getMainHandStack();
        if (!TremorGauntletItem.isGauntlet(s) || !(target instanceof LivingEntity living)) return ActionResult.PASS;
        boolean oc = TremorGauntletItem.isOverclocked(s);
        boolean full = player.getAttackCooldownProgress(0.5f) > 0.85f;
        sp.getServer().execute(() -> punch(sp, living, oc, full));
        return ActionResult.PASS;
    }

    private static void punch(ServerPlayerEntity p, LivingEntity t, boolean oc, boolean full) {
        if (t.isRemoved()) return;
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVec(1f);
        double kb = TremorConfig.PUNCH_KNOCKBACK * (oc ? TremorConfig.OC_KNOCKBACK : 1) * (full ? 1 : 0.4);
        if (full && Lightning.canHurt(t, p)) {
            t.timeUntilRegen = 0;
            t.damage(w.getDamageSources().playerAttack(p), TremorConfig.PUNCH_BONUS * (oc ? TremorConfig.OC_DAMAGE : 1));
        }
        t.takeKnockback(kb, -look.x, -look.z);
        t.addVelocity(0, full ? 0.2 : 0.05, 0);
        t.velocityModified = true;
        Vec3d c = t.getBoundingBox().getCenter();
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, full ? 20 : 6, 0.25, 0.3, 0.25, 0.5);
        if (full) w.spawnParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        w.playSound(null, c.x, c.y, c.z, TremorSounds.PUNCH, SoundCategory.PLAYERS, full ? 1.1f : 0.6f, 0.9f + w.random.nextFloat() * 0.2f);
        TremorNet.broadcastAnimation(p, TremorNet.ANIM_PUNCH);
        // 반동으로 떠 있는 중의 타격 = 공중 강타 (대상 주변 충격파)
        if (full && !p.isOnGround() && RECOIL_AIR.remove(p.getUuid()) != null) {
            shock(w, p, t.getPos(), 3.5 * (oc ? TremorConfig.OC_SIZE : 1), 6f, 1.3, 0.5);
            w.spawnEntity(TremorWaveEntity.burst(w, t.getPos().add(0, 0.2, 0), 3.5f, oc));
            w.playSound(null, c.x, c.y, c.z, TremorSounds.SLAM, SoundCategory.PLAYERS, 1.0f, 1.2f);
        }
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            UUID id = p.getUuid();
            Long slam = SLAMMING.get(id);
            if (slam != null) {
                p.fallDistance = 0f;
                long t = p.getWorld().getTime() - slam;
                ItemStack s = TremorGauntletItem.held(p);
                if (p.isOnGround() || p.isTouchingWater() || t > 80) {
                    slamImpact(p, TremorGauntletItem.isOverclocked(s));
                } else {
                    Vec3d v = p.getVelocity();
                    p.setVelocity(v.x * 0.92, -TremorConfig.SLAM_DIVE, v.z * 0.92);
                    p.velocityModified = true;
                }
            } else if (p.isOnGround()) {
                Long at = RECOIL_AIR.get(id);
                if (at != null && p.getWorld().getTime() - at > 5) RECOIL_AIR.remove(id);
            }
        }
    }
}
