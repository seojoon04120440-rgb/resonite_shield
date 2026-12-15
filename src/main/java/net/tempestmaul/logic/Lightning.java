package net.tempestmaul.logic;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.entity.RingPulseEntity;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.Targets;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.entity.StormArcEntity;
import net.tempestmaul.registry.MaulSounds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 벼락 · 연쇄 번개 · 전기 충격파.
 * 바닐라 번개(LightningEntity)는 쓰지 않는다: 불을 지르고 주민을 마녀로, 돼지를 좀비 피글린으로, 크리퍼를 충전시키기 때문.
 * 대신 눈에 보이는 번개는 StormArcEntity, 피해·넉백은 여기서 직접 준다.
 */
public final class Lightning {
    private Lightning() {}

    /** 이 기술로 다치게 할 상대인가: 몬스터·나를 노리는 몹·PvP 가 켜진 다른 플레이어. */
    public static boolean canHurt(LivingEntity e, PlayerEntity owner) {
        if (e == owner || !e.isAlive() || Targets.isProtected(e) || Targets.isFriendly(e, owner)) return false;
        if (e instanceof PlayerEntity p) return owner.shouldDamagePlayer(p) && !p.isSpectator() && !p.isCreative();
        return Targets.isHostileMob(e, owner);
    }

    /** 맞을 수 있지만 다치지는 않는 것 (동물 등): 밀기만 한다. */
    public static boolean canPush(LivingEntity e, PlayerEntity owner) {
        return e != owner && e.isAlive() && !Targets.isProtected(e) && !Targets.isFriendly(e, owner)
                && !(e instanceof PlayerEntity p && (p.isSpectator() || p.isCreative()));
    }

    public static void visualBolt(ServerWorld world, Vec3d ground, float scale) {
        world.spawnEntity(StormArcEntity.bolt(world, ground, scale));
    }

    /**
     * 벼락 낙하: pos 에 하늘에서 벼락이 꽂히고, 반경 안의 적에게 피해 + 바깥으로 넉백 + 전기 충격파 고리.
     * @return 맞은 적 목록 (연쇄 번개 시작점으로 쓴다)
     */
    public static List<LivingEntity> strike(ServerWorld world, PlayerEntity owner, Vec3d pos, float damage, double radius,
                                            double knockback, float scale) {
        visualBolt(world, pos, scale);
        world.spawnEntity(RingPulseEntity.create(world, pos.x, pos.y + 0.08, pos.z, RingPulseEntity.SLAM,
                OrbitBandsItem.TINT_AZURE, 0f, -90f, (float) (radius * 1.1)));
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 0.3, pos.z, 50, radius * 0.4, 0.4, radius * 0.4, 0.7);
        world.spawnParticles(ParticleTypes.FLASH, pos.x, pos.y + 0.5, pos.z, 1, 0, 0, 0, 0);
        world.playSound(null, pos.x, pos.y, pos.z, MaulSounds.THUNDER, SoundCategory.PLAYERS, 3.0f * scale, 0.9f + world.random.nextFloat() * 0.2f);

