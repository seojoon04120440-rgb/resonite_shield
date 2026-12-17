package net.skyhawk.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.client.render.WingCache;
import net.skyhawk.item.WingRigItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;

/**
 * 자동 진단 (latest.log 에 [스카이호크 진단] 으로 남김, 문제가 생길 때만):
 *  - 날개 편 채 땅에서 입력 없이 서 있는데 3초 동안 0.4 블록 넘게 움직이면 그때 상태
 *  - 날개를 편 동안 한 프레임이 50ms 넘게 걸리면(화면 끊김) 그 사이 날개 계산 횟수·GC 횟수
 */
public final class SkyhawkDiag {
    private SkyhawkDiag() {}

    private static final Logger LOG = LoggerFactory.getLogger("hero_arsenal/skyhawk");
    private static Vec3d idleStart;
    private static int idleTicks;
    private static long lastCreepLog, lastHitchLog, lastFrame, lastGc;

    private static long lastAirTick = -10, lastAirLog;

    /** 비행 계산이 시작되는 순간, 바닥에서 0.6 블록 안이면 그때 상태를 남긴다 (땅 위에서 비행 계산이 도는지 확인용) */
    public static void airborne(ClientPlayerEntity p, Vec3d v) {
        long t = p.getWorld().getTime();
        boolean start = t - lastAirTick > 1;
        lastAirTick = t;
        if (!start) return;
        long now = System.currentTimeMillis();
        if (now - lastAirLog < 5000) return;
        if (p.getWorld().isSpaceEmpty(p, p.getBoundingBox().offset(0, -0.6, 0))) return;
        lastAirLog = now;
        LOG.warn("[스카이호크 진단] 바닥 근처에서 비행 계산 시작: onGround={} vel=({}, {}, {}) y={} jump={} sneak={}",
                p.isOnGround(), String.format("%.4f", v.x), String.format("%.4f", v.y), String.format("%.4f", v.z),
                String.format("%.4f", p.getY()), p.input.jumping, p.input.sneaking);
    }

    public static void idleGround(ClientPlayerEntity p, boolean idle) {
        if (!idle) {
            idleStart = null;
            idleTicks = 0;
            return;
        }
        if (idleStart == null) {
            idleStart = p.getPos();
            idleTicks = 0;
        }
        if (++idleTicks < 60) return;
        double moved = p.getPos().subtract(idleStart).horizontalLength();
        long now = System.currentTimeMillis();
        if (moved > 0.15 && now - lastCreepLog > 10000) {
            lastCreepLog = now;
            Vec3d v = p.getVelocity();
            LOG.warn("[스카이호크 진단] 가만히 있는데 {}블록 이동: vel=({}, {}, {}) onGround={} sprint={} sneak={} mode={} block={} vehicle={}",
                    String.format("%.2f", moved), String.format("%.4f", v.x), String.format("%.4f", v.y), String.format("%.4f", v.z),
                    p.isOnGround(), p.isSprinting(), p.isSneaking(), FlightController.mode,
                    p.getWorld().getBlockState(p.getBlockPos().down()).getBlock(), p.hasVehicle());
        }
        idleStart = p.getPos();
        idleTicks = 0;
    }

    private static long gcCount() {
        long n = 0;
        for (GarbageCollectorMXBean b : ManagementFactory.getGarbageCollectorMXBeans()) n += Math.max(0, b.getCollectionCount());
        return n;
    }

    public static void frame(WorldRenderContext ctx) {
        long t = System.nanoTime();
        long dt = lastFrame == 0 ? 0 : t - lastFrame;
        lastFrame = t;
        MinecraftClient c = MinecraftClient.getInstance();
        int b = WingCache.builds;
        WingCache.builds = 0;
        if (c.player == null || !WingRigItem.deployed(c.player)) return;
        long gc = gcCount();
        long dGc = gc - lastGc;
        lastGc = gc;
        long now = System.currentTimeMillis();
        if (dt > 50_000_000L && now - lastHitchLog > 3000) {
            lastHitchLog = now;
            LOG.warn("[스카이호크 진단] 프레임 {}ms: 날개 계산 {}회, GC {}회, 모드={}, fps={}", dt / 1_000_000, b, dGc, FlightController.mode,
                    c.getCurrentFps());
        }
    }
}
