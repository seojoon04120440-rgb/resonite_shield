package net.kraken.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.kraken.KrakenConfig;
import net.kraken.item.KrakenRigItem;
import net.kraken.network.KrakenNet;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.tempestmaul.client.render.CameraShake;

/**
 * 내 클라이언트의 크라켄 리그 조작과 기동.
 *  R(전용 키): 전개/수납 · G(전용 키): 4촉수 쓸어치기 · 등에 끼고 빈손이면 웅크리기+우클릭으로도 전개 · 좌클릭: 촉수 찌르기(바닥·벽이면 내려찍기)
 *  우클릭: 낚아채기(생물·아이템·블록) / 쥔 상태면 놓기 · 웅크리기+우클릭: 쥔 것 던지기
 *  점프 꾹: 촉수로 땅을 짚고 떠서 걷기 (높이 유지, 빠른 보행)
 *  벽을 향해 앞으로: 촉수를 벽에 박으며 등반 / 벽에서 웅크리기: 매달려 멈춤 / 꼭대기에서 넘어감
 *  웅크리기+점프 (땅에서): 촉수로 땅을 밀어 크게 도약
 */
public final class KrakenController {
    private KrakenController() {}

    public static boolean climbing, hovering;
    private static long lastClimb = -100;
    private static boolean prevJump, loggedFound;
    private static int jumpHeld;

