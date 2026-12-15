package net.orbitbands.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.orbitbands.BandsConfig;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.logic.Targets;
import net.orbitbands.registry.ModEntities;
import net.orbitbands.registry.ModSounds;

import java.util.HashSet;
import java.util.Set;

/**
 * 푸른빛 번개 사슬 휩쓸기.
 * 고리 다섯 개가 번개로 이어진 사슬이 되어 한쪽에서 반대쪽으로 크게 휩쓴다 (영상의 푸른 채찍).
 *  - 0~2틱: 사슬이 시작 각도에서 뻗어 나감
 *  - 휩쓰는 동안: 사슬이 닿은 적은 한 번씩 피해 + 휩쓰는 방향으로 날아감 + 둔화
 *  - 끝나면 4틱에 걸쳐 거둬들임
 * 휩쓰는 방향은 번갈아 바뀐다 (SIDE). 각도 계산은 서버·클라이언트가 같은 함수(angleAt)를 쓴다.
 */
public class RingLashEntity extends ProjectileEntity {
    private static final TrackedData<Float> BASE_YAW = DataTracker.registerData(RingLashEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PITCH = DataTracker.registerData(RingLashEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Byte> SIDE = DataTracker.registerData(RingLashEntity.class, TrackedDataHandlerRegistry.BYTE);

    private final Set<Integer> hit = new HashSet<>();

    public RingLashEntity(EntityType<? extends RingLashEntity> type, World world) {
        super(type, world);
        this.setNoGravity(true);
        this.noClip = true;
    }

    public RingLashEntity(World world, PlayerEntity owner, boolean leftToRight) {
        this(ModEntities.LASH, world);
        this.setOwner(owner);
        this.setPosition(owner.getX(), owner.getY(), owner.getZ());
        this.dataTracker.set(BASE_YAW, owner.getYaw());
        this.dataTracker.set(PITCH, MathHelper.clamp(owner.getPitch(), -35f, 35f));
        this.dataTracker.set(SIDE, (byte) (leftToRight ? 1 : -1));
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(BASE_YAW, 0f);
        this.dataTracker.startTracking(PITCH, 0f);
        this.dataTracker.startTracking(SIDE, (byte) 1);
    }

    public float getBaseYaw() { return dataTracker.get(BASE_YAW); }
    public float getLashPitch() { return dataTracker.get(PITCH); }
    public int getSide() { return dataTracker.get(SIDE); }

    public static int lifetime() {
        return BandsConfig.LASH_EXTEND_TICKS + BandsConfig.LASH_SWEEP_TICKS + BandsConfig.LASH_RETRACT_TICKS;
    }

    /** t(틱, 소수 가능)에서 사슬의 yaw (도). 처음엔 한쪽 끝, 휩쓰는 동안 부드럽게 가속·감속. */
    public float angleAt(float t) {
        float half = BandsConfig.LASH_ARC_DEG * 0.5f;
        float s = MathHelper.clamp((t - BandsConfig.LASH_EXTEND_TICKS) / BandsConfig.LASH_SWEEP_TICKS, 0f, 1f);
        float e = s * s * (3f - 2f * s);
        // MC 에서 yaw 가 커지면 오른쪽. SIDE=1 이면 왼쪽 끝에서 오른쪽 끝으로 휩쓴다.
        return getBaseYaw() + getSide() * (-half + 2f * half * e);
    }

    /** t 에서 사슬 길이 비율 (뻗기 → 유지 → 거두기). */
    public static float reachAt(float t) {
        int ext = BandsConfig.LASH_EXTEND_TICKS, sweep = BandsConfig.LASH_SWEEP_TICKS, ret = BandsConfig.LASH_RETRACT_TICKS;
        if (t < ext) return MathHelper.clamp(t / ext, 0f, 1f);
        if (t < ext + sweep) return 1f;
        return MathHelper.clamp(1f - (t - ext - sweep) / ret, 0f, 1f);
    }

    public static Vec3d dirOf(float yawDeg, float pitchDeg) {
        return Vec3d.fromPolar(pitchDeg, yawDeg);
    }

    /** 사슬이 나오는 자리 (시전자 가슴 앞). */
    public static Vec3d originOf(Entity owner, Vec3d ownerPos) {
        return ownerPos.add(0, owner.getHeight() * 0.62, 0);
    }

    @Override
    public void tick() {
        super.tick();
        Entity o = getOwner();
        if (getWorld().isClient) {
            if (o != null) setPosition(o.getX(), o.getY(), o.getZ());
            return;
        }
        if (!(o instanceof PlayerEntity owner) || !owner.isAlive() || owner.getWorld() != getWorld()) {
            discard();
            return;
        }
        setPosition(owner.getX(), owner.getY(), owner.getZ());
        if (age > lifetime()) {
            discard();
            return;
        }
        if (age >= BandsConfig.LASH_EXTEND_TICKS && age <= BandsConfig.LASH_EXTEND_TICKS + BandsConfig.LASH_SWEEP_TICKS + 1) {
            // 한 틱 사이를 4번 나눠 훑는다 (빠르게 휩쓸어도 사이에 낀 적을 놓치지 않게)
            for (int k = 0; k < 4; k++) sweepHits(owner, age - 1 + (k + 1) / 4f);
            if (age % 2 == 0 && getWorld() instanceof ServerWorld sw) {
                Vec3d tip = originOf(owner, owner.getPos()).add(dirOf(angleAt(age), getLashPitch()).multiply(BandsConfig.LASH_RANGE));
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 6, 0.3, 0.3, 0.3, 0.3);
            }
        }
        if (age == BandsConfig.LASH_EXTEND_TICKS + BandsConfig.LASH_SWEEP_TICKS / 2) {
            getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), ModSounds.LASH, SoundCategory.PLAYERS, 1.0f,
                    0.9f + random.nextFloat() * 0.2f);
        }
    }

    private void sweepHits(PlayerEntity owner, float t) {
        Vec3d origin = originOf(owner, owner.getPos());
        Vec3d dir = dirOf(angleAt(t), getLashPitch());
        double len = BandsConfig.LASH_RANGE * reachAt(t);
        Vec3d end = origin.add(dir.multiply(len));
        Vec3d swing = dirOf(angleAt(t + 0.5f), getLashPitch()).subtract(dir);
        World world = getWorld();
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class,
                owner.getBoundingBox().expand(BandsConfig.LASH_RANGE + 1.0), le -> le != owner && le.isAlive())) {
            if (hit.contains(e.getId())) continue;
            if (Targets.isProtected(e) || Targets.isFriendly(e, owner)) continue;
            if (e instanceof PlayerEntity pl && (!owner.shouldDamagePlayer(pl) || pl.isSpectator())) continue;
            Vec3d c = e.getBoundingBox().getCenter();
            double d = distToSegment(c, origin, end);
            if (d > BandsConfig.LASH_HIT_WIDTH + e.getWidth() * 0.5 + e.getHeight() * 0.25) continue;
            if (!Targets.clear(world, owner, origin, c)) continue;
            hit.add(e.getId());
            DamageSource src = getDamageSources().playerAttack(owner);
            e.timeUntilRegen = 0;
            if (e.damage(src, BandsConfig.LASH_DAMAGE)) {
                Vec3d push = swing.lengthSquared() < 1.0E-6 ? dir : swing.normalize().multiply(0.7).add(dir.multiply(0.3));
                e.takeKnockback(BandsConfig.LASH_KNOCKBACK, -push.x, -push.z);
                e.addVelocity(0, 0.2, 0);
                e.velocityModified = true;
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BandsConfig.LASH_SLOW_TICKS, 2, false, false, true));
            }
            if (world instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 18, 0.3, 0.4, 0.3, 0.6);
                sw.spawnParticles(Targets.dust(1, 1.4f), c.x, c.y, c.z, 10, 0.3, 0.4, 0.3, 0);
                sw.spawnEntity(RingPulseEntity.create(sw, c.x, c.y, c.z, RingPulseEntity.DEFLECT, 1, getBaseYaw(), getLashPitch(), 1.0f));
            }
            world.playSound(null, c.x, c.y, c.z, ModSounds.RING_HIT, SoundCategory.PLAYERS, 0.9f, 0.8f + random.nextFloat() * 0.2f);
        }
    }

    private static double distToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double l2 = ab.lengthSquared();
        if (l2 < 1.0E-8) return p.distanceTo(a);
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / l2, 0, 1);
        return p.distanceTo(a.add(ab.multiply(t)));
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!getWorld().isClient) BandsLogic.untrack(this);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128 * 128;
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
    }
}
