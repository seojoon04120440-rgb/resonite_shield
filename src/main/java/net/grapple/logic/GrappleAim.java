package net.grapple.logic;

import net.grapple.GrappleConfig;
import net.grapple.api.GrappleStats;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 앵커 찾기 (서버 판정 + 클라이언트 조준 미리보기 공용).
 * 줄은 충돌 모양이 있는 실제 블록 면에만 걸린다. 구름·하늘·물·풀포기처럼 몸이 통과하는 것에는 절대 안 걸린다.
 */
public final class GrappleAim {
    private GrappleAim() {}

    public static final int KIND_SWING = 0, KIND_SLING = 1;

    public record Anchor(Vec3d pos, BlockPos block, Direction side, int kind, boolean assisted) {}

    public record Strand(@Nullable LivingEntity entity, @Nullable BlockHitResult block, Vec3d end) {}

    public static boolean solid(World w, BlockPos pos) {
        BlockState s = w.getBlockState(pos);
        return !s.isAir() && !s.getCollisionShape(w, pos).isEmpty();
    }

    @Nullable
    private static BlockHitResult ray(PlayerEntity p, Vec3d from, Vec3d dir, double range) {
        BlockHitResult hit = p.getWorld().raycast(new RaycastContext(from, from.add(dir.multiply(range)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return solid(p.getWorld(), hit.getBlockPos()) ? hit : null;
    }

    public static Vec3d dirOf(float pitch, float yaw) {
        float f = pitch * MathHelper.RADIANS_PER_DEGREE, g = -yaw * MathHelper.RADIANS_PER_DEGREE;
        float h = MathHelper.cos(g), i = MathHelper.sin(g), j = MathHelper.cos(f), k = MathHelper.sin(f);
        return new Vec3d(i * j, -k, h * j);
    }

    /** 지금 우클릭하면 걸릴 곳. 없으면 null (줄을 쏘지만 걸리지 않고 되감긴다). */
    @Nullable
    public static Anchor find(PlayerEntity p, GrappleStats s) {
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        BlockHitResult hit = ray(p, eye, look, s.range);
        boolean grounded = p.isOnGround() || nearGround(p);
        if (hit != null) {
            Vec3d at = hit.getPos();
            double horiz = Math.hypot(at.x - p.getX(), at.z - p.getZ());
            // 평지에서 앞쪽 바닥을 겨누면 지면 슬링샷
            if (grounded && hit.getSide() == Direction.UP && at.y < p.getY() + 0.75 && horiz >= GrappleConfig.SLING_MIN
                    && horiz <= GrappleConfig.SLING_MAX) {
                return new Anchor(at, hit.getBlockPos(), hit.getSide(), KIND_SLING, false);
            }
            // 발밑 가까운 바닥은 스윙이 안 되니 무시
            if (grounded && hit.getSide() == Direction.UP && at.y < p.getY() + 0.75) return null;
            return new Anchor(at, hit.getBlockPos(), hit.getSide(), KIND_SWING, false);
        }
        if (grounded) return null;
        // 공중에서 허공을 겨눴다: 위쪽으로 부채꼴 탐색 (실제 블록만)
        for (float dp : GrappleConfig.ASSIST_PITCH) {
            for (float dy : GrappleConfig.ASSIST_YAW) {
                Vec3d d = dirOf(MathHelper.clamp(p.getPitch() + (float) (dp * s.assistWiden), -89f, 89f), p.getYaw() + (float) (dy * s.assistWiden));
                BlockHitResult h = ray(p, eye, d, s.range);
                if (h != null && h.getPos().y > p.getY() + GrappleConfig.ASSIST_MIN_HEIGHT) {
                    return new Anchor(h.getPos(), h.getBlockPos(), h.getSide(), KIND_SWING, true);
                }
            }
        }
        return null;
    }

    private static boolean nearGround(PlayerEntity p) {
        return p.getVelocity().y <= 0.01 && !p.getWorld().isSpaceEmpty(p, p.getBoundingBox().offset(0, -0.3, 0));
    }

    /** 좌클릭 줄: 생물 우선, 없으면 블록. */
    public static Strand strand(PlayerEntity p, GrappleStats s, java.util.function.Predicate<Entity> canTarget) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f);
        double range = s.strandRange;
        BlockHitResult bh = p.getWorld().raycast(new RaycastContext(eye, eye.add(look.multiply(range)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        double limit = bh.getType() == HitResult.Type.BLOCK ? bh.getPos().distanceTo(eye) : range;
        Vec3d end = eye.add(look.multiply(limit));
        Box box = p.getBoundingBox().stretch(look.multiply(limit)).expand(1.0);
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, box,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p && canTarget.test(e), limit * limit);
        if (eh == null) {
            // 살짝 빗나가도 맞도록 굵은 판정 한 번 더
            eh = ProjectileUtil.raycast(p, eye, end, box.expand(0.6),
                    e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p && canTarget.test(e)
                            && e.getBoundingBox().expand(0.6).raycast(eye, end).isPresent(), limit * limit);
        }
        if (eh != null && eh.getEntity() instanceof LivingEntity le) return new Strand(le, null, eh.getPos());
        if (bh.getType() == HitResult.Type.BLOCK && solid(p.getWorld(), bh.getBlockPos())) return new Strand(null, bh, bh.getPos());
        return new Strand(null, null, end);
    }

    /** 손목 노즐 위치 (서버 근사: 판정·파티클용). arm 0=오른쪽, 1=왼쪽. */
    public static Vec3d wrist(PlayerEntity p, int arm, Vec3d toward) {
        float yaw = p.getBodyYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(yaw), 0, -MathHelper.sin(yaw));
        Vec3d shoulder = p.getPos().add(0, p.isInSneakingPose() ? 1.05 : 1.38, 0).add(right.multiply(arm == 1 ? -0.37 : 0.37));
        Vec3d d = toward.subtract(shoulder);
        return d.lengthSquared() < 1.0E-6 ? shoulder : shoulder.add(d.normalize().multiply(0.62));
    }
}
