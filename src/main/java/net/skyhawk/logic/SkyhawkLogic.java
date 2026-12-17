package net.skyhawk.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Items;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.SkyhawkConfig;
import net.skyhawk.item.WingRigItem;
import net.skyhawk.network.SkyhawkNet;
import net.skyhawk.registry.SkyhawkSounds;
import net.tempestmaul.logic.Lightning;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 서버: 날개 펴기/접기, 비행 상태(클라이언트가 보고) 보관·중계, 엘리트라식 활공 자세 유지, 낙하 피해 면제,
 * 날개 가드(정면 피해 감소·투사체 반사), 다이브 슬램 충격파.
 */
public final class SkyhawkLogic {
    private SkyhawkLogic() {}

    public static final int M_GROUND = 0, M_GLIDE = 1, M_HOVER = 2, M_DIVE = 3, M_BOOST = 4;

    public static final class St {
        public int mode;
        public boolean guard;
        public long diveTick = -100, guardTick = -100;
    }

    private static final Map<UUID, St> STATES = new HashMap<>();
    private static final ThreadLocal<Boolean> GUARD_REENTRY = ThreadLocal.withInitial(() -> false);

    public static St state(PlayerEntity p) {
        return STATES.computeIfAbsent(p.getUuid(), k -> new St());
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(SkyhawkLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            STATES.remove(h.player.getUuid());
            DroneLogic.recallNow(h.player);
        });
        EntityTrackingEvents.START_TRACKING.register((tracked, viewer) -> {
            if (tracked instanceof ServerPlayerEntity sp) {
                St st = STATES.get(sp.getUuid());
                if (st != null) SkyhawkNet.sendState(viewer, sp, st.mode, st.guard);
            }
        });
    }

    // ── 입력 처리 ──
    public static void toggle(ServerPlayerEntity p) {
        if (!WingRigItem.wearing(p)) return;
        boolean v = !WingRigItem.deployed(p);
        WingRigItem.setDeployed(p, v);
        p.getWorld().playSound(null, p.getX(), p.getY() + 1.2, p.getZ(), v ? SkyhawkSounds.DEPLOY : SkyhawkSounds.FOLD,
                SoundCategory.PLAYERS, 1.0f, v ? 1.0f : 1.1f);
        SkyhawkNet.fx(p, v ? SkyhawkNet.FX_DEPLOY : SkyhawkNet.FX_FOLD, p.getPos(), 0);
        if (!v) {
            St st = state(p);
            st.mode = M_GROUND;
            st.guard = false;
            SkyhawkNet.broadcastState(p, st.mode, st.guard);
        }
    }

    public static void setState(ServerPlayerEntity p, int mode, boolean guard) {
        if (!WingRigItem.deployed(p)) {
            mode = M_GROUND;
            guard = false;
        }
        St st = state(p);
        mode = MathHelper.clamp(mode, 0, 4);
        if (st.mode == mode && st.guard == guard) return;
        long now = p.getWorld().getTime();
        if (mode == M_BOOST && st.mode != M_BOOST)
            p.getWorld().playSound(null, p.getX(), p.getY() + 1, p.getZ(), SkyhawkSounds.BOOST, SoundCategory.PLAYERS, 1.0f, 1.0f);
        if (guard && !st.guard) {
            st.guardTick = now;
            p.getWorld().playSound(null, p.getX(), p.getY() + 1, p.getZ(), SkyhawkSounds.GUARD_ON, SoundCategory.PLAYERS, 0.8f, 1.0f);
        }
        if (mode == M_DIVE) st.diveTick = now;
        if (st.mode == M_DIVE && mode != M_DIVE) st.diveTick = now;
        st.mode = mode;
        st.guard = guard;
        SkyhawkNet.broadcastState(p, mode, guard);
    }

    public static void hop(ServerPlayerEntity p) {
        if (!WingRigItem.deployed(p)) return;
        p.getWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SkyhawkSounds.HOP, SoundCategory.PLAYERS, 1.0f, 1.0f);
        SkyhawkNet.fx(p, SkyhawkNet.FX_HOP, p.getPos(), 0);
        ((ServerWorld) p.getWorld()).spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 10, 0.4, 0.05, 0.4, 0.06);
    }

    /** 엘리트라식 활공 자세(엎드림·충돌 상자 0.6)를 유지할지: 날개 펴고 공중에서 활공·가속·급강하 중 */
    public static boolean wantsGlide(PlayerEntity p) {
        if (p.getWorld().isClient) return false;
        St st = STATES.get(p.getUuid());
        if (st == null) return false;
        return (st.mode == M_GLIDE || st.mode == M_BOOST || st.mode == M_DIVE) && !st.guard
                && !p.isOnGround() && !p.hasVehicle() && !p.isTouchingWater() && WingRigItem.deployed(p);
    }

    /** 날개를 입고 있으면 낙하 피해 없음 (날개가 알아서 펼쳐져 받친다) */
    public static boolean ignoresFall(LivingEntity e) {
        return e instanceof PlayerEntity && WingRigItem.wearing(e);
    }

    public static boolean flying(PlayerEntity p) {
        St st = STATES.get(p.getUuid());
        return st != null && st.mode != M_GROUND && WingRigItem.deployed(p);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            St st = STATES.get(p.getUuid());
            if (st == null) continue;
            boolean dep = WingRigItem.deployed(p);
            if (!dep && (st.mode != M_GROUND || st.guard)) {
                st.mode = M_GROUND;
                st.guard = false;
                SkyhawkNet.broadcastState(p, st.mode, st.guard);
            }
            if (wantsGlide(p)) {
                if (!p.isFallFlying()) p.startFallFlying();
            } else if (p.isFallFlying() && !p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) {
                p.stopFallFlying();
            }
            if (dep && !p.isOnGround()) p.fallDistance = 0;
        }
    }

    // ── 날개 가드 ──
    /** true 면 원래 피해를 막는다 (가드가 대신 처리) */
    public static boolean guard(PlayerEntity p, DamageSource src, float amount) {
        if (GUARD_REENTRY.get() || p.getWorld().isClient) return false;
        St st = STATES.get(p.getUuid());
        if (st == null || !st.guard || !WingRigItem.deployed(p)) return false;
        if (src.isIn(DamageTypeTags.BYPASSES_SHIELD) || src.isIn(DamageTypeTags.IS_FALL)) return false;
        Vec3d from = src.getPosition();
        if (from == null) return false;
        Vec3d to = from.subtract(p.getPos()).multiply(1, 0, 1);
        if (to.lengthSquared() < 1.0E-4) return false;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        if (to.normalize().dotProduct(look) < SkyhawkConfig.GUARD_FRONT_DOT) return false;
        ServerWorld w = (ServerWorld) p.getWorld();
        Vec3d hit = p.getPos().add(look.multiply(0.7)).add(0, 1.1, 0);
        w.playSound(null, hit.x, hit.y, hit.z, SkyhawkSounds.GUARD_HIT, SoundCategory.PLAYERS, 1.0f, 0.9f + p.getRandom().nextFloat() * 0.25f);
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, hit.x, hit.y, hit.z, 12, 0.3, 0.3, 0.3, 0.25);
        SkyhawkNet.fx((ServerPlayerEntity) p, SkyhawkNet.FX_GUARD, hit, 0);
        Entity direct = src.getSource();
        if (direct instanceof ProjectileEntity proj && direct != src.getAttacker()) {
            // 투사체: 날개 판에 맞고 튕겨 나간다 (쏜 쪽으로 되돌아감)
            Vec3d v = proj.getVelocity();
            proj.setVelocity(v.multiply(-0.75).add(0, 0.12, 0));
            proj.setOwner(p);
            if (proj instanceof PersistentProjectileEntity pp) pp.setDamage(pp.getDamage() * 0.8);
            proj.velocityModified = true;
            return true;
        }
        // 근접: 25% 만 받고 상대를 밀쳐낸다
        GUARD_REENTRY.set(true);
        try {
            p.damage(src, amount * SkyhawkConfig.GUARD_MELEE_TAKEN);
        } finally {
            GUARD_REENTRY.set(false);
        }
        if (src.getAttacker() instanceof LivingEntity att && att != p) {
            att.takeKnockback(0.7, p.getX() - att.getX(), p.getZ() - att.getZ());
        }
        return true;
    }

    // ── 다이브 슬램 ──
    public static void slam(ServerPlayerEntity p, float speed) {
        St st = STATES.get(p.getUuid());
        if (st == null || !WingRigItem.deployed(p)) return;
        long now = p.getWorld().getTime();
        if (st.mode != M_DIVE && now - st.diveTick > 12) return;
        speed = MathHelper.clamp(speed, 0f, (float) SkyhawkConfig.DIVE_MAX);
        if (speed < SkyhawkConfig.SLAM_MIN_SPEED) return;
        float k = (float) ((speed - SkyhawkConfig.SLAM_MIN_SPEED) / (SkyhawkConfig.DIVE_MAX - SkyhawkConfig.SLAM_MIN_SPEED));
        float dmg = MathHelper.lerp(k, SkyhawkConfig.SLAM_DAMAGE_MIN, SkyhawkConfig.SLAM_DAMAGE_MAX);
        double r = SkyhawkConfig.SLAM_RADIUS * (0.8 + 0.5 * k);
        ServerWorld w = (ServerWorld) p.getWorld();
        Vec3d c = p.getPos();
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(r, 2.5, r),
                e -> e != p && e.isAlive() && Lightning.canPush(e, p))) {
            double d = e.getPos().distanceTo(c);
            if (d > r) continue;
            double f = 1 - d / r * 0.6;
            if (Lightning.canHurt(e, p)) e.damage(p.getDamageSources().playerAttack(p), (float) (dmg * f));
            Vec3d push = e.getPos().subtract(c).multiply(1, 0, 1);
            push = push.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 0) : push.normalize();
            e.setVelocity(e.getVelocity().add(push.multiply(1.1 * f + 0.3 * k)).add(0, 0.45 + 0.3 * f, 0));
            e.velocityModified = true;
        }
        w.playSound(null, c.x, c.y, c.z, SkyhawkSounds.SLAM, SoundCategory.PLAYERS, 1.4f, 1.05f - 0.2f * k);
        BlockState ground = w.getBlockState(BlockPos.ofFloored(c.x, c.y - 0.2, c.z));
        if (!ground.isAir())
            w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), c.x, c.y + 0.1, c.z, 70, r * 0.35, 0.15, r * 0.35, 0.3);
        w.spawnParticles(ParticleTypes.CLOUD, c.x, c.y + 0.2, c.z, 30, r * 0.3, 0.1, r * 0.3, 0.12);
        w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.3, c.z, 2, 0.4, 0.1, 0.4, 0);
        SkyhawkNet.fx(p, SkyhawkNet.FX_SLAM, c, (int) (k * 100));
        st.diveTick = -100;
    }
}
