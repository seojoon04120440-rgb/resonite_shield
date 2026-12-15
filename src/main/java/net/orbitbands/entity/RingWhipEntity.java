package net.orbitbands.entity;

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
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.orbitbands.BandsConfig;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.logic.Targets;
import net.orbitbands.registry.ModEntities;
import net.orbitbands.registry.ModSounds;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * 에너지 채찍 / 그래플.
 * 고리 다섯 개가 일렬로 이어져 시선 방향으로 뻗는다(4틱).
 *  - 끝이 적에 닿으면: 피해 + 내 앞으로 끌어당김
 *  - 끝이 블록에 닿으면: 그 자리에 꽂혀 시전자를 빠르게 끌어당김 (와이어 그래플). 웅크리거나 V 를 다시 누르면 놓는다.
 *  - 아무것도 없으면 끝까지 뻗었다가 거둬들인다.
 * 엔티티 위치는 늘 시전자 위치에 둔다 (시전자가 보이면 채찍도 그려지도록). 끝점은 TIP 으로 동기화한다.
 */
public class RingWhipEntity extends ProjectileEntity {
    public static final byte EXTENDING = 0, LATCHED_BLOCK = 1, LATCHED_ENTITY = 2, RETRACTING = 3;

    private static final TrackedData<Byte> STATE = DataTracker.registerData(RingWhipEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> TINT = DataTracker.registerData(RingWhipEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Float> PROGRESS = DataTracker.registerData(RingWhipEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Vector3f> TIP = DataTracker.registerData(RingWhipEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Integer> HOOKED = DataTracker.registerData(RingWhipEntity.class, TrackedDataHandlerRegistry.INTEGER);

    // 서버
    @Nullable private Entity hitEntity;
    private boolean hitBlock;
    private int stateTicks;
    private boolean damaged;

    // 클라이언트 보간용
    public float prevProgress;

    public RingWhipEntity(EntityType<? extends RingWhipEntity> type, World world) {
        super(type, world);
        this.setNoGravity(true);
        this.noClip = true;
    }

    public RingWhipEntity(World world, PlayerEntity owner, int tint) {
        this(ModEntities.WHIP, world);
        this.setOwner(owner);
        this.dataTracker.set(TINT, (byte) tint);
        this.setPosition(owner.getX(), owner.getY(), owner.getZ());

        // 시선 방향으로 무엇에 닿는지 미리 정한다
        Vec3d eye = owner.getEyePos();
        Vec3d look = owner.getRotationVec(1.0f);
        Vec3d far = eye.add(look.multiply(BandsConfig.WHIP_RANGE));
        BlockHitResult block = world.raycast(new RaycastContext(eye, far, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, owner));
        Vec3d end = block.getType() == HitResult.Type.MISS ? far : block.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(owner, eye, end, owner.getBoundingBox().stretch(end.subtract(eye)).expand(1.0),
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && !Targets.isProtected(e) && !Targets.isFriendly(e, owner)
                        && !(e instanceof PlayerEntity p && !owner.shouldDamagePlayer(p)), end.squaredDistanceTo(eye));
        Vec3d tip;
        if (eh != null) {
            hitEntity = eh.getEntity();
            tip = eh.getEntity().getBoundingBox().getCenter();
        } else if (block.getType() == HitResult.Type.BLOCK) {
            hitBlock = true;
            tip = block.getPos();
        } else {
            tip = end;
        }
        this.dataTracker.set(TIP, new Vector3f((float) tip.x, (float) tip.y, (float) tip.z));
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(STATE, EXTENDING);
        this.dataTracker.startTracking(TINT, (byte) 0);
        this.dataTracker.startTracking(PROGRESS, 0f);
        this.dataTracker.startTracking(TIP, new Vector3f());
        this.dataTracker.startTracking(HOOKED, -1);
    }

    public byte getState() { return dataTracker.get(STATE); }
    public int getTint() { return dataTracker.get(TINT); }
    public float getProgress() { return dataTracker.get(PROGRESS); }
    public int getHookedId() { return dataTracker.get(HOOKED); }

    public Vec3d getTip() {
        Vector3f v = dataTracker.get(TIP);
        return new Vec3d(v.x, v.y, v.z);
    }

    private void setTip(Vec3d p) {
        dataTracker.set(TIP, new Vector3f((float) p.x, (float) p.y, (float) p.z));
    }

    public boolean isGrappling() {
        return getState() == LATCHED_BLOCK;
    }

    /** V 를 다시 누르거나 웅크리면 놓는다. */
    public void release() {
        if (getState() != RETRACTING) setState(RETRACTING);
    }

    private void setState(byte s) {
        dataTracker.set(STATE, s);
        stateTicks = 0;
    }

    @Override
    public void tick() {
        prevProgress = getProgress();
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
        stateTicks++;
        if (getState() == LATCHED_BLOCK) BandsLogic.grantSafeFall(owner);
        float p = getProgress();

        switch (getState()) {
            case EXTENDING -> {
                p = Math.min(1f, p + BandsConfig.WHIP_EXTEND_PER_TICK);
                dataTracker.set(PROGRESS, p);
                if (hitEntity != null && hitEntity.isAlive()) setTip(hitEntity.getBoundingBox().getCenter());
                if (p >= 1f) onReach(owner);
            }
            case LATCHED_ENTITY -> {
                if (hitEntity == null || !hitEntity.isAlive() || stateTicks > BandsConfig.WHIP_ENTITY_HOLD) {
                    setState(RETRACTING);
                    break;
                }
                // 내 앞 2블록 지점으로 끌어온다
                Vec3d front = owner.getPos().add(owner.getRotationVec(1f).multiply(2.0)).add(0, 0.2, 0);
                Vec3d pull = front.subtract(hitEntity.getPos());
                double d = pull.length();
                if (d > 0.6) {
                    Vec3d v = pull.normalize().multiply(Math.min(BandsConfig.WHIP_PULL_ENTITY, d * 0.45));
                    hitEntity.setVelocity(v.x, Math.max(v.y, 0.12), v.z);
                    hitEntity.velocityModified = true;
                }
                setTip(hitEntity.getBoundingBox().getCenter());
            }
            case LATCHED_BLOCK -> {
                Vec3d anchor = getTip();
                Vec3d to = anchor.subtract(owner.getPos().add(0, owner.getHeight() * 0.5, 0));
                double d = to.length();
                if (d < BandsConfig.GRAPPLE_ARRIVE || stateTicks > BandsConfig.GRAPPLE_MAX_TICKS || owner.isSneaking()) {
                    owner.fallDistance = 0f;
                    BandsLogic.grantSafeFall(owner);   // 공중에서 놓아도 착지할 때까지 낙하 피해 없음
                    // 도착하면 살짝 위로 튕겨 올라 벽/턱에 올라서기 쉽게
                    if (d < BandsConfig.GRAPPLE_ARRIVE) {
                        owner.setVelocity(owner.getVelocity().multiply(0.35).add(0, 0.42, 0));
                        owner.velocityModified = true;
                    }
                    setState(RETRACTING);
                    break;
                }
                Vec3d v = to.normalize().multiply(Math.min(BandsConfig.GRAPPLE_SPEED, 0.35 + d * 0.22));
                owner.setVelocity(v.x, v.y + 0.04, v.z);
                owner.velocityModified = true;
                owner.fallDistance = 0f;
                if (stateTicks % 4 == 0) {
                    getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), ModSounds.GRAPPLE_ZIP, SoundCategory.PLAYERS, 0.5f, 1.2f);
                }
            }
            case RETRACTING -> {
                p = Math.max(0f, p - BandsConfig.WHIP_RETRACT_PER_TICK);
                dataTracker.set(PROGRESS, p);
                if (p <= 0f) discard();
            }
            default -> discard();
        }
        if (age > 200) discard();
    }

    private void onReach(PlayerEntity owner) {
        World world = getWorld();
        Vec3d tip = getTip();
        world.playSound(null, tip.x, tip.y, tip.z, ModSounds.WHIP_CRACK, SoundCategory.PLAYERS, 1.0f, 0.95f + random.nextFloat() * 0.15f);
        if (world instanceof ServerWorld sw) {
            sw.spawnParticles(Targets.dust(getTint(), 1.5f), tip.x, tip.y, tip.z, 14, 0.25, 0.25, 0.25, 0);
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 16, 0.2, 0.2, 0.2, 0.5);
        }
        if (hitEntity != null && hitEntity.isAlive()) {
            if (!damaged) {
                damaged = true;
                DamageSource src = getDamageSources().playerAttack(owner);
                hitEntity.timeUntilRegen = 0;
                hitEntity.damage(src, BandsConfig.WHIP_DAMAGE);
            }
            dataTracker.set(HOOKED, hitEntity.getId());
            world.playSound(null, tip.x, tip.y, tip.z, ModSounds.WHIP_LATCH, SoundCategory.PLAYERS, 0.9f, 1.0f);
            setState(LATCHED_ENTITY);
        } else if (hitBlock) {
            world.playSound(null, tip.x, tip.y, tip.z, ModSounds.WHIP_LATCH, SoundCategory.PLAYERS, 1.0f, 0.8f);
            setState(LATCHED_BLOCK);
        } else {
            setState(RETRACTING);
        }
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
