package net.skyhawk.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.resonite.shield.client.KeyEdge;
import net.skyhawk.SkyhawkConfig;
import net.skyhawk.item.BlasterItem;
import net.skyhawk.item.WingRigItem;
import net.skyhawk.logic.SkyhawkLogic;
import net.skyhawk.network.SkyhawkNet;
import net.tempestmaul.client.render.CameraShake;

/**
 * 내 플레이어의 날개 비행 (플레이어 이동은 클라이언트가 정하므로 여기서 계산 → 서버엔 상태만 보고).
 *  - 땅에서 날개 편 채 점프 → 제트 도약 (높이 뜸), 계속 누르고 있으면 그대로 호버링
 *  - 공중 기본 = 활공 (겉날개 물리 바탕, 더 큰 날개라 덜 가라앉음). 시선으로 고도·속도를 바꾼다
 *  - W = 순항 분사, Ctrl+W = 제트 가속(최고 2.3), S = 공기 제동
 *  - A/D = 급선회 (몸이 기울고 안쪽 날개를 접는다)
 *  - 스페이스 누르고 있기 = 호버링 (날개를 세워 브레이크, 제자리 체공, WASD 로 천천히 이동, W+위를 보면 상승, Shift 같이 = 하강)
 *  - Shift = 급강하 (날개를 접고 내리꽂음). 공중에서 빈 곳 좌클릭 = 강습 (시선 방향으로 꽂힘)
 *  - 급강하 속도로 땅에 닿으면 다이브 슬램 충격파
 *  - Alt 또는 빈손 우클릭 누르고 있기 = 날개 가드 (앞으로 감싸 방패, 공중에선 낙하산처럼 천천히 내려감)
 */
public final class FlightController {
    private FlightController() {}

    public static int mode = SkyhawkLogic.M_GROUND;
    public static boolean guard;
    public static double bank, thrust, speed, burst;

    private static int sentMode = -1;
    private static boolean sentGuard;
    private static int hopWindow, hopGrace, diveLock;
    private static boolean prevJump, prevAttack;
    private static double turnRate;

