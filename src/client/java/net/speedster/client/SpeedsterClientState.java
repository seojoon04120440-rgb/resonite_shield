package net.speedster.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.speedster.SpeedsterConfig;
import net.speedster.logic.BlitzState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** 클라이언트 상태: 딜레이 타격 표식, 들고 있는 대상, 잔상 기록, 각성 연출 타이머. */
public final class SpeedsterClientState {
    private SpeedsterClientState() {}

    /** 엔티티 id → 누적 타격 수 */
    public static final Map<Integer, Integer> MARKS = new HashMap<>();
    /** 플레이어 id → 들고 있는 엔티티 id */
    public static final Map<Integer, Integer> CARRYING = new HashMap<>();

    public record Snap(Vec3d pos, float bodyYaw, float headYaw, float pitch, float limbAngle, float limbDist, float age, long time) {}

    public static final Map<Integer, Deque<Snap>> TRAILS = new HashMap<>();

    public static int awakenTicks;
    public static long activatedAt = -100;

    public static boolean localActive() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        return p != null && BlitzState.CLIENT_ACTIVE.contains(p.getId());
    }

    /** 내 주변에서 시간이 멈춰 있나 (내가 켰거나 근처의 누가 켰거나, 또는 각성 연출 중) */
    public static boolean worldSlowed() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (awakenTicks > 0) return true;
        if (c.player == null || c.world == null || BlitzState.CLIENT_ACTIVE.isEmpty()) return false;
        return BlitzState.near(c.world, c.player.getPos(), SpeedsterConfig.RADIUS + 4);
    }

    public static void snapshot(AbstractClientPlayerEntity p, long now) {
        Deque<Snap> d = TRAILS.computeIfAbsent(p.getId(), k -> new ArrayDeque<>());
        Snap last = d.peekFirst();
        if (last == null || last.pos.squaredDistanceTo(p.getPos()) > 0.55 * 0.55) {
            d.addFirst(new Snap(p.getPos(), p.bodyYaw, p.headYaw, p.getPitch(), p.limbAnimator.getPos(), p.limbAnimator.getSpeed(), p.age, now));
            while (d.size() > 8) d.removeLast();
        }
        while (!d.isEmpty() && now - d.peekLast().time > 12) d.removeLast();
    }
}
