package net.resonite.shield.logic;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.entity.ResoniteShieldEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 던진 방패의 비행을 미리 계산한다 (조준 보조용).
 * {@link ResoniteShieldEntity} 의 서버 이동 규칙(선분 스윕 → 블록 반사 → 앞쪽 적 추적 → 적중 → 연쇄)을 그대로 따라 한다.
 * 클라이언트는 몹이 누구를 노리는지 모르므로, 연쇄 대상은 적대적인 몹(Monster)만으로 계산한다.
 */
public final class ShieldTrajectory {
    private ShieldTrajectory() {}

    public record Result(List<Vec3d> path, List<Vec3d> bounces, List<LivingEntity> hits) {
        public int hitCount() {
            return hits.size();
        }
    }

    /** 투척 시작점 (서버 ShieldActions 와 같은 값). */
    public static Vec3d throwStart(PlayerEntity player, Vec3d look, boolean leftArm) {
        Vec3d side = new Vec3d(-look.z, 0, look.x);
        side = side.lengthSquared() < 1.0E-6 ? Vec3d.ZERO : side.normalize().multiply(leftArm ? -0.25 : 0.25);
        return player.getEyePos().add(0, -0.35, 0).add(look.multiply(0.7)).add(side);
    }

    /** 조준 보조가 맞힐 수 있다고 볼 생물 목록. */
    public static List<LivingEntity> candidates(World world, PlayerEntity owner, double range) {
        return world.getEntitiesByClass(LivingEntity.class, owner.getBoundingBox().expand(range),
                e -> e.isAlive() && e != owner && !e.isSpectator() && !(e instanceof PlayerEntity)
                        && !ResoniteShieldEntity.isProtected(e)
                        && !(e instanceof TameableEntity t && t.isTamed()));
    }

    public static Result simulate(World world, PlayerEntity owner, Vec3d start, Vec3d dir, List<LivingEntity> candidates) {
        List<Vec3d> path = new ArrayList<>();
        List<Vec3d> bounces = new ArrayList<>();
        List<LivingEntity> hits = new ArrayList<>();

        Vec3d pos = start;
        Vec3d vel = dir.normalize().multiply(ShieldConfig.THROW_SPEED);
        int bouncesLeft = ShieldConfig.MAX_BLOCK_BOUNCES;
        int chainLeft = ShieldConfig.MAX_CHAIN;
        int outTicks = 0;
        LivingEntity target = null;
        path.add(pos);

        for (int safety = 0; safety < 120; safety++) {
            outTicks++;
            if (outTicks > ShieldConfig.MAX_OUT_TICKS || pos.squaredDistanceTo(owner.getPos()) > ShieldConfig.MAX_RANGE * ShieldConfig.MAX_RANGE) {
                break; // 귀환
            }
            if (target != null) {
                Vec3d to = target.getBoundingBox().getCenter().subtract(pos);
                vel = to.normalize().multiply(Math.max(vel.length(), ShieldConfig.CHAIN_SPEED));
            }

            double remaining = 1.0;
            boolean stop = false;
            boolean hitThisTick = false;
            for (int guard = 0; guard < 4 && remaining > 1.0E-3; guard++) {
                Vec3d end = pos.add(vel.multiply(remaining));
                BlockHitResult block = world.raycast(new RaycastContext(pos, end,
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, owner));
                Vec3d blockEnd = block.getType() == HitResult.Type.MISS ? end : block.getPos();

                LivingEntity hitEntity = firstEntityOnSegment(pos, blockEnd, candidates, hits);
                if (hitEntity != null) {
                    hits.add(hitEntity);
                    pos = hitEntity.getPos(); // 서버도 맞힌 대상의 발 위치로 옮긴다
                    path.add(hitEntity.getBoundingBox().getCenter());
                    LivingEntity next = chainLeft > 0
                            ? nearestEnemy(world, owner, hitEntity.getBoundingBox().getCenter(), ShieldConfig.CHAIN_RADIUS, null, -1.0, candidates, hits)
                            : null;
                    if (next == null) {
                        stop = true;
                    } else {
                        chainLeft--;
                        target = next;
                        vel = next.getBoundingBox().getCenter().subtract(pos).normalize().multiply(ShieldConfig.CHAIN_SPEED);
                        outTicks = Math.max(0, outTicks - 8);
                    }
                    hitThisTick = true;
                    break;
                }

                if (block.getType() == HitResult.Type.BLOCK) {
                    double travelled = pos.distanceTo(block.getPos());
                    double full = vel.multiply(remaining).length();
                    remaining *= full < 1.0E-6 ? 0 : Math.max(0, 1.0 - travelled / full);
                    Vec3d n = Vec3d.of(block.getSide().getVector());
                    vel = vel.subtract(n.multiply(2.0 * vel.dotProduct(n))).multiply(ShieldConfig.BOUNCE_DAMPING);
                    pos = block.getPos().add(n.multiply(0.08));
                    path.add(pos);
                    bounces.add(block.getPos());
                    bouncesLeft--;
                    if (bouncesLeft < 0) {
                        stop = true;
                        break;
                    }
                    LivingEntity seek = nearestEnemy(world, owner, pos, ShieldConfig.BOUNCE_SEEK_RADIUS, vel.normalize(),
                            ShieldConfig.BOUNCE_SEEK_COS, candidates, hits);
                    if (seek != null) {
                        target = seek;
                        vel = seek.getBoundingBox().getCenter().subtract(pos).normalize().multiply(Math.max(vel.length(), ShieldConfig.CHAIN_SPEED));
                    }
                    continue;
                }

                pos = end;
                break;
            }
            if (!hitThisTick) path.add(pos);
            if (stop) break;
        }
        return new Result(path, bounces, hits);
    }

    @Nullable
    private static LivingEntity firstEntityOnSegment(Vec3d from, Vec3d to, List<LivingEntity> candidates, List<LivingEntity> exclude) {
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        Box sweep = new Box(from, to).expand(1.0);
        for (LivingEntity e : candidates) {
            if (exclude.contains(e) || !e.getBoundingBox().intersects(sweep)) continue;
            Optional<Vec3d> hit = e.getBoundingBox().expand(0.3).raycast(from, to);
            if (hit.isPresent()) {
                double d = from.squaredDistanceTo(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        return best;
    }

    @Nullable
    private static LivingEntity nearestEnemy(World world, PlayerEntity owner, Vec3d from, double radius, @Nullable Vec3d dir,
                                             double minCos, List<LivingEntity> candidates, List<LivingEntity> exclude) {
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : candidates) {
            if (exclude.contains(e) || !ResoniteShieldEntity.isEnemyOf(e, owner)) continue;
            Vec3d c = e.getBoundingBox().getCenter();
            Vec3d to = c.subtract(from);
            double d = to.lengthSquared();
            if (d > radius * radius || d >= bestDist) continue;
            if (dir != null && to.normalize().dotProduct(dir) < minCos) continue;
            BlockHitResult r = world.raycast(new RaycastContext(from, c, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, owner));
            if (r.getType() != HitResult.Type.MISS) continue;
            best = e;
            bestDist = d;
        }
        return best;
    }
}
