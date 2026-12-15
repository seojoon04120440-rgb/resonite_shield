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
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.orbitbands.BandsConfig;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.logic.Targets;
import net.orbitbands.registry.ModEntities;
import net.orbitbands.registry.ModSounds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 날아가는 고리 하나.
 *  - 곡선 궤적: 기본 방향에 옆으로 흔들리는 성분(cos)을 더해 S 자로 휘며 날아간다. 연사하면 좌우가 번갈아 엇갈린다.
 *  - 적중 → 근처 적에게 최대 2번 연쇄 → 시전자 궤도로 휘어 돌아옴.
 *  - 블록에 닿으면 불꽃을 튀기고 돌아옴.
 * 서버가 모든 판정을 하고, 클라이언트는 위치를 받아 그리고 잔상 경로만 기록한다.
 */
public class RingProjectileEntity extends ProjectileEntity {
    private static final TrackedData<Byte> TINT = DataTracker.registerData(RingProjectileEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Boolean> RETURNING = DataTracker.registerData(RingProjectileEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> VOLLEY = DataTracker.registerData(RingProjectileEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    public static final float CENTER_Y = 0.25f;

    // ── 서버 ──
    private Vec3d baseDir = new Vec3d(0, 0, 1);
    private double speed = BandsConfig.RING_SPEED;
    private double curveSide = 1.0;
    private int outTicks;
    private int returnTicks;
    private int chainLeft = BandsConfig.RING_CHAIN;
    private float damageScale = 1f;
    private int slot;
    @Nullable private Entity chainTarget;
    private final Set<Integer> hitIds = new HashSet<>();

    // ── 클라이언트 (잔상) ──
    public static final int TRAIL_LENGTH = 14;
    private final Deque<Vec3d> trail = new ArrayDeque<>();

    public RingProjectileEntity(EntityType<? extends RingProjectileEntity> type, World world) {
        super(type, world);
        this.setNoGravity(true);
    }

    public RingProjectileEntity(World world, PlayerEntity owner, int tint, int slot, Vec3d dir, double speed, double curveSide, boolean volley) {
        this(ModEntities.RING, world);
        this.setOwner(owner);
        this.dataTracker.set(TINT, (byte) tint);
        this.dataTracker.set(VOLLEY, volley);
        this.slot = slot;
        this.baseDir = dir.normalize();
        this.speed = speed;
        this.curveSide = curveSide;
        if (volley) this.chainLeft = 1;
        this.setVelocity(this.baseDir.multiply(speed));
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(TINT, (byte) 0);
        this.dataTracker.startTracking(RETURNING, false);
        this.dataTracker.startTracking(VOLLEY, false);
    }

    public int getTint() { return this.dataTracker.get(TINT); }
    public boolean isReturning() { return this.dataTracker.get(RETURNING); }
    public boolean isVolley() { return this.dataTracker.get(VOLLEY); }
    public int getSlot() { return slot; }
    public Vec3d getCenter() { return getPos().add(0, CENTER_Y, 0); }

    private void setCenter(Vec3d c) {
        this.setPosition(c.x, c.y - CENTER_Y, c.z);
    }

    // ───────────────────────── 틱 ─────────────────────────

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            Vec3d c = getCenter();
            if (trail.isEmpty() || trail.peekFirst().squaredDistanceTo(c) > 1.0E-4) trail.addFirst(c);
            while (trail.size() > TRAIL_LENGTH) trail.removeLast();
            if (age % 6 == 0) {
                getWorld().playSound(getX(), getY(), getZ(), ModSounds.RING_FLY, SoundCategory.PLAYERS, 0.25f,
                        1.1f + random.nextFloat() * 0.3f, false);
            }
            return;
        }
        Entity o = getOwner();
        if (!(o instanceof PlayerEntity owner) || !owner.isAlive() || owner.getWorld() != getWorld()) {
            discard();
            return;
        }
        if (isReturning()) {
            tickReturn(owner);
        } else {
            tickOut(owner);
        }
    }

    public List<Vec3d> getTrailPoints(float tickDelta) {
        List<Vec3d> list = new ArrayList<>(trail.size() + 1);
        list.add(getLerpedPos(tickDelta).add(0, CENTER_Y, 0));
        boolean skip = true;
        for (Vec3d p : trail) {
            if (skip) { skip = false; continue; }
            list.add(p);
        }
        return list;
    }

    private void tickOut(PlayerEntity owner) {
        outTicks++;
        if (outTicks > BandsConfig.RING_MAX_OUT || squaredDistanceTo(owner) > BandsConfig.RING_MAX_RANGE * BandsConfig.RING_MAX_RANGE) {
            startReturn();
            return;
        }
        Vec3d c = getCenter();
        if (chainTarget != null) {
            if (!chainTarget.isAlive()) chainTarget = null;
            else baseDir = chainTarget.getBoundingBox().getCenter().subtract(c).normalize();
        }
        // S 자 곡선: 옆 방향 성분이 cos 로 흔들린다 (연쇄 추적 중에는 곧게)
        Vec3d side = baseDir.crossProduct(new Vec3d(0, 1, 0));
        side = side.lengthSquared() < 1.0E-4 ? new Vec3d(1, 0, 0) : side.normalize();
        double weave = chainTarget != null ? 0 : BandsConfig.RING_CURVE * curveSide * Math.cos(outTicks * 0.42);
        Vec3d vel = baseDir.multiply(speed).add(side.multiply(weave * speed));
        setVelocity(vel);

        Vec3d end = c.add(vel);
        World world = getWorld();
        BlockHitResult block = world.raycast(new RaycastContext(c, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        Vec3d blockEnd = block.getType() == HitResult.Type.MISS ? end : block.getPos();
        EntityHitResult hit = ProjectileUtil.getEntityCollision(world, this, c, blockEnd, new Box(c, blockEnd).expand(0.6), this::canHit);
        if (hit != null) {
            setCenter(hit.getEntity().getBoundingBox().getCenter());
            onRingHit(owner, hit.getEntity());
            return;
        }
        if (block.getType() == HitResult.Type.BLOCK) {
            setCenter(block.getPos());
            if (world instanceof ServerWorld sw) {
                Vec3d p = block.getPos();
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 10, 0.1, 0.1, 0.1, 0.3);
                sw.spawnParticles(Targets.dust(getTint(), 1.0f), p.x, p.y, p.z, 6, 0.15, 0.15, 0.15, 0);
            }
            world.playSound(null, getX(), getY(), getZ(), ModSounds.RING_HIT, SoundCategory.PLAYERS, 0.7f, 1.4f);
            startReturn();
            return;
        }
        setCenter(end);
    }

    private void onRingHit(PlayerEntity owner, Entity target) {
        hitIds.add(target.getId());
        float base = isVolley() ? BandsConfig.VOLLEY_RING_DAMAGE : BandsConfig.RING_DAMAGE;
        DamageSource src = getDamageSources().thrown(this, owner);
        target.timeUntilRegen = 0;
        boolean damaged = target.damage(src, base * damageScale);
        Vec3d v = getVelocity();
        if (damaged && target instanceof LivingEntity living) {
            if (getTint() == OrbitBandsItem.TINT_AZURE) {
                living.takeKnockback(BandsConfig.AZURE_KNOCKBACK, -v.x, -v.z);
                living.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BandsConfig.AZURE_SLOW_TICKS, 1, false, false, true));
            } else {
                living.takeKnockback(0.3, -v.x, -v.z);
                living.setOnFireFor(BandsConfig.EMBER_FIRE_SECONDS);
            }
        }
        Vec3d c = target.getBoundingBox().getCenter();
        getWorld().playSound(null, c.x, c.y, c.z, ModSounds.RING_HIT, SoundCategory.PLAYERS, 1.0f, 0.9f + random.nextFloat() * 0.25f);
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(Targets.dust(getTint(), 1.4f), c.x, c.y, c.z, 12, 0.3, 0.3, 0.3, 0);
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 14, 0.25, 0.3, 0.25, 0.45);
        }
        if (chainLeft > 0) {
            LivingEntity next = Targets.nearestEnemy(getWorld(), owner, c, BandsConfig.RING_CHAIN_RADIUS, hitIds);
            if (next != null) {
                chainLeft--;
                damageScale *= BandsConfig.RING_CHAIN_FALLOFF;
                chainTarget = next;
                outTicks = Math.max(0, outTicks - 8);
                return;
            }
        }
        startReturn();
    }

    @Override
    protected boolean canHit(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive() || entity.isSpectator()) return false;
        if (Targets.isProtected(entity) || hitIds.contains(entity.getId())) return false;
        Entity owner = getOwner();
        if (entity == owner) return false;
        if (owner instanceof PlayerEntity p) {
            if (entity instanceof PlayerEntity other && !p.shouldDamagePlayer(other)) return false;
            if (entity instanceof TameableEntity t && t.isOwner(p)) return false;
            if (Targets.isFriendly(entity, p)) return false;
        }
        return super.canHit(entity);
    }

    // ───────────────────────── 귀환 ─────────────────────────

    public void startReturn() {
        if (isReturning()) return;
        dataTracker.set(RETURNING, true);
        chainTarget = null;
    }

    private void tickReturn(PlayerEntity owner) {
        returnTicks++;
        Vec3d home = BandsLogic.homePosition(owner, slot);
        Vec3d c = getCenter();
        Vec3d to = home.subtract(c);
        double dist = to.length();
        double spd = Math.min(BandsConfig.RETURN_MAX_SPEED, BandsConfig.RETURN_SPEED + returnTicks * 0.08);
        if (dist < BandsConfig.CATCH_DISTANCE || dist < spd * 1.25 || returnTicks > BandsConfig.RETURN_TIMEOUT) {
            BandsLogic.onRingReturned(owner, this);
            discard();
            return;
        }
        Vec3d desired = to.multiply(spd / dist);
        double steer = dist < BandsConfig.RETURN_DIRECT_DISTANCE || returnTicks > BandsConfig.RETURN_DIRECT_AFTER ? 1.0 : BandsConfig.RETURN_STEER;
        Vec3d v = getVelocity().lerp(desired, steer);
        if (v.lengthSquared() < 1.0E-6) v = desired;
        v = v.normalize().multiply(spd);
        setVelocity(v);
        setCenter(c.add(v));
    }

    // ───────────────────────── 기타 ─────────────────────────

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
