package net.grapple.entity;

import net.grapple.combat.CombatWebMode;
import net.grapple.combat.WebbedEffectHandler;
import net.grapple.registry.GrappleEntities;
import net.grapple.registry.GrappleSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.tempestmaul.logic.Lightning;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 전투 웹 탄환 (4종).
 *  WEB_SHOT    : 곧게 빠르게 → 생물에 맞으면 4초 결박 (+2 피해)
 *  WEB_YANK    : 맞은 생물·떨어진 아이템을 줄로 이어 내 앞으로 끌어온다 (최대 10틱). 이미 결박된 적이면 결박을 찢으며 +6 견인 충격
 *  TASER_WEB   : 맞은 적 +6 감전 & 경직, 반경 5 안 최대 4마리에 연쇄 감전 (+4, 경직), 푸른 아크
 *  WEB_GRENADE : 포물선 → 블록·생물에 닿으면 터지며 반경 4.5 모든 적 결박 (+2)
 */
public class CombatWebProjectileEntity extends ThrownEntity {
    private static final TrackedData<Byte> MODE = DataTracker.registerData(CombatWebProjectileEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Integer> LINKED = DataTracker.registerData(CombatWebProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> OVERSIZED = DataTracker.registerData(CombatWebProjectileEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    public static final float SHOT_DAMAGE = 2f, YANK_SHATTER_DAMAGE = 6f, TASER_DAMAGE = 6f, TASER_CHAIN_DAMAGE = 4f, GRENADE_DAMAGE = 2f;
    public static final double TASER_RADIUS = 5.0, GRENADE_RADIUS = 4.5;
    public static final int TASER_CHAIN = 4, YANK_TICKS = 10;

    private static final DustParticleEffect WEB = new DustParticleEffect(new Vector3f(0.95f, 0.97f, 1f), 1.0f);
    private static final DustParticleEffect SPARK = new DustParticleEffect(new Vector3f(0.35f, 0.7f, 1f), 0.9f);

    private int linkedAge = -1;

    public CombatWebProjectileEntity(EntityType<? extends CombatWebProjectileEntity> type, World world) {
        super(type, world);
    }

    public static CombatWebProjectileEntity create(LivingEntity owner, CombatWebMode mode) {
        CombatWebProjectileEntity e = new CombatWebProjectileEntity(GrappleEntities.COMBAT_WEB, owner.getWorld());
        e.setOwner(owner);
        e.dataTracker.set(MODE, (byte) mode.ordinal());
        Vec3d look = owner.getRotationVec(1f);
        float yaw = owner.getBodyYaw() * 0.017453292f;
        Vec3d right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3d start = owner.getEyePos().add(look.multiply(0.5)).add(right.multiply(0.3)).add(0, -0.25, 0);
        e.refreshPositionAndAngles(start.x, start.y, start.z, owner.getYaw(), owner.getPitch());
        float pitch = owner.getPitch() - (mode == CombatWebMode.WEB_GRENADE ? 8f : 0f);
        e.setVelocity(owner, pitch, owner.getYaw(), 0f, mode.speed, mode == CombatWebMode.WEB_GRENADE ? 0.6f : 0.15f);
        return e;
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(MODE, (byte) 0);
        dataTracker.startTracking(LINKED, -1);
        dataTracker.startTracking(OVERSIZED, false);
    }

    public CombatWebMode getMode() {
        return CombatWebMode.byIndex(dataTracker.get(MODE));
    }

    /** 얭크로 이어진 대상 엔티티 id (-1 = 없음) */
    public int getLinkedId() {
        return dataTracker.get(LINKED);
    }

    @Override
    protected float getGravity() {
        return getMode().gravity;
    }

    @Override
    protected boolean canHit(Entity entity) {
        if (getMode() == CombatWebMode.WEB_YANK && entity instanceof ItemEntity && entity.isAlive()) return true;
        return super.canHit(entity);
    }

    @Override
    public void tick() {
        if (getLinkedId() >= 0) {
            tickLinked();
            return;
        }
        super.tick();
        World w = getWorld();
        if (!w.isClient) {
            if (age > getMode().life) {
                if (getMode() == CombatWebMode.WEB_GRENADE) burst(getPos(), null);
                discard();
            }
        }
    }

    /** 얭크: 대상과 줄로 이어진 채 끌어오는 중 */
    private void tickLinked() {
        World w = getWorld();
        Entity t = w.getEntityById(getLinkedId());
        Entity owner = getOwner();
        if (t == null || !t.isAlive() || owner == null || !owner.isAlive()) {
            if (!w.isClient) discard();
            return;
        }
        setPosition(t.getX(), t.getBodyY(0.5), t.getZ());
        setVelocity(Vec3d.ZERO);
        if (w.isClient) return;
        linkedAge++;
        Vec3d dest = owner.getPos().add(owner.getRotationVec(1f).multiply(1.6)).add(0, 0.4, 0);
        Vec3d d = dest.subtract(t.getPos());
        double dist = d.length();
        if (dist < 1.6 || linkedAge > YANK_TICKS) {
            t.setVelocity(t.getVelocity().multiply(0.3));
            t.velocityModified = true;
            discard();
            return;
        }
        double speed = Math.min(2.2, 0.5 + dist * 0.3);
        double lift = t.isOnGround() ? 0.25 : 0.05;
        t.setVelocity(d.multiply(speed / dist).add(0, lift, 0));
        t.velocityModified = true;
        t.fallDistance = 0;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        World w = getWorld();
        if (w.isClient) return;
        Entity e = hit.getEntity();
        PlayerEntity owner = getOwner() instanceof PlayerEntity p ? p : null;
        if (owner == null) {
            discard();
            return;
        }
        ServerWorld sw = (ServerWorld) w;
        switch (getMode()) {
            case WEB_SHOT -> {
                if (e instanceof LivingEntity le && WebbedEffectHandler.canWeb(le, owner)) {
                    if (Lightning.canHurt(le, owner)) le.damage(sw.getDamageSources().thrown(this, owner), SHOT_DAMAGE);
                    WebbedEffectHandler.web(le, owner, WebbedEffectHandler.WEB_TICKS);
                    sw.playSound(null, le.getX(), le.getY(), le.getZ(), GrappleSounds.BIND, SoundCategory.PLAYERS, 1f, 1.1f);
                    sw.spawnParticles(WEB, le.getX(), le.getBodyY(0.5), le.getZ(), 12, le.getWidth() * 0.5, le.getHeight() * 0.4, le.getWidth() * 0.5, 0.02);
                }
                discard();
            }
            case WEB_YANK -> {
                if (e instanceof ItemEntity || (e instanceof LivingEntity le && Lightning.canPush(le, owner))) {
                    if (e instanceof LivingEntity le && WebbedEffectHandler.isWebbed(le)) {
                        WebbedEffectHandler.breakFree(le);
                        if (Lightning.canHurt(le, owner)) {
                            le.timeUntilRegen = 0;
                            le.damage(sw.getDamageSources().thrown(this, owner), YANK_SHATTER_DAMAGE);
                        }
                        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, le.getX(), le.getBodyY(0.5), le.getZ(), 20, 0.4, 0.5, 0.4, 0.25);
                        sw.spawnParticles(WEB, le.getX(), le.getBodyY(0.5), le.getZ(), 24, 0.5, 0.6, 0.5, 0.2);
                        sw.playSound(null, le.getX(), le.getY(), le.getZ(), GrappleSounds.FINISHER, SoundCategory.PLAYERS, 0.9f, 1.4f);
                        WebbedEffectHandler.fx(le, WebbedEffectHandler.FX_SHATTER, List.of(new Vec3d(le.getX(), le.getBodyY(0.5), le.getZ())));
                    }
                    sw.playSound(null, e.getX(), e.getY(), e.getZ(), GrappleSounds.YANK, SoundCategory.PLAYERS, 1f, 1f);
                    dataTracker.set(LINKED, e.getId());
                    linkedAge = 0;
                    return;
                }
                discard();
            }
            case TASER_WEB -> {
                if (e instanceof LivingEntity le && WebbedEffectHandler.canWeb(le, owner)) taser(sw, owner, le);
                else WebbedEffectHandler.fxAt(sw, getPos(), WebbedEffectHandler.FX_SPLAT, List.of(getPos()));
                discard();
            }
            case WEB_GRENADE -> {
                burst(getPos(), e);
                discard();
            }
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        World w = getWorld();
        if (w.isClient) return;
        ServerWorld sw = (ServerWorld) w;
        Vec3d p = hit.getPos();
        switch (getMode()) {
            case WEB_GRENADE -> burst(p.add(Vec3d.of(hit.getSide().getVector()).multiply(0.3)), null);
            case TASER_WEB -> {
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 12, 0.2, 0.2, 0.2, 0.2);
                WebbedEffectHandler.fxAt(sw, p, WebbedEffectHandler.FX_SPLAT, List.of(p, Vec3d.of(hit.getSide().getVector())));
            }
            default -> {
                sw.spawnParticles(WEB, p.x, p.y, p.z, 8, 0.15, 0.15, 0.15, 0.02);
                WebbedEffectHandler.fxAt(sw, p, WebbedEffectHandler.FX_SPLAT, List.of(p, Vec3d.of(hit.getSide().getVector())));
            }
        }
        sw.playSound(null, p.x, p.y, p.z, GrappleSounds.ATTACH, SoundCategory.PLAYERS, 0.7f, 1.2f);
        discard();
    }

    @Override
    protected void onCollision(HitResult hit) {
        super.onCollision(hit);
    }

    private void taser(ServerWorld sw, PlayerEntity owner, LivingEntity first) {
        List<Vec3d> arcs = new ArrayList<>();
        Vec3d from = getPos().subtract(getVelocity().multiply(0.5));
        Vec3d fc = new Vec3d(first.getX(), first.getBodyY(0.5), first.getZ());
        arcs.add(from);
        arcs.add(fc);
        if (Lightning.canHurt(first, owner)) {
            first.timeUntilRegen = 0;
            first.damage(sw.getDamageSources().indirectMagic(this, owner), TASER_DAMAGE);
        }
        WebbedEffectHandler.shock(first, owner, WebbedEffectHandler.SHOCK_TICKS + 10);
        Set<Integer> hit = new HashSet<>();
        hit.add(first.getId());
        LivingEntity cur = first;
        // 가까운 적부터 차례로 튀는 연쇄 (최대 4)
        for (int i = 0; i < TASER_CHAIN; i++) {
            LivingEntity c0 = cur;
            Box box = c0.getBoundingBox().expand(TASER_RADIUS);
            LivingEntity next = sw.getEntitiesByClass(LivingEntity.class, box,
                            le -> !hit.contains(le.getId()) && le.isAlive() && Lightning.canHurt(le, owner)
                                    && le.squaredDistanceTo(first) <= TASER_RADIUS * TASER_RADIUS * 1.0)
                    .stream().min(Comparator.comparingDouble(le -> le.squaredDistanceTo(c0))).orElse(null);
            if (next == null) break;
            hit.add(next.getId());
            next.timeUntilRegen = 0;
            next.damage(sw.getDamageSources().indirectMagic(this, owner), TASER_CHAIN_DAMAGE);
            WebbedEffectHandler.shock(next, owner, WebbedEffectHandler.SHOCK_TICKS);
            Vec3d a = new Vec3d(cur.getX(), cur.getBodyY(0.5), cur.getZ());
            Vec3d b = new Vec3d(next.getX(), next.getBodyY(0.5), next.getZ());
            arcs.add(a);
            arcs.add(b);
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, b.x, b.y, b.z, 10, 0.3, 0.4, 0.3, 0.15);
            cur = next;
        }
        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, fc.x, fc.y, fc.z, 18, 0.4, 0.5, 0.4, 0.2);
        sw.spawnParticles(SPARK, fc.x, fc.y, fc.z, 10, 0.4, 0.5, 0.4, 0.05);
        sw.playSound(null, fc.x, fc.y, fc.z, GrappleSounds.TASER, SoundCategory.PLAYERS, 1.1f, 1.0f);
        WebbedEffectHandler.fx(first, WebbedEffectHandler.FX_ARC, arcs);
    }