    private static void send(int op) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(op);
        ClientPlayNetworking.send(KrakenNet.C2S_ACTION, b);
    }

    public static void startTick(MinecraftClient c) {
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null) {
            climbing = hovering = false;
            return;
        }
        ItemStack rig = KrakenRigItem.held(p);
        if (rig.isEmpty() || p.isSpectator()) {
            climbing = hovering = false;
            return;
        }
        if (!loggedFound) {
            loggedFound = true;
            org.slf4j.LoggerFactory.getLogger("hero_arsenal/kraken").info("[크라켄 리그] 클라이언트가 리그를 찾음: {}", rig.getItem());
        }
        boolean deployed = KrakenRigItem.isDeployed(rig);
        boolean main = KrakenRigItem.isRig(p.getMainHandStack());
        boolean screen = c.currentScreen != null;
        // 리그 전용 키: 전개/수납(R), 쓸어치기(G)
        boolean toggle = false, sweep = false;
        while (net.resonite.shield.client.KeyEdge.consume(KrakenClient.deployKey)) toggle = true;
        while (net.resonite.shield.client.KeyEdge.consume(KrakenClient.sweepKey)) sweep = true;
        if (!screen && sweep && deployed) send(KrakenNet.OP_SWEEP);
        // 예비 전개: 등에 끼고 빈손이면 웅크리기+우클릭으로도 펴고 접는다 (키를 바꿨거나 잊었을 때)
        boolean worn = !main && !KrakenRigItem.isRig(p.getOffHandStack()) && p.getMainHandStack().isEmpty();
        if (worn && !deployed && p.isSneaking() && !screen) {
            boolean use = false;
            while (c.options.useKey.wasPressed()) use = true;
            if (use) toggle = true;
        }
        if (!screen && toggle) {
            org.slf4j.LoggerFactory.getLogger("hero_arsenal/kraken").info("[크라켄 리그] 전개/수납 요청 보냄");
            send(KrakenNet.OP_DEPLOY);
        }
        // 등 슬롯에 끼고 빈손이면 클릭도 촉수가 가져간다 (촉수를 편 상태에서만)
        boolean freeHand = !main && p.getMainHandStack().isEmpty() && deployed;
        if ((main || freeHand) && !screen) {
            boolean use = false;
            while (c.options.useKey.wasPressed()) use = true;
            if (use) send(!deployed ? KrakenNet.OP_DEPLOY : p.isSneaking() ? KrakenNet.OP_THROW : KrakenNet.OP_GRAB);
            if (deployed) {
                boolean atk = false;
                while (c.options.attackKey.wasPressed()) atk = true;
                if (atk) send(KrakenNet.OP_STRIKE);
            }
        }
        if (!deployed) {
            climbing = hovering = false;
            prevJump = c.options.jumpKey.isPressed();
            return;
        }
        move(c, p, KrakenConfig.tier(KrakenRigItem.isReinforced(rig)));
    }

    private static void move(MinecraftClient c, ClientPlayerEntity p, int tier) {
        long now = c.world.getTime();
        boolean jump = c.options.jumpKey.isPressed() && c.currentScreen == null;
        boolean sneak = p.isSneaking();
        Vec3d v = p.getVelocity();
        float yaw = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        Vec3d left = new Vec3d(MathHelper.cos(yaw), 0, MathHelper.sin(yaw));

        // 도약: 웅크린 채 점프를 누른 순간 (땅에서)
        if (jump && !prevJump && sneak && p.isOnGround()) {
            p.setVelocity(fwd.x * KrakenConfig.LEAP_FORWARD[tier], KrakenConfig.LEAP_UP[tier], fwd.z * KrakenConfig.LEAP_FORWARD[tier]);
            send(KrakenNet.OP_LEAP);
            CameraShake.add(0.15f);
            prevJump = true;
            climbing = hovering = false;
            return;
        }
        prevJump = jump;
        jumpHeld = jump ? jumpHeld + 1 : 0;

        // 벽 타기
        boolean wall = p.horizontalCollision;
        if (wall && p.input.movementForward > 0 && !sneak) {
            p.setVelocity(v.x * 0.5 + fwd.x * 0.05, KrakenConfig.CLIMB_SPEED[tier], v.z * 0.5 + fwd.z * 0.05);
            climbing = true;
            hovering = false;
            lastClimb = now;
            p.fallDistance = 0;
            return;
        }
        if (wall && sneak && !p.isOnGround()) {
            p.setVelocity(0, 0, 0);
            climbing = true;
            hovering = false;
            lastClimb = now;
            p.fallDistance = 0;
            return;
        }
        if (climbing && !wall && now - lastClimb <= 3 && p.input.movementForward > 0) {
            // 꼭대기: 앞으로 넘어간다
            p.setVelocity(fwd.x * 0.32, 0.46, fwd.z * 0.32);
            climbing = false;
            return;
        }
        if (now - lastClimb > 3) climbing = false;

        // 떠서 걷기: 점프를 0.3초 이상 꾹 (짧게 누르면 그냥 점프)
        if (jump && !sneak && (jumpHeld > 6 || hovering)) {
            Vec3d at = p.getPos();
            BlockHitResult h = c.world.raycast(new RaycastContext(at.add(0, 0.2, 0), at.add(0, -KrakenConfig.HOVER_PROBE, 0),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
            if (h.getType() == HitResult.Type.BLOCK || p.isOnGround()) {
                double groundY = h.getType() == HitResult.Type.BLOCK ? h.getPos().y : p.getY();
                double targetY = groundY + KrakenConfig.HOVER_HEIGHT[tier];
                double vy = MathHelper.clamp((targetY - p.getY()) * 0.3, -0.35, 0.42);
                float f = p.input.movementForward, s = p.input.movementSideways;
                Vec3d dir = fwd.multiply(f).add(left.multiply(s));
                Vec3d hv = new Vec3d(v.x, 0, v.z).multiply(1 / 0.91 * 0.9);
                if (dir.lengthSquared() > 1.0E-4) hv = hv.add(dir.normalize().multiply(0.09));
                double max = KrakenConfig.HOVER_SPEED[tier];
                if (hv.length() > max) hv = hv.normalize().multiply(max);
                p.setVelocity(hv.x, vy, hv.z);
                p.fallDistance = 0;
                hovering = true;
                return;
            }
        }
        hovering = false;
    }
}
