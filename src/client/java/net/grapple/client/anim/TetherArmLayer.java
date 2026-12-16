package net.grapple.client.anim;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.grapple.client.GrappleClientState;
import net.grapple.entity.GrappleLineEntity;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.NotNull;

/**
 * 줄을 잡은 팔이 실제 앵커를 향하도록 매 프레임 팔 각도를 계산하는 레이어 (키프레임이 아닌 실시간).
 * 스윙·지퍼는 쏜 팔, 슬링샷은 두 팔 모두 앞쪽 앵커 두 점으로. 걸리고 풀릴 때 3틱에 걸쳐 부드럽게 섞인다.
 * 각도 공식은 바닐라 활 조준과 같다: pitch = -π/2 + (앵커 방향 아래각), yaw = (앵커 방향 - 몸통 방향).
 */
public class TetherArmLayer implements IAnimation {
    private final AbstractClientPlayerEntity player;
    private float blend, prevBlend, b;
    private boolean right, left;
    private float rp, ry, lp, ly;

    public TetherArmLayer(AbstractClientPlayerEntity player) {
        this.player = player;
    }

    private GrappleLineEntity line() {
        GrappleLineEntity l = GrappleClientState.mainLine(player.getId());
        return l != null && l.age >= 1 ? l : null;
    }

    @Override
    public boolean isActive() {
        return blend > 0.001f || prevBlend > 0.001f;
    }

    @Override
    public void tick() {
        prevBlend = blend;
        float target = line() != null ? 1f : 0f;
        blend += MathHelper.clamp(target - blend, -0.34f, 0.34f);
    }

    @Override
    public void setupAnim(float td) {
        b = MathHelper.lerp(td, prevBlend, blend);
        GrappleLineEntity l = line();
        if (l == null) return;
        Vec3d a = l.getAnchor();
        int arm = l.getArm();
        right = arm == GrappleLineEntity.ARM_RIGHT || arm == GrappleLineEntity.ARM_BOTH;
        left = arm == GrappleLineEntity.ARM_LEFT || arm == GrappleLineEntity.ARM_BOTH;
        float by = MathHelper.lerpAngleDegrees(td, player.prevBodyYaw, player.bodyYaw);
        Vec3d base = player.getLerpedPos(td).add(0, player.isInSneakingPose() ? 1.05 : 1.38, 0);
        float byr = by * MathHelper.RADIANS_PER_DEGREE;
        Vec3d rightV = new Vec3d(-MathHelper.cos(byr), 0, -MathHelper.sin(byr));
        Vec3d perp = Vec3d.ZERO;
        if (arm == GrappleLineEntity.ARM_BOTH) {
            Vec3d toA = a.subtract(player.getPos());
            perp = new Vec3d(-toA.z, 0, toA.x);
            perp = perp.lengthSquared() < 1.0E-6 ? Vec3d.ZERO : perp.normalize().multiply(0.6);
        }
        if (right) {
            float[] r = angles(base.add(rightV.multiply(0.37)), a.subtract(perp), by);
            rp = r[0];
            ry = r[1];
        }
        if (left) {
            float[] r = angles(base.subtract(rightV.multiply(0.37)), a.add(perp), by);
            lp = r[0];
            ly = r[1];
        }
    }

    private static float[] angles(Vec3d shoulder, Vec3d target, float bodyYaw) {
        Vec3d d = target.subtract(shoulder);
        double horiz = Math.hypot(d.x, d.z);
        float yawTo = (float) (MathHelper.atan2(-d.x, d.z) * MathHelper.DEGREES_PER_RADIAN);
        float rel = MathHelper.wrapDegrees(yawTo - bodyYaw);
        rel = MathHelper.clamp(rel, -150f, 150f);
        float pitchMc = (float) (-MathHelper.atan2(d.y, horiz) * MathHelper.DEGREES_PER_RADIAN);
        return new float[]{-MathHelper.HALF_PI + pitchMc * MathHelper.RADIANS_PER_DEGREE, rel * MathHelper.RADIANS_PER_DEGREE};
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (type != TransformType.ROTATION || b <= 0.001f) return value0;
        if (right && "rightArm".equals(modelName)) {
            return new Vec3f(MathHelper.lerp(b, value0.getX(), rp), MathHelper.lerp(b, value0.getY(), ry), value0.getZ() * (1 - b));
        }
        if (left && "leftArm".equals(modelName)) {
            return new Vec3f(MathHelper.lerp(b, value0.getX(), lp), MathHelper.lerp(b, value0.getY(), ly), value0.getZ() * (1 - b));
        }
        return value0;
    }
}