    private void burst(Vec3d c, Entity direct) {
        World w = getWorld();
        if (!(w instanceof ServerWorld sw)) return;
        PlayerEntity owner = getOwner() instanceof PlayerEntity p ? p : null;
        if (owner != null) {
            for (LivingEntity le : sw.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(GRENADE_RADIUS),
                    le -> le.squaredDistanceTo(c) <= GRENADE_RADIUS * GRENADE_RADIUS && WebbedEffectHandler.canWeb(le, owner))) {
                if (Lightning.canHurt(le, owner)) le.damage(sw.getDamageSources().thrown(this, owner), GRENADE_DAMAGE);
                WebbedEffectHandler.web(le, owner, WebbedEffectHandler.WEB_TICKS);
            }
        }
        sw.spawnParticles(WEB, c.x, c.y, c.z, 60, 1.8, 1.0, 1.8, 0.08);
        sw.spawnParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 14, 0.8, 0.4, 0.8, 0.06);
        sw.playSound(null, c.x, c.y, c.z, GrappleSounds.GRENADE_BURST, SoundCategory.PLAYERS, 1.3f, 1.0f);
        WebbedEffectHandler.fxAt(sw, c, WebbedEffectHandler.FX_BURST, List.of(c));
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128 * 128;
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
    }
}
