package net.tempestmaul.entity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.orbitbands.logic.Targets;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.logic.Lightning;
import net.tempestmaul.logic.MaulLogic;
import net.tempestmaul.logic.Worthy;
import net.tempestmaul.registry.MaulEntities;
import net.tempestmaul.registry.MaulSounds;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 던진 폭풍추.
 *  FLYING    : 회전하며 날아간다 (아주 약한 중력). 적에 맞으면 강타 + 벼락 + 연쇄 번개 후 귀환, 블록에 맞으면 박힌다
 *  RETURNING : 블록을 뚫고 주인 손으로 곧장 돌아온다. 오는 길의 적도 친다
 *  PLANTED   : 땅·벽에 박혀 있다. 주인만 뽑을 수 있고(우클릭·다가가기·원격 귀환), 남이 다가오면 밀어낸다
 * 아이템 자체는 주인 인벤토리에 남아 있다 (NBT 로 "던짐" 표시). 엔티티는 저장하지 않는다.
 */
public class MaulEntity extends ProjectileEntity {
    public static final byte FLYING = 0, RETURNING = 1, PLANTED = 2;

    private static final TrackedData<Byte> STATE = DataTracker.registerData(MaulEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Float> PLANT_YAW = DataTracker.registerData(MaulEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> PLANT_TILT = DataTracker.registerData(MaulEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private final Set<Integer> hitIds = new HashSet<>();
    private int stateTicks;
    private BlockPos stuckIn = BlockPos.ORIGIN;

    // 클라이언트: 리본 잔상용 위치 기록 + 상태가 바뀐 시각 (박힐 때 흔들림)
    public final ArrayDeque<Vec3d> trail = new ArrayDeque<>();
    public int clientStateAge;
    private byte clientLastState = -1;

    public MaulEntity(EntityType<? extends MaulEntity> type, World world) {
        super(type, world);
    }

    public MaulEntity(World world, PlayerEntity owner, Vec3d pos, Vec3d velocity) {
        this(MaulEntities.MAUL, world);
        setOwner(owner);
        setPosition(pos.x, pos.y, pos.z);
        setVelocity(velocity);
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, FLYING);
        this.dataTracker.startTracking(PLANT_YAW, 0f);
        this.dataTracker.startTracking(PLANT_TILT, 0f);
    }

    public byte getState() { return dataTracker.get(STATE); }
    public float getPlantYaw() { return dataTracker.get(PLANT_YAW); }
    public float getPlantTilt() { return dataTracker.get(PLANT_TILT); }

    private void setState(byte s) {
        dataTracker.set(STATE, s);
        stateTicks = 0;
        this.noClip = s == RETURNING;
    }

    /** 원격 귀환 (주인이 우클릭). 박혀 있었으면 뽑히는 연출과 함께 떠오른다. */
    public void recall() {
        if (getState() == RETURNING) return;
        if (getState() == PLANTED && getWorld() instanceof ServerWorld sw) {
            BlockState st = getWorld().getBlockState(stuckIn);
            if (!st.isAir()) {
                sw.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, st), getX(), getY(), getZ(), 30, 0.3, 0.3, 0.3, 0.2);
            }
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.3, getZ(), 20, 0.3, 0.3, 0.3, 0.5);
            sw.playSound(null, getX(), getY(), getZ(), MaulSounds.RECALL, SoundCategory.PLAYERS, 1.2f, 1.0f);
            setVelocity(0, 0.6, 0);
        }
        hitIds.clear();
        setState(RETURNING);
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (world.isClient) {
            if (getState() != clientLastState) {
                clientLastState = getState();
                clientStateAge = 0;
            } else {
                clientStateAge++;
            }
            trail.addFirst(getPos().add(0, getHeight() * 0.5, 0));
            while (trail.size() > 14) trail.removeLast();
            return;
        }
        Entity o = getOwner();
        if (!(o instanceof PlayerEntity owner) || !owner.isAlive() || owner.getWorld() != world || owner.isRemoved()) {
            discard();
            return;
        }
        stateTicks++;
        switch (getState()) {
            case FLYING -> tickFlying(owner);
            case RETURNING -> tickReturning(owner);
            case PLANTED -> tickPlanted(owner);
            default -> discard();
        }
        if (age % 6 == 0 && getState() != PLANTED) {
            world.playSound(null, getX(), getY(), getZ(), MaulSounds.SPIN, SoundCategory.PLAYERS, 0.7f, 0.9f + random.nextFloat() * 0.2f);
        }
    }

    private void tickFlying(PlayerEntity owner) {
        World world = getWorld();
        Vec3d v = getVelocity().add(0, -MaulConfig.THROW_GRAVITY, 0);
        Vec3d start = getPos().add(0, getHeight() * 0.5, 0);
        Vec3d end = start.add(v);
        BlockHitResult block = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
        Vec3d blockEnd = block.getType() == HitResult.Type.MISS ? end : block.getPos();
        EntityHitResult eh = ProjectileUtil.getEntityCollision(world, this, start, blockEnd,
                new Box(start, blockEnd).expand(0.7), e -> canHitTarget(e, owner));
        if (eh != null && eh.getEntity() instanceof LivingEntity target) {
            onHitTarget(owner, target, v);
            setPosition(eh.getPos().subtract(0, getHeight() * 0.5, 0));
            setVelocity(v.multiply(-0.3).add(0, 0.25, 0));
            setState(RETURNING);
            return;
        }
        if (block.getType() == HitResult.Type.BLOCK) {
            plant(owner, block, v);
            return;
        }
        setVelocity(v);
        setPosition(getPos().add(v));
        if (world instanceof ServerWorld sw && age % 2 == 0) {
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.35, getZ(), 2, 0.15, 0.15, 0.15, 0.05);
        }
        if (stateTicks > MaulConfig.THROW_MAX_TICKS || getY() < world.getBottomY() - 8) setState(RETURNING);
    }

    private boolean canHitTarget(Entity e, PlayerEntity owner) {
        if (!(e instanceof LivingEntity le) || !le.isAlive() || e.isSpectator() || hitIds.contains(e.getId())) return false;
        if (Targets.isProtected(e) || Targets.isFriendly(e, owner)) return false;
        return !(e instanceof PlayerEntity p && (!owner.shouldDamagePlayer(p) || p.isCreative()));
    }

    private void onHitTarget(PlayerEntity owner, LivingEntity target, Vec3d v) {
        ServerWorld sw = (ServerWorld) getWorld();
        hitIds.add(target.getId());
        target.timeUntilRegen = 0;
        DamageSource src = sw.getDamageSources().playerAttack(owner);
        target.damage(src, MaulConfig.THROW_DAMAGE);
        Vec3d dir = v.lengthSquared() < 1.0E-6 ? owner.getRotationVec(1f) : v.normalize();
        target.takeKnockback(MaulConfig.THROW_KNOCKBACK, -dir.x, -dir.z);
        target.addVelocity(0, 0.35, 0);
        target.velocityModified = true;
        Vec3d c = target.getBoundingBox().getCenter();
        sw.spawnParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 30, 0.3, 0.4, 0.3, 0.7);
        sw.playSound(null, c.x, c.y, c.z, MaulSounds.HIT, SoundCategory.PLAYERS, 1.3f, 0.9f + random.nextFloat() * 0.15f);
        // 맞힌 자리에 벼락 + 주변으로 튀는 연쇄 번개
        Lightning.strike(sw, owner, target.getPos(), MaulConfig.THROW_BOLT_DAMAGE, 2.0, 0.6, 0.8f);
        Lightning.chainFrom(sw, owner, List.of(target), MaulConfig.THROW_CHAIN_HOPS);
    }

    private void plant(PlayerEntity owner, BlockHitResult hit, Vec3d v) {
        ServerWorld sw = (ServerWorld) getWorld();
        Vec3d at = hit.getPos();
        Vec3d n = Vec3d.of(hit.getSide().getVector());
        // 머리가 블록에 묻히도록 살짝 안쪽에, 엔티티 중심 기준
        Vec3d pos = at.subtract(n.multiply(0.15)).subtract(0, getHeight() * 0.5, 0);
        setPosition(pos);
        setVelocity(Vec3d.ZERO);
        stuckIn = hit.getBlockPos();
        float yaw = (float) (MathHelper.atan2(v.x, v.z) * MathHelper.DEGREES_PER_RADIAN);
        dataTracker.set(PLANT_YAW, yaw);
        // 바닥이면 자루가 곧게 서고, 벽이면 자루가 벽에서 튀어나오게 기운다
        dataTracker.set(PLANT_TILT, hit.getSide().getAxis().isVertical() ? (float) (random.nextGaussian() * 6.0) : 80f);
        setState(PLANTED);

        BlockState st = sw.getBlockState(stuckIn);
        if (!st.isAir()) sw.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, st), at.x, at.y, at.z, 40, 0.4, 0.2, 0.4, 0.25);
        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 30, 0.4, 0.3, 0.4, 0.6);
        sw.spawnParticles(ParticleTypes.CLOUD, at.x, at.y + 0.1, at.z, 12, 0.5, 0.05, 0.5, 0.05);
        sw.playSound(null, at.x, at.y, at.z, MaulSounds.PLANT, SoundCategory.PLAYERS, 1.4f, 0.9f + random.nextFloat() * 0.15f);
        Lightning.shockwave(sw, owner, at, MaulConfig.PLANT_IMPACT_RADIUS, MaulConfig.PLANT_IMPACT_DAMAGE, 0.8);
    }

    private void tickReturning(PlayerEntity owner) {
        World world = getWorld();
        Vec3d hand = MaulLogic.handPosition(owner);
        Vec3d center = getPos().add(0, getHeight() * 0.5, 0);
        Vec3d to = hand.subtract(center);
        double dist = to.length();
        double speed = Math.min(MaulConfig.RETURN_MAX_SPEED,
                MaulConfig.RETURN_SPEED + stateTicks * 0.08 + Math.max(0, dist - 20) * 0.05);
        // 뽑힌 직후 잠깐 떠올랐다가 날아온다
        if (stateTicks <= 3 && getVelocity().y > 0.3) {
            setPosition(getPos().add(getVelocity()));
            setVelocity(getVelocity().multiply(0.6));
            return;
        }
        if (dist < Math.max(MaulConfig.CATCH_DISTANCE, speed * 1.2) || stateTicks > MaulConfig.RETURN_TIMEOUT) {
            MaulLogic.onCatch(owner, this);
            discard();
            return;
        }
        Vec3d v = to.multiply(speed / dist);
        // 오는 길의 적
        Vec3d end = center.add(v);
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(center, end).expand(0.8), le -> canHitTarget(le, owner))) {
            Vec3d c = e.getBoundingBox().getCenter();
            if (distToSegment(c, center, end) > 0.8 + e.getWidth() * 0.5) continue;
            hitIds.add(e.getId());
            e.timeUntilRegen = 0;
            e.damage(world.getDamageSources().playerAttack(owner), MaulConfig.RETURN_DAMAGE);
            Vec3d side = v.normalize();
            e.takeKnockback(MaulConfig.RETURN_KNOCKBACK, -side.x, -side.z);
            if (world instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 18, 0.25, 0.3, 0.25, 0.5);
                sw.playSound(null, c.x, c.y, c.z, MaulSounds.HIT, SoundCategory.PLAYERS, 0.9f, 1.15f);
            }
        }
        setVelocity(v);
        setPosition(getPos().add(v));
        if (world instanceof ServerWorld sw && age % 2 == 0) {
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.35, getZ(), 2, 0.15, 0.15, 0.15, 0.05);
        }
        if (stateTicks == 1) world.playSound(null, getX(), getY(), getZ(), MaulSounds.RETURN, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    private void tickPlanted(PlayerEntity owner) {
        World world = getWorld();
        setVelocity(Vec3d.ZERO);
        // 박힌 블록이 사라지면 다시 떨어진다
        if (world.getBlockState(stuckIn).isAir() && stateTicks > 2) {
            setVelocity(0, -0.2, 0);
            setState(FLYING);
            return;
        }
        Vec3d c = getPos().add(0, getHeight() * 0.5, 0);
        // 주인이 다가오면 자동으로 손에
        if (owner.squaredDistanceTo(c) < 1.6 * 1.6 && stateTicks > 10) {
            MaulLogic.onCatch(owner, this);
            discard();
            return;
        }
        if (stateTicks % 4 == 0) {
            for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, getBoundingBox().expand(MaulConfig.PLANT_REPEL_RADIUS),
                    le -> le != owner && le.isAlive() && !le.isSpectator())) {
                Vec3d away = e.getPos().subtract(c);
                away = new Vec3d(away.x, 0, away.z);
                if (away.lengthSquared() < 1.0E-4) away = new Vec3d(1, 0, 0);
                away = away.normalize();
                e.takeKnockback(MaulConfig.PLANT_REPEL, -away.x, -away.z);
                e.velocityModified = true;
                if (world instanceof ServerWorld sw) {
                    Vec3d ec = e.getBoundingBox().getCenter();
                    sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, ec.x, ec.y, ec.z, 6, 0.2, 0.3, 0.2, 0.3);
                }
            }
        }
        if (world instanceof ServerWorld sw && stateTicks % 10 == 0) {
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 3, 0.2, 0.3, 0.2, 0.15);
        }
    }

    private static double distToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double l2 = ab.lengthSquared();
        if (l2 < 1.0E-8) return p.distanceTo(a);
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / l2, 0, 1);
        return p.distanceTo(a.add(ab.multiply(t)));
    }

    // ───────────────────────── 상호작용 ─────────────────────────

    /** 박힌 망치를 우클릭: 주인이면 뽑아 들고, 남이면 망치가 거부한다. */
    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (getState() != PLANTED) return ActionResult.PASS;
        if (getWorld().isClient) return ActionResult.SUCCESS;
        Entity o = getOwner();
        if (player == o) {
            MaulLogic.onCatch(player, this);
            discard();
        } else if (player instanceof ServerPlayerEntity sp && o instanceof PlayerEntity owner) {
            net.minecraft.item.ItemStack stack = TempestMaulItem.held(owner);
            Worthy.reject(sp, stack.isEmpty() ? findOwnerStack(owner) : stack);
        }
        return ActionResult.SUCCESS;
    }

    private net.minecraft.item.ItemStack findOwnerStack(PlayerEntity owner) {
        for (int i = 0; i < owner.getInventory().size(); i++) {
            net.minecraft.item.ItemStack s = owner.getInventory().getStack(i);
            if (TempestMaulItem.isMaul(s) && getUuid().equals(TempestMaulItem.getEntityId(s))) return s;
        }
        return net.minecraft.item.ItemStack.EMPTY;
    }

    @Override
    public boolean canHit() {
        return getState() == PLANTED;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 160 * 160;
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
