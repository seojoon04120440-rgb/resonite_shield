package net.resonite.shield.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.logic.ShieldActions;
import net.resonite.shield.registry.ModEntities;
import net.resonite.shield.registry.ModSounds;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 날아가는 레조나이트 방패.
 * 서버가 이동·도탄·연쇄·귀환을 모두 결정하고, 클라이언트는 위치를 받아 그리기만 한다(잔상 리본 기록 포함).
 */
public class ResoniteShieldEntity extends ProjectileEntity {
    public static final float CENTER_Y = 0.15f;

    private static final TrackedData<Boolean> RETURNING =
            DataTracker.registerData(ResoniteShieldEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<ItemStack> STACK =
            DataTracker.registerData(ResoniteShieldEntity.class, TrackedDataHandlerRegistry.ITEM_STACK);

    private static final Vector3f CYAN = new Vector3f(0.35f, 0.85f, 1.0f);
    private static final Vector3f VIOLET = new Vector3f(0.7f, 0.4f, 1.0f);

    // ── 서버 상태 ──
    private int outTicks;
    private int returnTicks;
    private int bouncesLeft = ShieldConfig.MAX_BLOCK_BOUNCES;
    private int chainLeft = ShieldConfig.MAX_CHAIN;
    private float damageScale = 1.0f;
    private boolean firstHitDone;
    private final Set<Integer> hitIds = new HashSet<>();
    private final Set<Integer> returnHitIds = new HashSet<>();
    @Nullable private Entity chainTarget;

    // ── 클라이언트 상태 (잔상 리본) ──
    public static final int TRAIL_LENGTH = 16;
    private final Deque<Vec3d> trail = new ArrayDeque<>();

    public ResoniteShieldEntity(EntityType<? extends ResoniteShieldEntity> type, World world) {
        super(type, world);
        this.setNoGravity(true);
    }

    public ResoniteShieldEntity(World world, LivingEntity owner, ItemStack displayStack) {
        this(ModEntities.RESONITE_SHIELD, world);
        this.setOwner(owner);
        ItemStack copy = displayStack.copy();
        copy.setCount(1);
        this.dataTracker.set(STACK, copy);
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(RETURNING, false);
        this.dataTracker.startTracking(STACK, ItemStack.EMPTY);
    }

    public boolean isReturning() {
        return this.dataTracker.get(RETURNING);
    }

    public ItemStack getDisplayStack() {
        return this.dataTracker.get(STACK);
    }

    public Vec3d getCenter() {
        return this.getPos().add(0, CENTER_Y, 0);
    }

    // ───────────────────────── 틱 ─────────────────────────

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            clientTick();
        } else {
            serverTick();
        }
    }

    private void clientTick() {
        Vec3d c = getCenter();
        if (trail.isEmpty() || trail.peekFirst().squaredDistanceTo(c) > 1.0E-4) {
            trail.addFirst(c);
        }
        while (trail.size() > TRAIL_LENGTH) trail.removeLast();

        if (this.age % 5 == 0) {
            this.getWorld().playSound(getX(), getY(), getZ(), ModSounds.SHIELD_FLY, SoundCategory.PLAYERS,
                    0.35f, 0.9f + this.random.nextFloat() * 0.25f, false);
        }
        if (this.random.nextInt(3) == 0) {
            this.getWorld().addParticle(ParticleTypes.ELECTRIC_SPARK,
                    c.x + (random.nextDouble() - 0.5) * 0.6, c.y, c.z + (random.nextDouble() - 0.5) * 0.6,
                    0, 0, 0);
        }
    }

    /** 렌더러용: 현재 보간 위치 + 지난 틱들의 위치. */
    public List<Vec3d> getTrailPoints(float tickDelta) {
        List<Vec3d> list = new ArrayList<>(trail.size() + 1);
        list.add(this.getLerpedPos(tickDelta).add(0, CENTER_Y, 0));
        boolean skipFirst = true;
        for (Vec3d p : trail) {
            if (skipFirst) { skipFirst = false; continue; } // 첫 점은 보간 위치보다 앞서 있어 건너뜀
            list.add(p);
        }
        return list;
    }

    private void serverTick() {
        Entity ownerEntity = this.getOwner();
        if (!(ownerEntity instanceof PlayerEntity owner) || !owner.isAlive() || owner.getWorld() != this.getWorld()) {
            this.discard();
            return;
        }

        if (isReturning()) {
            tickReturn(owner);
            return;
        }

        outTicks++;
        if (outTicks > ShieldConfig.MAX_OUT_TICKS
                || this.squaredDistanceTo(owner) > ShieldConfig.MAX_RANGE * ShieldConfig.MAX_RANGE) {
            startReturn();
            return;
        }

        // 연쇄 대상 추적 (살짝 유도)
        if (chainTarget != null) {
            if (!chainTarget.isAlive() || chainTarget.isRemoved()) {
                chainTarget = null;
            } else {
                Vec3d to = chainTarget.getBoundingBox().getCenter().subtract(getCenter());
                double speed = Math.max(getVelocity().length(), ShieldConfig.CHAIN_SPEED);
                setVelocity(to.normalize().multiply(speed));
            }
        }

        sweepMove(owner);
    }

    /** 한 틱 이동을 선분으로 쓸어 보며 블록 반사와 엔티티 타격을 처리한다. */
    private void sweepMove(PlayerEntity owner) {
        World world = this.getWorld();
        Vec3d start = getCenter();
        Vec3d vel = getVelocity();
        double remaining = 1.0;

        for (int guard = 0; guard < 4 && remaining > 1.0E-3; guard++) {
            Vec3d end = start.add(vel.multiply(remaining));
            BlockHitResult blockHit = world.raycast(new RaycastContext(start, end,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
            Vec3d blockEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getPos();

            Box sweep = new Box(start, blockEnd).expand(0.6);
            EntityHitResult entityHit = ProjectileUtil.getEntityCollision(world, this, start, blockEnd, sweep, this::canHit);

            if (entityHit != null) {
                setCenter(entityHit.getPos());
                onShieldHitEntity(owner, entityHit.getEntity());
                return;
            }

            if (blockHit.getType() == HitResult.Type.BLOCK) {
                double travelled = start.distanceTo(blockHit.getPos());
                double full = vel.multiply(remaining).length();
                remaining *= full < 1.0E-6 ? 0 : Math.max(0, 1.0 - travelled / full);

                Vec3d n = Vec3d.of(blockHit.getSide().getVector());
                Vec3d reflected = vel.subtract(n.multiply(2.0 * vel.dotProduct(n))).multiply(ShieldConfig.BOUNCE_DAMPING);
                start = blockHit.getPos().add(n.multiply(0.08));
                vel = reflected;
                onRicochet(owner, start, n);

                if (bouncesLeft < 0) {
                    setCenter(start);
                    setVelocity(vel);
                    startReturn();
                    return;
                }
                // 튕긴 뒤 앞쪽에 적이 있으면 그쪽으로 꺾는다
                LivingEntity seek = findTarget(owner, start, ShieldConfig.BOUNCE_SEEK_RADIUS, vel.normalize(), ShieldConfig.BOUNCE_SEEK_COS);
                if (seek != null) {
                    chainTarget = seek;
                    vel = seek.getBoundingBox().getCenter().subtract(start).normalize().multiply(Math.max(vel.length(), ShieldConfig.CHAIN_SPEED));
                }
                continue;
            }

            start = end;
            break;
        }

        setCenter(start);
        setVelocity(vel);
    }

    private void setCenter(Vec3d c) {
        this.setPosition(c.x, c.y - CENTER_Y, c.z);
    }

    private void onRicochet(PlayerEntity owner, Vec3d at, Vec3d normal) {
        bouncesLeft--;
        playServerSound(ModSounds.SHIELD_RICOCHET, 1.0f, 0.95f + this.random.nextFloat() * 0.2f);
        if (this.getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, 0.15, 0.15, 0.15, 0.35);
            sw.spawnParticles(new DustParticleEffect(CYAN, 1.3f), at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.0);
            sw.spawnParticles(ParticleTypes.FLASH, at.x + normal.x * 0.1, at.y + normal.y * 0.1, at.z + normal.z * 0.1, 1, 0, 0, 0, 0);
        }
    }

    private void onShieldHitEntity(PlayerEntity owner, Entity target) {
        hitIds.add(target.getId());

        float damage = ShieldConfig.HIT_DAMAGE * damageScale;
        DamageSource source = this.getDamageSources().thrown(this, owner);
        target.timeUntilRegen = 0;
        boolean damaged = target.damage(source, damage);
        Vec3d vel = getVelocity();
        if (damaged && target instanceof LivingEntity living) {
            living.takeKnockback(ShieldConfig.HIT_KNOCKBACK, -vel.x, -vel.z);
        }

        Vec3d c = target.getBoundingBox().getCenter();
        playServerSound(ModSounds.SHIELD_IMPACT, 1.1f, 0.9f + this.random.nextFloat() * 0.2f);
        if (this.getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(new DustParticleEffect(VIOLET, 1.5f), c.x, c.y, c.z, 12, 0.3, 0.3, 0.3, 0.0);
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 18, 0.25, 0.3, 0.25, 0.5);
            sw.spawnParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }

        firstHitDone = true;
        // 다음 연쇄 대상
        if (chainLeft > 0) {
            LivingEntity next = findTarget(owner, c, ShieldConfig.CHAIN_RADIUS, null, -1.0);
            if (next != null) {
                chainLeft--;
                damageScale *= ShieldConfig.CHAIN_FALLOFF;
                chainTarget = next;
                Vec3d to = next.getBoundingBox().getCenter().subtract(getCenter());
                setVelocity(to.normalize().multiply(ShieldConfig.CHAIN_SPEED));
                outTicks = Math.max(0, outTicks - 8); // 연쇄 중에는 비행 시간을 조금 늘려 준다
                return;
            }
        }
        startReturn();
    }

    /** 연쇄/추적 대상: 적대적이거나 시전자를 노리는 생물 중 가장 가까운 것. 벽 너머는 제외. */
    @Nullable
    private LivingEntity findTarget(PlayerEntity owner, Vec3d from, double radius, @Nullable Vec3d dir, double minCos) {
        Box area = new Box(from, from).expand(radius);
        List<LivingEntity> candidates = this.getWorld().getEntitiesByClass(LivingEntity.class, area,
                e -> e.isAlive() && e != owner && !hitIds.contains(e.getId()) && isEnemyOf(e, owner));
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : candidates) {
            Vec3d to = e.getBoundingBox().getCenter().subtract(from);
            double d = to.lengthSquared();
            if (d > radius * radius || d >= bestDist) continue;
            if (dir != null && to.normalize().dotProduct(dir) < minCos) continue;
            if (!hasClearPath(from, e.getBoundingBox().getCenter())) continue;
            best = e;
            bestDist = d;
        }
        return best;
    }

    private boolean hasClearPath(Vec3d from, Vec3d to) {
        BlockHitResult r = this.getWorld().raycast(new RaycastContext(from, to,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        return r.getType() == HitResult.Type.MISS;
    }

    public static boolean isEnemyOf(LivingEntity e, PlayerEntity owner) {
        if (e instanceof PlayerEntity) return false; // 연쇄는 플레이어에게 번지지 않는다 (직접 맞히는 것은 PvP 규칙을 따름)
        if (e instanceof TameableEntity t && t.isTamed()) return false;
        if (e instanceof Monster) return true;
        if (e instanceof MobEntity mob && mob.getTarget() == owner) return true;
        return e instanceof Angerable angry && owner.getUuid().equals(angry.getAngryAt());
    }

    /**
     * 던진 방패가 맞히지 않는 대상: 주민·떠돌이 상인, 철/눈 골렘, 알레이, 갑옷 거치대.
     * (1.1.2: 마을에서 던지면 주민이 맞아 죽는 일이 있었다. 쉴드 배시는 바닐라 근접처럼 그대로 맞는다.)
     */
    public static boolean isProtected(Entity e) {
        return e instanceof MerchantEntity
                || (e instanceof GolemEntity && !(e instanceof Monster))
                || e instanceof AllayEntity
                || e instanceof ArmorStandEntity;
    }

    @Override
    protected boolean canHit(Entity entity) {
        if (!(entity instanceof LivingEntity living) || !living.isAlive() || entity.isSpectator()) return false;
        if (isProtected(entity)) return false;
        Entity owner = this.getOwner();
        if (entity == owner) return false;
        if (hitIds.contains(entity.getId())) return false;
        if (owner instanceof PlayerEntity player) {
            if (entity instanceof PlayerEntity other && !player.shouldDamagePlayer(other)) return false;
            if (entity instanceof TameableEntity tame && tame.isOwner(player)) return false;
        }
        return super.canHit(entity);
    }

    // ───────────────────────── 귀환 ─────────────────────────

    public void startReturn() {
        if (isReturning()) return;
        this.dataTracker.set(RETURNING, true);
        this.chainTarget = null;
        this.noClip = true;
        playServerSound(ModSounds.SHIELD_RECALL, 0.8f, 1.0f + this.random.nextFloat() * 0.1f);
    }

    private void tickReturn(PlayerEntity owner) {
        returnTicks++;
        Vec3d target = owner.getPos().add(0, owner.getHeight() * 0.62, 0);
        Vec3d c = getCenter();
        Vec3d to = target.subtract(c);
        double dist = to.length();
        double speed = Math.min(ShieldConfig.RETURN_MAX_SPEED, ShieldConfig.RETURN_SPEED + returnTicks * ShieldConfig.RETURN_ACCEL);

        // 한 틱에 닿을 거리면 바로 받는다 (속도보다 조금 넉넉하게 잡아 지나쳐 버리는 일을 막는다)
        if (dist < ShieldConfig.CATCH_DISTANCE || dist < speed * 1.25 || returnTicks > ShieldConfig.RETURN_TIMEOUT) {
            ShieldActions.catchShield(owner, this);
            this.discard();
            return;
        }

        Vec3d desired = to.multiply(speed / dist);
        // 멀리서는 부드럽게 휘어 돌아오지만, 가까워지거나 오래 걸리면 곧장 날아온다.
        // (1.1.1 수정: 실내처럼 바로 앞 벽에 튕겨 가까이서 귀환이 시작되면, 회전 반경 때문에 시전자 둘레를 계속 맴돌았다)
        double steer = dist < ShieldConfig.RETURN_DIRECT_DISTANCE || returnTicks > ShieldConfig.RETURN_DIRECT_AFTER
                ? 1.0 : ShieldConfig.RETURN_STEER;
        Vec3d v = getVelocity().lerp(desired, steer);
        if (v.lengthSquared() < 1.0E-6) v = desired;
        v = v.normalize().multiply(speed);

        // 돌아오는 길에 스치는 적 (적대적인 대상만, 한 번씩)
        Vec3d end = c.add(v);
        EntityHitResult hit = ProjectileUtil.getEntityCollision(getWorld(), this, c, end, new Box(c, end).expand(0.6),
                e -> e instanceof LivingEntity le && le.isAlive() && !returnHitIds.contains(e.getId()) && isEnemyOf(le, owner));
        if (hit != null) {
            returnHitIds.add(hit.getEntity().getId());
            hit.getEntity().timeUntilRegen = 0;
            if (hit.getEntity().damage(getDamageSources().thrown(this, owner), ShieldConfig.RETURN_HIT_DAMAGE)
                    && hit.getEntity() instanceof LivingEntity le) {
                le.takeKnockback(0.35, -v.x, -v.z);
            }
            playServerSound(ModSounds.SHIELD_IMPACT, 0.7f, 1.3f);
        }

        setVelocity(v);
        setCenter(end);
    }

    // ───────────────────────── 기타 ─────────────────────────

    private void playServerSound(SoundEvent sound, float volume, float pitch) {
        this.getWorld().playSound(null, getX(), getY(), getZ(), sound, SoundCategory.PLAYERS, volume, pitch);
    }

    public boolean hasHitAnything() {
        return firstHitDone;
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
