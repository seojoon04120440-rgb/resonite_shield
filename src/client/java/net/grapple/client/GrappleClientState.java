package net.grapple.client;

import net.grapple.entity.GrappleLineEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 클라이언트: 누가 어떤 줄을 쏘고 있는지 (매 틱 갱신), 손목 노즐 위치, 스풀 회전. */
public final class GrappleClientState {
    private GrappleClientState() {}

    private static final Map<Integer, List<GrappleLineEntity>> BY_OWNER = new HashMap<>();

    public static void refresh(ClientWorld w) {
        BY_OWNER.clear();
        if (w == null) return;
        for (Entity e : w.getEntities()) {
            if (e instanceof GrappleLineEntity l) BY_OWNER.computeIfAbsent(l.getOwnerId(), k -> new ArrayList<>(2)).add(l);
        }
    }

    public static List<GrappleLineEntity> linesOf(int ownerId) {
        return BY_OWNER.getOrDefault(ownerId, List.of());
    }

    /** 몸을 끄는 줄 중 가장 최근 것 (되감기 중 제외) */
    public static GrappleLineEntity mainLine(int ownerId) {
        GrappleLineEntity best = null;
        for (GrappleLineEntity l : linesOf(ownerId)) {
            if (l.isRemoved() || !l.isMobility() || l.isRetracting()) continue;
            if (best == null || l.getId() > best.getId()) best = l;
        }
        return best;
    }

    public static float spoolAngle(PlayerEntity p, int arm, float td) {
        float a = 0f;
        for (GrappleLineEntity l : linesOf(p.getId())) {
            if (l.getArm() != arm && l.getArm() != GrappleLineEntity.ARM_BOTH) continue;
            if (l.isRetracting()) a -= (l.age - l.getRetractStart() + td) * 1.8f;
            else if (l.age + td < l.flyTicks()) a += (l.age + td) * 1.4f;
            else a += l.flyTicks() * 1.4f;
        }
        if (p == MinecraftClient.getInstance().player) a += SwingController.reelAngle(td);
        return a;
    }

    /** 손목 노즐 위치 (월드 좌표). 1인칭인 내 줄은 화면 아래 손 쪽에서 나가게. */
    public static Vec3d handPos(PlayerEntity owner, int arm, float td, Vec3d toward) {
        MinecraftClient c = MinecraftClient.getInstance();
        int side = arm == GrappleLineEntity.ARM_LEFT ? -1 : 1;
        if (owner == c.player && c.options.getPerspective().isFirstPerson()) {
            Camera cam = c.gameRenderer.getCamera();
            Vec3d fwd = Vec3d.fromPolar(cam.getPitch(), cam.getYaw());
            Vec3d right = Vec3d.fromPolar(0, cam.getYaw() + 90f);
            Vec3d up = right.crossProduct(fwd);
            return cam.getPos().add(fwd.multiply(0.55)).add(right.multiply(0.36 * side)).subtract(up.multiply(0.33));
        }
        float by = MathHelper.lerpAngleDegrees(td, owner.prevBodyYaw, owner.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(by), 0, -MathHelper.sin(by));
        Vec3d shoulder = owner.getLerpedPos(td).add(0, owner.isInSneakingPose() ? 1.05 : 1.38, 0).add(right.multiply(0.37 * side));
        Vec3d d = toward.subtract(shoulder);
        return d.lengthSquared() < 1.0E-6 ? shoulder : shoulder.add(d.normalize().multiply(0.66));
    }
}