        List<LivingEntity> hit = new ArrayList<>();
        Box box = new Box(pos, pos).expand(radius, radius + 1.0, radius);
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, box, le -> canPush(le, owner))) {
            Vec3d to = e.getPos().subtract(pos);
            double d = Math.sqrt(to.x * to.x + to.z * to.z);
            if (d > radius + e.getWidth() * 0.5) continue;
            Vec3d out = d < 0.2 ? new Vec3d(world.random.nextGaussian(), 0, world.random.nextGaussian()).normalize()
                    : new Vec3d(to.x / d, 0, to.z / d);
            float falloff = (float) (1.0 - 0.4 * Math.min(1.0, d / radius));
            if (canHurt(e, owner)) {
                e.timeUntilRegen = 0;
                e.damage(world.getDamageSources().playerAttack(owner), damage * falloff);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 2, false, false, true));
                hit.add(e);
            }
            e.takeKnockback(knockback * falloff, -out.x, -out.z);
            e.addVelocity(0, 0.25 * falloff, 0);
            e.velocityModified = true;
        }
        return hit;
    }

    /**
     * 연쇄 번개: from 에서 가장 가까운 적으로 아크가 튀고, 거기서 다시 다음 적으로 (hops 번).
     * 이미 맞은 적은 건너뛴다. 한 번 튈 때마다 피해가 줄어든다.
     */
    public static void chain(ServerWorld world, PlayerEntity owner, Vec3d from, Set<Integer> exclude, int hops, float damage) {
        Vec3d at = from;
        Set<Integer> done = new HashSet<>(exclude);
        float dmg = damage;
        for (int i = 0; i < hops; i++) {
            LivingEntity next = nearest(world, owner, at, MaulConfig.CHAIN_RADIUS, done);
            if (next == null) break;
            Vec3d c = next.getBoundingBox().getCenter();
            world.spawnEntity(StormArcEntity.arc(world, at, c, 1.0f));
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 16, 0.25, 0.35, 0.25, 0.5);
            world.playSound(null, c.x, c.y, c.z, MaulSounds.CHAIN, SoundCategory.PLAYERS, 1.0f, 0.9f + i * 0.1f);
            next.timeUntilRegen = 0;
            next.damage(world.getDamageSources().playerAttack(owner), dmg);
            Vec3d push = c.subtract(at);
            if (push.lengthSquared() > 1.0E-4) {
                push = push.normalize();
                next.takeKnockback(0.5, -push.x, -push.z);
            }
            next.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 3, false, false, true));
            done.add(next.getId());
            at = c;
            dmg *= MaulConfig.CHAIN_FALLOFF;
        }
    }

    /** 맞은 적들 각각에서 연쇄 번개를 친다. */
    public static void chainFrom(ServerWorld world, PlayerEntity owner, List<LivingEntity> hit, int hops) {
        Set<Integer> ex = new HashSet<>();
        for (LivingEntity e : hit) ex.add(e.getId());
        for (LivingEntity e : hit) chain(world, owner, e.getBoundingBox().getCenter(), ex, hops, MaulConfig.CHAIN_DAMAGE);
    }

    @Nullable
    private static LivingEntity nearest(ServerWorld world, PlayerEntity owner, Vec3d from, double radius, Set<Integer> exclude) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(from, from).expand(radius),
                le -> !exclude.contains(le.getId()) && canHurt(le, owner))) {
            Vec3d c = e.getBoundingBox().getCenter();
            double d = c.squaredDistanceTo(from);
            if (d > radius * radius || d >= bestD) continue;
            if (!Targets.clear(world, owner, from, c)) continue;
            best = e;
            bestD = d;
        }
        return best;
    }

    /** 몸 주변 전기 충격파: 반경 안의 것을 밀어내고 적에게는 피해. */
    public static void shockwave(ServerWorld world, PlayerEntity owner, Vec3d center, double radius, float damage, double knockback) {
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(center, center).expand(radius),
                le -> canPush(le, owner))) {
            Vec3d to = e.getPos().subtract(center);
            double d = to.length();
            if (d > radius + e.getWidth() * 0.5) continue;
            Vec3d out = d < 0.2 ? owner.getRotationVec(1f) : to.multiply(1.0 / d);
            float falloff = (float) (1.0 - 0.5 * Math.min(1.0, d / radius));
            if (canHurt(e, owner) && damage > 0) {
                e.timeUntilRegen = 0;
                e.damage(world.getDamageSources().playerAttack(owner), damage * falloff);
            }
            e.takeKnockback(knockback * falloff, -out.x, -out.z);
            e.addVelocity(0, 0.2 * falloff, 0);
            e.velocityModified = true;
        }
        world.spawnEntity(RingPulseEntity.create(world, center.x, center.y + 0.1, center.z, RingPulseEntity.SLAM,
                OrbitBandsItem.TINT_AZURE, 0f, -90f, (float) radius));
    }
}
