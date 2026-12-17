package net.skyhawk.entity;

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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.skyhawk.SkyhawkConfig;
import net.skyhawk.logic.DroneLogic;
import net.skyhawk.network.SkyhawkNet;
import net.skyhawk.registry.SkyhawkEntities;
import net.skyhawk.registry.SkyhawkSounds;
import net.tempestmaul.logic.Lightning;

import java.util.UUID;

/**
 * 윙맨 드론: 주인 어깨 뒤 위쪽을 따라다니다가, 주변 적대 몹(또는 주인이 방금 때린 상대)을 찾으면
 * 그 위를 선회하며 붉은 펄스를 쏘고 발광 표시를 붙인다. 블록을 뚫고 다니며(벽에 끼지 않게) 맞지도 않는다.
 * 움직임은 서버가 정하고 매 틱 위치를 보낸다 (클라이언트는 보간만).
 */
public class WingmanDroneEntity extends Entity {
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(WingmanDroneEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> TARGET = DataTracker.registerData(WingmanDroneEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> RECALL = DataTracker.registerData(WingmanDroneEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    private UUID ownerUuid;
    private int fireCd = 20, scanCd;
    private double orbit;

    public WingmanDroneEntity(EntityType<? extends WingmanDroneEntity> type, World world) {
        super(type, world);
        noClip = true;
    }

    public WingmanDroneEntity(ServerWorld world, ServerPlayerEntity owner) {
        this(SkyhawkEntities.WINGMAN_DRONE, world);
        ownerUuid = owner.getUuid();
        dataTracker.set(OWNER, owner.getId());
        orbit = world.random.nextDouble() * Math.PI * 2;
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(OWNER, -1);
        dataTracker.startTracking(TARGET, -1);
        dataTracker.startTracking(RECALL, false);
    }

    public int ownerId() { return dataTracker.get(OWNER); }
    public int targetId() { return dataTracker.get(TARGET); }
    public boolean isRecalling() { return dataTracker.get(RECALL); }

    public void recall() {
        dataTracker.set(RECALL, true);
        dataTracker.set(TARGET, -1);
    }

    private PlayerEntity owner() {
        return ownerUuid == null ? null : getWorld().getPlayerByUuid(ownerUuid);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            // 클라이언트: 서버 위치를 따라가기만 (부드러운 보간은 렌더러가 prev 위치로)
            return;
        }
        PlayerEntity o = owner();
        if (o == null || !o.isAlive() || o.getWorld() != getWorld() || o.squaredDistanceTo(this) > SkyhawkConfig.DRONE_LEASH * SkyhawkConfig.DRONE_LEASH
                || age > 20 * 60 * 30) {
            if (ownerUuid != null) DroneLogic.forget(ownerUuid, this);
            discard();
            return;
        }
        dataTracker.set(OWNER, o.getId());
        Vec3d pos = getPos();
        Vec3d want;
        LivingEntity t = null;
        if (isRecalling()) {
            want = o.getPos().add(0, 1.3, 0).add(Vec3d.fromPolar(0, o.getBodyYaw()).multiply(-0.4));
            if (pos.squaredDistanceTo(want) < 0.6 * 0.6) {
                DroneLogic.forget(ownerUuid, this);
                discard();
                return;
            }
        } else {
            t = currentTarget(o);
            if (--scanCd <= 0) {
                scanCd = 10;
                LivingEntity nt = findTarget(o);
                dataTracker.set(TARGET, nt == null ? -1 : nt.getId());
                t = nt;
            }
            orbit += 0.06;
            if (t != null) {
                // 대상 위를 반지름 3.5 로 선회 (주인 쪽에 치우쳐서)
                Vec3d c = t.getPos().add(0, t.getHeight() + 1.6, 0);
                Vec3d ring = new Vec3d(Math.cos(orbit) * 3.5, Math.sin(orbit * 1.7) * 0.4, Math.sin(orbit) * 3.5);
                want = c.add(ring);
                Vec3d toOwner = o.getPos().subtract(want);
                if (toOwner.length() > 14) want = want.add(toOwner.normalize().multiply(toOwner.length() - 14));
            } else {
                // 주인 오른쪽 어깨 뒤 위쪽 + 살짝 출렁임
                float yaw = o.getBodyYaw();
                Vec3d fwd = Vec3d.fromPolar(0, yaw), right = Vec3d.fromPolar(0, yaw + 90);
                want = o.getPos().add(0, o.getHeight() + 0.9 + Math.sin(age * 0.11) * 0.18, 0)
                        .add(right.multiply(0.95)).add(fwd.multiply(-0.75));
                if (net.skyhawk.logic.SkyhawkLogic.flying(o) || o.getVelocity().lengthSquared() > 0.6) want = want.add(o.getVelocity().multiply(3));
            }
        }
        Vec3d v = getVelocity();
        Vec3d d = want.subtract(pos);
        double gain = isRecalling() ? 0.16 : 0.09;
        v = v.add(d.multiply(gain)).multiply(0.8);
        double max = d.length() > 10 ? 2.6 : 1.3;
        if (v.length() > max) v = v.normalize().multiply(max);
        setVelocity(v);
        setPosition(pos.add(v));
        // 향하는 방향: 대상이 있으면 대상, 없으면 진행 방향 (멈춰 있으면 주인 시선)
        Vec3d face = t != null ? t.getEyePos().subtract(getPos()) : (v.horizontalLengthSquared() > 0.01 ? v : Vec3d.fromPolar(0, o.getYaw()));
        float yaw = (float) (MathHelper.atan2(face.z, face.x) * 180 / Math.PI) - 90f;
        float pitch = (float) (-MathHelper.atan2(face.y, face.horizontalLength()) * 180 / Math.PI);
        setYaw(MathHelper.wrapDegrees(yaw));
        setPitch(MathHelper.clamp(t != null ? pitch : (float) (-v.y * 25 + v.horizontalLength() * 12), -60f, 60f));
        if (t != null && --fireCd <= 0) {
            fireCd = SkyhawkConfig.DRONE_FIRE_INTERVAL;
            fire(o, t);
        }
        if (age % 40 == 0) getWorld().playSound(null, getX(), getY(), getZ(), SkyhawkSounds.DRONE_HUM, SoundCategory.PLAYERS, 0.25f, 1.0f);
    }

    private LivingEntity currentTarget(PlayerEntity o) {
        int id = targetId();
        if (id < 0) return null;
        Entity e = getWorld().getEntityById(id);
        if (e instanceof LivingEntity le && le.isAlive() && le.squaredDistanceTo(o) < SkyhawkConfig.DRONE_SCAN * SkyhawkConfig.DRONE_SCAN * 1.5) return le;
        dataTracker.set(TARGET, -1);
        return null;
    }

    private LivingEntity findTarget(PlayerEntity o) {
        // 주인이 방금 때린 대상이 있으면 우선
        LivingEntity last = o.getAttacking();
        if (last != null && last.isAlive() && o.age - o.getLastAttackTime() < 100 && Lightning.canPush(last, o)
                && last.squaredDistanceTo(o) < SkyhawkConfig.DRONE_SCAN * SkyhawkConfig.DRONE_SCAN) return last;
        LivingEntity atk = o.getAttacker();
        if (atk != null && atk.isAlive() && Lightning.canHurt(atk, o) && atk.squaredDistanceTo(o) < SkyhawkConfig.DRONE_SCAN * SkyhawkConfig.DRONE_SCAN) return atk;
        double r = SkyhawkConfig.DRONE_SCAN;
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : getWorld().getEntitiesByClass(LivingEntity.class, o.getBoundingBox().expand(r), e -> Lightning.canHurt(e, o))) {
            double d = e.squaredDistanceTo(o);
            if (d < bd && d < r * r && sees(e)) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    private boolean sees(LivingEntity e) {
        Vec3d a = getPos(), b = e.getEyePos();
        return getWorld().raycast(new RaycastContext(a, b, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void fire(PlayerEntity o, LivingEntity t) {
        if (!sees(t)) return;
        Vec3d at = t.getPos().add(0, t.getHeight() * 0.6, 0);
        t.timeUntilRegen = 0;
        t.damage(getDamageSources().indirectMagic(this, o), SkyhawkConfig.DRONE_DAMAGE);
        t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, SkyhawkConfig.DRONE_MARK_TICKS, 0, false, false), o);
        getWorld().playSound(null, getX(), getY(), getZ(), SkyhawkSounds.DRONE_PULSE, SoundCategory.PLAYERS, 0.8f, 1.0f + random.nextFloat() * 0.1f);
        SkyhawkNet.pulse(this, at);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 96 * 96;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient && ownerUuid != null) DroneLogic.forget(ownerUuid, this);
        super.remove(reason);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    public Box getVisibilityBoundingBox() {
        return getBoundingBox().expand(1.0);
    }
}
