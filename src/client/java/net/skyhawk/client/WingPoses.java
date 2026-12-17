package net.skyhawk.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.skyhawk.client.geo.WingGeo;
import net.skyhawk.item.WingRigItem;
import net.skyhawk.logic.SkyhawkLogic;

import java.util.HashMap;
import java.util.Map;

/**
 * 플레이어마다 날개 자세 값을 부드럽게 따라가게 한다 (틱마다 갱신, 렌더 때 보간).
 * 내 플레이어는 FlightController 값을, 다른 플레이어는 서버가 중계한 상태를 쓴다.
 */
public final class WingPoses {
    private WingPoses() {}

    /** 다른 플레이어 상태 (서버 중계) */
    public static final Map<Integer, int[]> REMOTE = new HashMap<>();
    private static final Map<Integer, St> ST = new HashMap<>();

    static final class St {
        // open, ground, walk, glide, hover, dive, guard, boost, bank, flap, speed, thrust, tilt(몸 숙임 도), roll(몸 기울임 도)
        final double[] cur = new double[14], prev = new double[14];
        double burst;
        long seen;
    }

    public static void burst(int id) {
        St s = ST.get(id);
        if (s != null) s.burst = 1;
    }

    public static void tick(MinecraftClient c) {
        if (c.world == null) {
            ST.clear();
            REMOTE.clear();
            net.skyhawk.client.render.WingCache.clear();
            return;
        }
        long now = c.world.getTime();
        for (AbstractClientPlayerEntity p : c.world.getPlayers()) {
            if (!WingRigItem.wearing(p)) {
                ST.remove(p.getId());
                continue;
            }
            St s = ST.computeIfAbsent(p.getId(), k -> {
                St n = new St();
                n.cur[0] = WingRigItem.deployed(p) ? 1 : 0;
                n.cur[1] = 1;
                return n;
            });
            s.seen = now;
            System.arraycopy(s.cur, 0, s.prev, 0, 14);
            boolean local = p == c.player;
            int mode;
            boolean guard;
            if (local) {
                mode = FlightController.mode;
                guard = FlightController.guard && WingRigItem.deployed(p);
            } else {
                int[] r = REMOTE.get(p.getId());
                mode = r == null ? SkyhawkLogic.M_GROUND : r[0];
                guard = r != null && r[1] != 0;
            }
            boolean dep = WingRigItem.deployed(p);
            if (!dep) {
                mode = SkyhawkLogic.M_GROUND;
                guard = false;
            }
            // 펴기 ≈ 0.85초, 접기 ≈ 0.6초
            double o = s.cur[0];
            s.cur[0] = dep ? Math.min(1, o + 1 / 17.0) : Math.max(0, o - 1 / 12.0);
            double hs = Math.sqrt((p.getX() - p.prevX) * (p.getX() - p.prevX) + (p.getZ() - p.prevZ) * (p.getZ() - p.prevZ));
            double vs = Math.sqrt(hs * hs + (p.getY() - p.prevY) * (p.getY() - p.prevY));
            boolean ground = mode == SkyhawkLogic.M_GROUND;
            approach(s, 1, ground ? 1 : 0, 0.2);
            approach(s, 2, ground && hs > 0.06 ? 1 : 0, ground && hs > 0.06 ? 0.12 : 0.06);
            approach(s, 3, mode == SkyhawkLogic.M_GLIDE && !guard ? 1 : 0, 0.18);
            approach(s, 4, mode == SkyhawkLogic.M_HOVER && !guard ? 1 : 0, 0.2);
            approach(s, 5, mode == SkyhawkLogic.M_DIVE && !guard ? 1 : 0, 0.25);
            approach(s, 6, guard ? 1 : 0, 0.3);
            approach(s, 7, mode == SkyhawkLogic.M_BOOST && !guard ? 1 : 0, 0.22);
            double bank, thrust;
            if (local) {
                bank = FlightController.bank;
                thrust = FlightController.thrust;
                s.burst = Math.max(s.burst, FlightController.burst);
            } else {
                // 다른 플레이어: 몸 기준 옆으로 움직이는 속도로 기울기 (A/D 옆 이동)
                double yr = Math.toRadians(p.bodyYaw);
                double lat = (p.getX() - p.prevX) * Math.cos(yr) + (p.getZ() - p.prevZ) * Math.sin(yr);
                bank = s.cur[8] + (MathHelper.clamp(-lat / 0.35, -1, 1) - s.cur[8]) * 0.2;
                thrust = switch (mode) {
                    case SkyhawkLogic.M_BOOST -> 1.0;
                    case SkyhawkLogic.M_HOVER -> guard ? 0.1 : 0.6;
                    case SkyhawkLogic.M_GLIDE -> 0.2;
                    default -> 0.0;
                };
                thrust = s.cur[11] + (Math.max(thrust, s.burst) - s.cur[11]) * 0.25;
            }
            s.cur[8] = bank;
            s.cur[9] += 0.22 * s.cur[4] + 0.02;
            s.cur[10] = s.cur[10] + (MathHelper.clamp(vs / 2.2, 0, 1) - s.cur[10]) * 0.2;
            s.cur[11] = Math.max(thrust, s.burst);
            // 몸 자세: 활공·가속·급강하는 진행 방향에 맞춰 엎드리고(진행 각 따라), 호버는 살짝 숙임, 가드·땅은 꼿꼿
            double vx, vy, vz;
            if (local) {
                vx = p.getVelocity().x;
                vy = p.getVelocity().y;
                vz = p.getVelocity().z;
            } else {
                vx = p.getX() - p.prevX;
                vy = p.getY() - p.prevY;
                vz = p.getZ() - p.prevZ;
            }
            double hv = Math.sqrt(vx * vx + vz * vz);
            double velPitch = hv + Math.abs(vy) < 0.12 ? 20 : Math.toDegrees(Math.atan2(-vy, hv));
            boolean air = !p.isOnGround() && dep && !p.hasVehicle() && !p.isTouchingWater();
            double tiltT = 0, rollT = 0;
            if (air && !guard) {
                switch (mode) {
                    case SkyhawkLogic.M_GLIDE, SkyhawkLogic.M_BOOST -> {
                        tiltT = MathHelper.clamp(90 + velPitch, 35, 165);
                        rollT = bank * 34;
                    }
                    case SkyhawkLogic.M_DIVE -> {
                        tiltT = MathHelper.clamp(90 + velPitch, 60, 175);
                        rollT = bank * 14;
                    }
                    case SkyhawkLogic.M_HOVER -> {
                        tiltT = 8 + MathHelper.clamp(hv * 40, 0, 18);
                        rollT = bank * 14;
                    }
                    default -> { }
                }
            }
            s.cur[12] += (tiltT - s.cur[12]) * 0.16;
            s.cur[13] += (rollT - s.cur[13]) * 0.2;
            s.burst = Math.max(0, s.burst - 0.07);
        }
        ST.entrySet().removeIf(e -> now - e.getValue().seen > 40);
        // 사라진 플레이어 정리 (상태·구운 날개 도형)
        java.util.Set<Integer> alive = new java.util.HashSet<>();
        for (AbstractClientPlayerEntity p : c.world.getPlayers()) alive.add(p.getId());
        REMOTE.keySet().retainAll(alive);
        net.skyhawk.client.render.WingCache.retain(ST.keySet());
    }

    private static void approach(St s, int i, double t, double k) {
        s.cur[i] += (t - s.cur[i]) * k;
    }

    /** 렌더용 자세 (보간). 날개를 안 입었으면 null */
    public static WingGeo.Pose pose(AbstractClientPlayerEntity p, float td) {
        St s = ST.get(p.getId());
        if (s == null) return null;
        WingGeo.Pose q = new WingGeo.Pose();
        double[] v = new double[14];
        for (int i = 0; i < 14; i++) v[i] = s.prev[i] + (s.cur[i] - s.prev[i]) * td;
        q.open = Math.max(0, Math.min(1, v[0]));
        q.ground = v[1];
        q.walk = v[2];
        q.glide = v[3];
        q.hover = v[4];
        q.dive = v[5];
        q.guard = v[6];
        q.boost = v[7];
        q.bank = v[8];
        q.flap = v[9];
        q.speed = v[10];
        q.thrust = v[11];
        q.tilt = v[12];
        q.roll = v[13];
        q.time = p.age + td;
        return q;
    }

    public static double open(AbstractClientPlayerEntity p) {
        St s = ST.get(p.getId());
        return s == null ? 0 : s.cur[0];
    }
}
