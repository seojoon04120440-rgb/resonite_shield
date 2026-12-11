package net.resonite.shield.client.aim;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.logic.ShieldActions;
import net.resonite.shield.logic.ShieldTrajectory;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 조준 보조 계산.
 * 방어 자세(우클릭)로 레조나이트 방패를 들고 있으면
 *  - 지금 보는 방향으로 던졌을 때의 경로, 튕기는 지점, 맞힐 적과 순서
 *  - 화면 가운데 ±36도 × ±15도 안에서 가장 많은 적을 맞히는 방향과 그 조준 지점
 * 을 계산해 둔다. 그리기는 {@link AimAssistRenderer}.
 */
public final class AimAssist {
    private AimAssist() {}

    public static boolean enabled = true;

    @Nullable public static ShieldTrajectory.Result current;
    @Nullable public static ShieldTrajectory.Result best;
    /** 최적 방향으로 눈에서 쏜 선이 처음 닿는 곳 = 십자선을 맞출 지점. */
    @Nullable public static Vec3d bestAimPoint;
    public static boolean currentIsBest;

    private static int timer;

    public static boolean isActive(@Nullable ClientPlayerEntity p) {
        return enabled && p != null && ResoniteShieldItem.isGuarding(p);
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (!isActive(p) || client.world == null) {
            current = null;
            best = null;
            bestAimPoint = null;
            timer = 0;
            return;
        }
        Hand hand = ShieldActions.findShieldHand(p);
        boolean leftArm = hand != null && ShieldActions.isLeftArm(p, hand);
        List<LivingEntity> candidates = ShieldTrajectory.candidates(client.world, p, ShieldConfig.AIM_SCAN_RANGE);

        // 현재 조준: 매 틱
        Vec3d look = p.getRotationVec(1.0f);
        current = ShieldTrajectory.simulate(client.world, p, ShieldTrajectory.throwStart(p, look, leftArm), look, candidates);

        // 최적 조준: 몇 틱마다, 근처에 적이 있을 때만
        if (timer-- > 0) {
            refreshBestFlag();
            return;
        }
        timer = ShieldConfig.AIM_INTERVAL_TICKS;
        boolean anyEnemy = candidates.stream().anyMatch(e -> net.resonite.shield.entity.ResoniteShieldEntity.isEnemyOf(e, p));
        if (!anyEnemy) {
            best = null;
            bestAimPoint = null;
            currentIsBest = false;
            return;
        }

        float yaw0 = p.getYaw(), pitch0 = p.getPitch();
        ShieldTrajectory.Result bestResult = null;
        float bestYaw = yaw0, bestPitch = pitch0;
        double bestScore = Double.NEGATIVE_INFINITY;

        // 1단계: 넓게 훑기
        for (int iy = -ShieldConfig.AIM_YAW_STEPS; iy <= ShieldConfig.AIM_YAW_STEPS; iy++) {
            for (int ip = -ShieldConfig.AIM_PITCH_STEPS; ip <= ShieldConfig.AIM_PITCH_STEPS; ip++) {
                float yaw = yaw0 + iy * ShieldConfig.AIM_YAW_STEP_DEG;
                float pitch = MathHelper.clamp(pitch0 + ip * ShieldConfig.AIM_PITCH_STEP_DEG, -89f, 89f);
                Vec3d dir = Vec3d.fromPolar(pitch, yaw);
                ShieldTrajectory.Result r = ShieldTrajectory.simulate(client.world, p, ShieldTrajectory.throwStart(p, dir, leftArm), dir, candidates);
                double score = score(r, iy * ShieldConfig.AIM_YAW_STEP_DEG, ip * ShieldConfig.AIM_PITCH_STEP_DEG);
                if (score > bestScore) {
                    bestScore = score;
                    bestResult = r;
                    bestYaw = yaw;
                    bestPitch = pitch;
                }
            }
        }
        // 2단계: 가장 좋은 방향 주변을 촘촘하게
        float cy = bestYaw, cp = bestPitch;
        for (int iy = -1; iy <= 1; iy++) {
            for (int ip = -1; ip <= 1; ip++) {
                if (iy == 0 && ip == 0) continue;
                float yaw = cy + iy * ShieldConfig.AIM_YAW_STEP_DEG * 0.5f;
                float pitch = MathHelper.clamp(cp + ip * ShieldConfig.AIM_PITCH_STEP_DEG * 0.5f, -89f, 89f);
                Vec3d dir = Vec3d.fromPolar(pitch, yaw);
                ShieldTrajectory.Result r = ShieldTrajectory.simulate(client.world, p, ShieldTrajectory.throwStart(p, dir, leftArm), dir, candidates);
                double score = score(r, yaw - yaw0, pitch - pitch0);
                if (score > bestScore) {
                    bestScore = score;
                    bestResult = r;
                    bestYaw = yaw;
                    bestPitch = pitch;
                }
            }
        }

        if (bestResult == null || bestResult.hitCount() == 0) {
            best = null;
            bestAimPoint = null;
        } else {
            best = bestResult;
            bestAimPoint = eyeContact(client, p, Vec3d.fromPolar(bestPitch, bestYaw), bestResult);
        }
        refreshBestFlag();
    }

    /** 적중 수가 가장 중요하고, 같으면 지금 보는 방향에 가까운 쪽, 튕김이 적은 쪽. */
    private static double score(ShieldTrajectory.Result r, float dYaw, float dPitch) {
        return r.hitCount() * 100.0 - (Math.abs(dYaw) + Math.abs(dPitch)) * 0.5 - r.bounces().size() * 2.0;
    }

    private static void refreshBestFlag() {
        currentIsBest = current != null && current.hitCount() > 0
                && (best == null || current.hitCount() >= best.hitCount());
    }

    /** 눈에서 그 방향으로 쏜 선이 처음 닿는 블록/적. 아무것도 없으면 첫 적중·튕김 지점 근처. */
    private static Vec3d eyeContact(MinecraftClient client, ClientPlayerEntity p, Vec3d dir, ShieldTrajectory.Result r) {
        Vec3d eye = p.getEyePos();
        Vec3d far = eye.add(dir.multiply(ShieldConfig.AIM_SCAN_RANGE));
        BlockHitResult block = client.world.raycast(new RaycastContext(eye, far, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p));
        Vec3d end = block.getType() == HitResult.Type.MISS ? far : block.getPos();
        double bestDist = eye.squaredDistanceTo(end);
        Vec3d point = end;
        for (LivingEntity e : r.hits()) {
            Optional<Vec3d> hit = e.getBoundingBox().expand(0.3).raycast(eye, end);
            if (hit.isPresent() && eye.squaredDistanceTo(hit.get()) < bestDist) {
                bestDist = eye.squaredDistanceTo(hit.get());
                point = hit.get();
            }
        }
        if (block.getType() == HitResult.Type.MISS && point == end) {
            // 허공: 첫 적중 지점까지의 거리만큼만 앞에 찍는다
            double d = r.hits().isEmpty() ? 12.0 : Math.min(ShieldConfig.AIM_SCAN_RANGE, eye.distanceTo(r.hits().get(0).getPos()));
            point = eye.add(dir.multiply(d));
        }
        return point;
    }
}
