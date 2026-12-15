package net.orbitbands.logic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.orbitbands.item.OrbitBandsItem;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Set;

/** 맞힐 대상 판정과 색상 공용 함수. */
public final class Targets {
    private Targets() {}

    /** 금빛(주황/금색) / 푸른빛 기본 색 (0~1). 렌더러와 파티클이 같이 쓴다. */
    public static final float[][] CORE = {{1.00f, 0.62f, 0.18f}, {0.30f, 0.78f, 1.00f}};
    public static final float[][] EDGE = {{1.00f, 0.85f, 0.35f}, {0.55f, 0.45f, 1.00f}};

    public static float[] core(int tint) { return CORE[tint == OrbitBandsItem.TINT_AZURE ? 1 : 0]; }
    public static float[] edge(int tint) { return EDGE[tint == OrbitBandsItem.TINT_AZURE ? 1 : 0]; }

    public static DustParticleEffect dust(int tint, float scale) {
        float[] c = core(tint);
        return new DustParticleEffect(new Vector3f(c[0], c[1], c[2]), scale);
    }

    /** 맞히지 않는 대상: 주민·떠돌이 상인, 철/눈 골렘, 알레이, 갑옷 거치대. */
    public static boolean isProtected(Entity e) {
        return e instanceof MerchantEntity
                || (e instanceof GolemEntity && !(e instanceof Monster))
                || e instanceof AllayEntity
                || e instanceof ArmorStandEntity;
    }

    /** 내 편: 내가 길들인 동물, 내가 탄 말·탈것, 내 위에 탄 것. 어떤 기술로도 맞히지 않는다. */
    public static boolean isFriendly(Entity e, PlayerEntity owner) {
        if (e == owner) return true;
        if (e == owner.getVehicle() || e.getVehicle() == owner || owner.hasPassenger(e)) return true;
        if (e instanceof TameableEntity t && t.isOwner(owner)) return true;
        return e instanceof net.minecraft.entity.passive.AbstractHorseEntity h && h.isTame()
                && owner.getUuid().equals(h.getOwnerUuid());
    }

    /** 연쇄·방어 펄스·충격파가 노리는 적. */
    public static boolean isEnemyOf(LivingEntity e, PlayerEntity owner) {
        if (e == owner || !e.isAlive() || isProtected(e)) return false;
        if (e instanceof PlayerEntity p) return owner.shouldDamagePlayer(p) && p != owner && !p.isSpectator() && !p.isCreative();
        if (e instanceof TameableEntity t && t.isTamed()) return false;
        if (e instanceof Monster) return true;
        if (e instanceof MobEntity mob && mob.getTarget() == owner) return true;
        return e instanceof Angerable a && owner.getUuid().equals(a.getAngryAt());
    }

    /** 몬스터 중심: 근접 범위 공격에서 쓰는, 시전자에게 덤빌 수 있는 상대 (플레이어 제외). */
    public static boolean isHostileMob(LivingEntity e, PlayerEntity owner) {
        return !(e instanceof PlayerEntity) && isEnemyOf(e, owner);
    }

    @Nullable
    public static LivingEntity nearestEnemy(World world, PlayerEntity owner, Vec3d from, double radius, Set<Integer> exclude) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(from, from).expand(radius),
                le -> !exclude.contains(le.getId()) && isHostileMob(le, owner))) {
            Vec3d c = e.getBoundingBox().getCenter();
            double d = c.squaredDistanceTo(from);
            if (d > radius * radius || d >= bestD || !clear(world, owner, from, c)) continue;
            best = e;
            bestD = d;
        }
        return best;
    }

    public static boolean clear(World world, Entity context, Vec3d a, Vec3d b) {
        BlockHitResult r = world.raycast(new RaycastContext(a, b, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, context));
        return r.getType() == HitResult.Type.MISS;
    }
}