    private static void send(int op) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(op);
        ClientPlayNetworking.send(SkyhawkNet.C2S, b);
    }

    public static void startTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            mode = SkyhawkLogic.M_GROUND;
            sentMode = -1;
            return;
        }
        boolean worn = WingRigItem.wearing(p), open = WingRigItem.deployed(p);
        while (KeyEdge.consume(SkyhawkClient.deployKey)) if (worn) send(SkyhawkNet.OP_TOGGLE);
        while (KeyEdge.consume(SkyhawkClient.droneKey)) send(SkyhawkNet.OP_DRONE);
        boolean free = mc.currentScreen == null;
        boolean jump = free && mc.options.jumpKey.isPressed();
        boolean jumpEdge = jump && !prevJump;
        prevJump = jump;
        // 떨어지다 점프 → 날개가 자동으로 펴짐
        if (worn && !open && jumpEdge && !p.isOnGround() && p.getVelocity().y < -0.25 && !p.getAbilities().flying
                && !p.hasVehicle() && !p.isTouchingWater() && !p.isClimbing()) send(SkyhawkNet.OP_TOGGLE);
        if (open && jumpEdge && p.isOnGround()) hopWindow = 4;
        // 가드: 왼쪽 Alt 누르기, 또는 빈손으로 우클릭 누르기
        boolean rmb = free && mc.options.useKey.isPressed() && p.getMainHandStack().isEmpty() && !(mc.crosshairTarget instanceof EntityHitResult);
        guard = open && free && (KeyEdge.held(SkyhawkClient.guardKey) || rmb) && !p.isSpectator();
        boolean atk = free && mc.options.attackKey.isPressed();
        boolean atkEdge = atk && !prevAttack;
        prevAttack = atk;
        if (open && atkEdge && airborne(p) && (mc.crosshairTarget == null || mc.crosshairTarget.getType() == HitResult.Type.MISS)
                && !BlasterItem.isBlaster(p.getMainHandStack())) {
            // 강습: 시선 방향으로 내리꽂기
            diveLock = 30;
            Vec3d look = p.getRotationVector();
            p.setVelocity(p.getVelocity().multiply(0.4).add(look.multiply(1.35)).add(0, -0.55, 0));
            burst = 1;
        }
        if (hopWindow > 0) hopWindow--;
        if (hopGrace > 0) hopGrace--;
        if (diveLock > 0) diveLock--;
        int m = open ? mode : SkyhawkLogic.M_GROUND;
        boolean g = open && guard;
        if (m != sentMode || g != sentGuard) {
            if (m == SkyhawkLogic.M_BOOST && sentMode != SkyhawkLogic.M_BOOST) {
                burst = 1;
                CameraShake.add(0.06f);
            }
            PacketByteBuf b = PacketByteBufs.create();
            b.writeVarInt(SkyhawkNet.OP_STATE);
            b.writeVarInt(m);
            b.writeBoolean(g);
            ClientPlayNetworking.send(SkyhawkNet.C2S, b);
            sentMode = m;
            sentGuard = g;
        }
        burst = Math.max(0, burst - 0.08);
    }

    private static boolean airborne(PlayerEntity p) {
        return !p.isOnGround() && !p.isTouchingWater() && !p.hasVehicle() && !p.getAbilities().flying;
    }

    /** 걷기/조작 입력 → 수평 방향 (시선 yaw 기준) */
    private static Vec3d horiz(PlayerEntity p, double fwd, double side) {
        double len = Math.sqrt(fwd * fwd + side * side);
        if (len < 1.0E-3) return Vec3d.ZERO;
        if (len > 1) {
            fwd /= len;
            side /= len;
        }
        double yaw = Math.toRadians(p.getYaw());
        double s = Math.sin(yaw), c = Math.cos(yaw);
        return new Vec3d(side * c - fwd * s, 0, fwd * c + side * s);
    }

    /** 겉날개 활공 공식 (바닐라와 같은 구조, 날개가 커서 덜 가라앉게) */
    private static Vec3d glide(Vec3d v, Vec3d look, float pitchDeg) {
        double f = Math.toRadians(pitchDeg);
        double d = Math.sqrt(look.x * look.x + look.z * look.z);
        double e = v.horizontalLength();
        double h = Math.cos(f);
        h = h * h * Math.min(1.0, look.length() / 0.4);
        v = v.add(0, SkyhawkConfig.GRAVITY_GLIDE * (-1.0 + h * 0.8), 0);
        if (v.y < 0 && d > 0) {
            double i = v.y * -0.1 * h;
            v = v.add(look.x * i / d, i, look.z * i / d);
        }
        if (f < 0 && d > 0) {
            double i = e * -Math.sin(f) * 0.04;
            v = v.add(-look.x * i / d, i * 3.2, -look.z * i / d);
        }
        if (d > 0) v = v.add((look.x / d * e - v.x) * 0.1, 0, (look.z / d * e - v.z) * 0.1);
        return v.multiply(0.99, 0.98, 0.99);
    }

    /** PlayerEntity.travel 머리에서 부른다. true 면 바닐라 이동을 건너뛴다. */
    public static boolean travel(PlayerEntity pe) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (pe != mc.player) return false;
        ClientPlayerEntity p = mc.player;
        boolean open = WingRigItem.deployed(p);
        if (!open || p.getAbilities().flying || p.hasVehicle() || p.isTouchingWater() || p.isInLava() || p.isClimbing() || p.isSpectator()) {
            settle();
            return false;
        }
        Vec3d v = p.getVelocity();
        // 제트 도약: 땅에서 점프한 다음 틱
        if (hopWindow > 0 && !p.isOnGround() && v.y > 0.2) {
            hopWindow = 0;
            hopGrace = 8;
            v = new Vec3d(v.x * 1.25, SkyhawkConfig.HOP_VELOCITY, v.z * 1.25);
            p.setVelocity(v);
            burst = 1;
            send(SkyhawkNet.OP_HOP);
            CameraShake.add(0.07f);
        }
        Input in = p.input;
        if (p.isOnGround()) {
            // 날개를 편 채 땅에 가만히 있으면 남은 속도가 조금도 미끄러지지 않게 (앞으로 슬금슬금 움직이던 것)
            boolean idle = Math.abs(in.movementForward) < 1.0E-3 && Math.abs(in.movementSideways) < 1.0E-3 && !in.jumping;
            if (idle) {
                Vec3d v0 = p.getVelocity();
                if (v0.horizontalLengthSquared() < 0.08 * 0.08) p.setVelocity(0, v0.y, 0);
            }
            SkyhawkDiag.idleGround(p, idle);
            settle();
            return false;
        }
        SkyhawkDiag.idleGround(p, false);
        double fwd = in.movementForward, side = in.movementSideways;
        boolean jump = in.jumping, sneak = in.sneaking;
        boolean sprint = mc.options.sprintKey.isPressed();
        Vec3d look = p.getRotationVector();
        double tgtThrust = 0, tgtBank = 0;
        boolean diving = false;
        if (guard) {
            // 날개 가드: 감싼 날개가 낙하산처럼 공기를 받는다
            mode = SkyhawkLogic.M_HOVER;
            Vec3d hv = horiz(p, fwd, side).multiply(0.03);
            v = new Vec3d(v.x * 0.86 + hv.x, Math.max(v.y - 0.045, -SkyhawkConfig.GUARD_FALL), v.z * 0.86 + hv.z);
            tgtThrust = 0.1;
        } else if (diveLock > 0 || (sneak && !jump)) {
            // 급강하
            mode = SkyhawkLogic.M_DIVE;
            diving = true;
            v = v.add(0, -SkyhawkConfig.DIVE_GRAVITY, 0);
            double sp = v.length();
            if (look.y < 0.3) v = v.add(look.multiply(sp).subtract(v).multiply(0.05));
            v = v.multiply(0.995);
            if (v.length() > SkyhawkConfig.DIVE_MAX) v = v.normalize().multiply(SkyhawkConfig.DIVE_MAX);
        } else if (jump) {
            // 호버링: 날개를 세워 브레이크 → 제자리 체공
            mode = SkyhawkLogic.M_HOVER;
            Vec3d h = horiz(p, fwd, side).multiply(SkyhawkConfig.HOVER_SPEED);
            double vy = sneak ? -0.3 : (fwd > 0.1 ? look.y * SkyhawkConfig.HOVER_SPEED * 1.2 : 0);
            if (hopGrace > 0) {
                // 도약 직후엔 솟구치는 힘을 살린다
                v = new Vec3d(v.x + (h.x - v.x) * 0.15, v.y - 0.05, v.z + (h.z - v.z) * 0.15);
            } else {
                Vec3d want = new Vec3d(h.x, vy, h.z);
                v = v.add(want.subtract(v).multiply(SkyhawkConfig.HOVER_RESPONSE));
            }
            tgtThrust = 0.5 + 0.3 * Math.min(1, v.length() / SkyhawkConfig.HOVER_SPEED);
            tgtBank = -Math.signum(side) * 0.8;
        } else {
            // 활공
            v = glide(v, look, p.getPitch());
            if (fwd > 0.1 && sprint) {
                mode = SkyhawkLogic.M_BOOST;
                v = v.add(look.multiply(SkyhawkConfig.BOOST_ACCEL)).add(look.multiply(SkyhawkConfig.BOOST_TARGET).subtract(v).multiply(SkyhawkConfig.BOOST_PULL));
                tgtThrust = 1;
            } else {
                mode = SkyhawkLogic.M_GLIDE;
                if (fwd > 0.1 && v.length() < SkyhawkConfig.CRUISE_MAX) {
                    v = v.add(look.multiply(SkyhawkConfig.CRUISE_ACCEL));
                    tgtThrust = 0.4;
                } else if (fwd < -0.1) {
                    v = v.multiply(0.95, 1, 0.95);
                }
            }
            // 선회: 회전 속도를 서서히 올리고 내려서 화면이 뚝뚝 끊기지 않게
            double want = Math.abs(side) > 0.05 ? -Math.signum(side) * SkyhawkConfig.TURN_RATE : 0;
            turnRate += (want - turnRate) * 0.3;
            if (Math.abs(turnRate) > 0.02) {
                double rate = turnRate;
                p.setYaw(p.getYaw() + (float) rate);
                // 속도 방향도 같이 돌려서 미끄러지지 않게
                double r = Math.toRadians(rate);
                double c = Math.cos(r), s = Math.sin(r);
                v = new Vec3d(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
                tgtBank = turnRate / SkyhawkConfig.TURN_RATE;
            }
        }
        if (mode != SkyhawkLogic.M_GLIDE && mode != SkyhawkLogic.M_BOOST) turnRate *= 0.6;
        if (v.length() > SkyhawkConfig.MAX_SPEED) v = v.normalize().multiply(SkyhawkConfig.MAX_SPEED);
        Vec3d before = v;
        p.setVelocity(v);
        p.move(MovementType.SELF, v);
        bank += (tgtBank - bank) * 0.18;
        thrust += (Math.max(tgtThrust, burst) - thrust) * 0.25;
        speed = before.length();
        if (p.isOnGround()) {
            // 착지: 급강하 속도면 슬램
            double impact = Math.max(-before.y, 0) + (diving ? before.horizontalLength() * 0.35 : 0);
            if ((diving || diveLock > 0) && impact >= SkyhawkConfig.SLAM_MIN_SPEED) {
                PacketByteBuf b = PacketByteBufs.create();
                b.writeVarInt(SkyhawkNet.OP_SLAM);
                b.writeFloat((float) impact);
                ClientPlayNetworking.send(SkyhawkNet.C2S, b);
                CameraShake.add((float) MathHelper.clamp(0.15 + impact * 0.12, 0, 0.5));
            }
            diveLock = 0;
            mode = SkyhawkLogic.M_GROUND;
        }
        return true;
    }

    /** 땅에서 날개 가드 중이면 거의 제자리 (방패처럼 버팀) */
    public static Vec3d groundInput(PlayerEntity pe, Vec3d in) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (pe == mc.player && guard && pe.isOnGround()) return in.multiply(0.25);
        return in;
    }

    private static void settle() {
        mode = SkyhawkLogic.M_GROUND;
        turnRate = 0;
        bank *= 0.8;
        thrust += (burst - thrust) * 0.3;
        speed *= 0.8;
    }
}
