package net.grapple.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.grapple.GrappleConfig;
import net.grapple.api.GrappleModules;
import net.grapple.api.GrappleStats;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.logic.GrappleAim;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.tempestmaul.client.render.CameraShake;

/**
 * 내 클라이언트의 그래플 조작과 몸 물리.
 *  우클릭 누름 → 쏘기, 떼기 → 놓기 (스윙 관성 보너스 / 슬링샷 발사)
 *  좌클릭 (근접 대상이 없을 때) → 결박·당기기·지퍼 줄
 *  스윙: 줄 길이 제약 (바깥으로 나가려는 속도만 지우고 살짝 당겨 붙임) + 이동키로 접선 방향 가속
 *       점프 꾹 = 감기(짧게), 웅크리기 꾹 = 풀기(길게)
 *  슬링샷: 버티는 동안 최대 1초 충전 (몸이 뒤로 버팀), 떼면 앵커 쪽으로 새총처럼 날아감
 *  지퍼: 앵커로 빠르게 끌려가 도착하면 위로 살짝 넘어감 (난간 오르기)
 *  파쿠르 콤보: 그래플로 날아오른 뒤 착지 순간(5틱 안)에 점프하면 앞으로 부스트, 연속으로 최대 3단(슈트면 더)
 */
public final class SwingController {
    private SwingController() {}

    private static boolean useHeld;
    private static int lastLineId = -1, releasedLineId = -1;
    private static double ropeLen = -1;
    private static int slingCharge, zipTicks;
    private static float reelAngle, prevReelAngle;

    // 파쿠르
    private static boolean momentum, wasGround = true;
    private static long flightStart = -1;
    private static long landTime = -100;
    private static int combo;
    public static int hudCombo;
    public static boolean hudPerfect;
    public static long hudComboTime = -100;

    // 미리보기 (HUD·월드 조준점)
    public static GrappleAim.Anchor preview;
    public static boolean previewValid;

    public static int slingCharge() {
        return slingCharge;
    }

    public static boolean useHeld() {
        return useHeld;
    }

    public static float reelAngle(float td) {
        return MathHelper.lerp(td, prevReelAngle, reelAngle);
    }

    private static void send(int op, int arg) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(op);
        b.writeVarInt(arg);
        ClientPlayNetworking.send(GrappleNet.C2S_ACTION, b);
    }

    private static void reset() {
        useHeld = false;
        ropeLen = -1;
        slingCharge = 0;
        preview = null;
    }

    /** 틱 시작: 입력을 바닐라보다 먼저 가로채고, 줄 물리를 속도에 반영 */
    public static void startTick(MinecraftClient c) {
        ClientPlayerEntity p = c.player;
        prevReelAngle = reelAngle;
        if (p == null || c.world == null) {
            reset();
            return;
        }
        boolean holding = GrappleCuffsItem.isCuffs(p.getMainHandStack()) && !p.isSpectator();
        if (!holding) {
            if (useHeld) send(GrappleNet.OP_RELEASE, 0);
            reset();
            return;
        }
        GrappleStats s = GrappleModules.stats(p);
        boolean usePress = false, attackPress = false;
        boolean screen = c.currentScreen != null;
        if (!screen) {
            while (c.options.useKey.wasPressed()) usePress = true;
            // 근접 거리에 생물이 있으면 좌클릭은 바닐라 펀치로 둔다
            if (c.crosshairTarget == null || c.crosshairTarget.getType() != HitResult.Type.ENTITY) {
                while (c.options.attackKey.wasPressed()) attackPress = true;
            }
        }
        boolean useDown = !screen && c.options.useKey.isPressed();
        // 전투 웹: R = 모드 순환, G = 발사 (방패와 같은 키, 커프를 들었을 때만 커프가 가져간다), 웅크리기+우클릭(줄 안 걸린 상태) = 발사
        boolean cycle = false, combat = false;
        while (net.resonite.shield.client.KeyEdge.consume(net.resonite.shield.client.ResoniteShieldClient.throwKey)) cycle = true;
        while (net.resonite.shield.client.KeyEdge.consume(net.resonite.shield.client.ResoniteShieldClient.bashKey)) combat = true;
        GrappleLineEntity cur = GrappleClientState.mainLine(p.getId());
        boolean tethered = cur != null && cur.isAttached();
        if (usePress && p.isSneaking() && !tethered && !useHeld) {
            usePress = false;
            combat = true;
        }
        if (!screen && cycle) send(GrappleNet.OP_MODE_CYCLE, 0);
        if (!screen && combat) send(GrappleNet.OP_COMBAT_FIRE, 0);
        if (usePress) {
            send(GrappleNet.OP_FIRE, 0);
            useHeld = true;
            slingCharge = 0;
        } else if (useHeld && !useDown) {
            useHeld = false;
            releaseLocal(p, s);
            send(GrappleNet.OP_RELEASE, slingCharge);
        }
        if (attackPress) send(GrappleNet.OP_STRAND, 0);

        GrappleLineEntity line = GrappleClientState.mainLine(p.getId());
        preview = line != null && line.isAttached() ? null : GrappleAim.find(p, s);
        if (line == null || !line.isAttached() || line.getId() == releasedLineId) {
            ropeLen = -1;
            flightKeep(p, c.world.getTime());
            return;
        }
        flightStart = -1;
        if (line.getId() != lastLineId) {
            lastLineId = line.getId();
            ropeLen = -1;
            slingCharge = 0;
            zipTicks = 0;
        }
        Vec3d a = line.getAnchor();
        switch (line.getKind()) {
            case GrappleLineEntity.KIND_SWING -> swing(c, p, s, a);
            case GrappleLineEntity.KIND_SLING -> {
                if (useHeld) {
                    if (slingCharge < GrappleConfig.SLING_CHARGE) {
                        slingCharge++;
                        if (slingCharge % 5 == 0) p.playSound(GrappleSounds.SLING_CHARGE, 0.35f, 0.8f + slingCharge * 0.03f);
                        if (slingCharge == GrappleConfig.SLING_CHARGE) CameraShake.add(0.06f);
                    }
                    Vec3d v = p.getVelocity();
                    Vec3d back = new Vec3d(p.getX() - a.x, 0, p.getZ() - a.z);
                    back = back.lengthSquared() < 1.0E-4 ? Vec3d.ZERO : back.normalize().multiply(0.012 * slingCharge / GrappleConfig.SLING_CHARGE);
                    p.setVelocity(v.x * 0.35 + back.x, v.y, v.z * 0.35 + back.z);
                }
            }
            case GrappleLineEntity.KIND_ZIP -> zip(p, s, line, a);
            default -> { }
        }
    }

    private static void swing(MinecraftClient c, ClientPlayerEntity p, GrappleStats s, Vec3d a) {
        Vec3d hold = p.getPos().add(0, 1.2, 0);
        if (ropeLen < 0) {
            ropeLen = Math.max(GrappleConfig.MIN_ROPE, hold.distanceTo(a) * GrappleConfig.ATTACH_TAUT);
            CameraShake.add(0.07f);
            // 걸리는 순간 앵커 쪽 + 보는 방향으로 한 번 확 끌어당김
            Vec3d toA = a.subtract(hold).normalize();
            Vec3d look = p.getRotationVec(1f);
            Vec3d tug = toA.multiply(0.45).add(new Vec3d(look.x, 0, look.z).multiply(0.35));
            p.setVelocity(p.getVelocity().add(tug.multiply(s.swingPower)));
        }
        if (c.options.jumpKey.isPressed()) {
            ropeLen = Math.max(GrappleConfig.MIN_ROPE, ropeLen - GrappleConfig.REEL_IN * s.reelSpeed);
            reelAngle -= 0.9f;
        } else if (c.options.sneakKey.isPressed()) {
            ropeLen = Math.min(s.range, ropeLen + GrappleConfig.REEL_OUT * s.reelSpeed);
            reelAngle += 0.7f;
        }
        Vec3d v = p.getVelocity();
        float f = p.input.movementForward, st = p.input.movementSideways;
        if ((f != 0 || st != 0) && !p.isOnGround()) {
            float yaw = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
            Vec3d left = new Vec3d(MathHelper.cos(yaw), 0, MathHelper.sin(yaw));
            Vec3d d = fwd.multiply(f).add(left.multiply(st)).normalize();
            Vec3d r = hold.subtract(a).normalize();
            Vec3d t = d.subtract(r.multiply(d.dotProduct(r)));
            if (t.lengthSquared() > 1.0E-6) v = v.add(t.normalize().multiply(GrappleConfig.PUMP * s.swingPower));
        }
        Vec3d next = hold.add(v);
        Vec3d rv = next.subtract(a);
        double dist = rv.length();
        if (dist > ropeLen && dist > 1.0E-4) {
            Vec3d n = rv.multiply(1 / dist);
            double vr = v.dotProduct(n);
            if (vr > 0) v = v.subtract(n.multiply(vr));
            v = v.subtract(n.multiply((dist - ropeLen) * 0.45));
        }
        if (!p.isOnGround()) {
            // 진행 방향(줄에 수직)으로 관성 유지 가속
            Vec3d r = hold.subtract(a).normalize();
            Vec3d tv = v.subtract(r.multiply(v.dotProduct(r)));
            if (tv.lengthSquared() > 0.09) v = v.add(tv.normalize().multiply(GrappleConfig.SWING_DRIVE * s.swingPower));
            // 바닐라 공기 저항(수평 ×0.91)을 상쇄
            double k = GrappleConfig.SWING_KEEP / 0.91;
            v = new Vec3d(v.x * k, v.y, v.z * k);
        }
        double sp = v.length();
        if (sp > s.maxSpeed) v = v.multiply(s.maxSpeed / sp);
        p.setVelocity(v);
        p.fallDistance = 0;
    }

    /** 놓은 뒤 비행: 공기 저항을 줄여 멀리 날아가게 */
    private static void flightKeep(ClientPlayerEntity p, long now) {
        if (flightStart < 0 || p.isOnGround() || p.isTouchingWater() || p.isFallFlying() || now - flightStart > GrappleConfig.FLIGHT_KEEP_TICKS) {
            flightStart = -1;
            return;
        }
        Vec3d v = p.getVelocity();
        double k = GrappleConfig.FLIGHT_KEEP / 0.91;
        p.setVelocity(v.x * k, v.y, v.z * k);
    }

    private static void zip(ClientPlayerEntity p, GrappleStats s, GrappleLineEntity line, Vec3d a) {
        zipTicks++;
        Vec3d hold = p.getPos().add(0, 0.9, 0);
        Vec3d d = a.subtract(hold);
        double dist = d.length();
        if (dist < GrappleConfig.ZIP_ARRIVE || zipTicks > GrappleConfig.ZIP_MAX_TICKS || (p.horizontalCollision && zipTicks > 6 && dist < 4)) {
            Vec3d n = dist < 1.0E-3 ? Vec3d.ZERO : d.multiply(1 / dist);
            p.setVelocity(n.x * 0.35, GrappleConfig.ZIP_VAULT, n.z * 0.35);
            releasedLineId = line.getId();
            momentum = true;
            send(GrappleNet.OP_RELEASE, 0);
            return;
        }
        double speed = Math.min(s.zipSpeed, dist * 0.5 + 0.4);
        p.setVelocity(d.multiply(speed / dist));
        reelAngle -= 1.2f;
        p.fallDistance = 0;
    }

    /** 우클릭을 뗐을 때 (서버로 보내기 전에 몸에 바로 반영) */
    private static void releaseLocal(ClientPlayerEntity p, GrappleStats s) {
        GrappleLineEntity line = GrappleClientState.mainLine(p.getId());
        if (line == null || !line.isAttached() || line.getId() == releasedLineId) return;
        releasedLineId = line.getId();
        Vec3d a = line.getAnchor();
        if (line.getKind() == GrappleLineEntity.KIND_SWING) {
            Vec3d v = p.getVelocity().multiply(GrappleConfig.RELEASE_BOOST);
            v = v.add(0, v.y > -0.2 ? GrappleConfig.RELEASE_UP : 0.1, 0);
            double sp = v.length(), cap = s.maxSpeed * 1.1;
            if (sp > cap) v = v.multiply(cap / sp);
            p.setVelocity(v);
            momentum = true;
            flightStart = p.getWorld().getTime();
        } else if (line.getKind() == GrappleLineEntity.KIND_SLING) {
            Vec3d h = new Vec3d(a.x - p.getX(), 0, a.z - p.getZ());
            if (h.lengthSquared() < 1.0E-4) return;
            h = h.normalize();
            int ch = slingCharge;
            double power = (GrappleConfig.SLING_BASE + GrappleConfig.SLING_PER_TICK * ch) * s.slingPower;
            double up = GrappleConfig.SLING_UP_BASE + GrappleConfig.SLING_UP_PER_TICK * ch;
            if (ch < 4) {
                power *= 0.5;
                up *= 0.7;
            }
            p.setVelocity(h.x * power, up, h.z * power);
            momentum = true;
            flightStart = p.getWorld().getTime();
            CameraShake.add(0.08f + 0.12f * ch / GrappleConfig.SLING_CHARGE);
        }
    }

    /** 틱 끝: 파쿠르 콤보 판정 (착지 직후 점프) */
    public static void endTick(MinecraftClient c) {
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null) return;
        long now = c.world.getTime();
        boolean ground = p.isOnGround();
        boolean holding = !GrappleCuffsItem.held(p).isEmpty();
        if (!holding || p.isTouchingWater() || p.hasVehicle() || p.getAbilities().flying) {
            momentum = false;
            combo = 0;
        }
        if (momentum) {
            if (ground && !wasGround) landTime = now;
            GrappleLineEntity line = GrappleClientState.mainLine(p.getId());
            boolean tethered = line != null && line.isAttached();
            if (!ground && wasGround && p.getVelocity().y > 0.25 && !tethered) {
                long dt = now - landTime;
                if (dt <= GrappleConfig.COMBO_WINDOW) {
                    GrappleStats s = GrappleModules.stats(p);
                    combo = Math.min(s.maxCombo, combo + 1);
                    boolean perfect = dt <= GrappleConfig.COMBO_PERFECT;
                    boost(p, s, combo, perfect);
                    flightStart = now;
                    send(GrappleNet.OP_COMBO, combo | (perfect ? 0x100 : 0));
                    hudCombo = combo;
                    hudPerfect = perfect;
                    hudComboTime = now;
                } else {
                    momentum = false;
                    combo = 0;
                }
            }
            if (ground && now - landTime > GrappleConfig.COMBO_WINDOW) {
                momentum = false;
                combo = 0;
            }
        }
        wasGround = ground;
    }

    private static void boost(ClientPlayerEntity p, GrappleStats s, int combo, boolean perfect) {
        Vec3d v = p.getVelocity();
        double hv = Math.hypot(v.x, v.z);
        float yaw = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        double mult = GrappleConfig.COMBO_BASE + GrappleConfig.COMBO_PER * combo + (perfect ? 0.12 : 0);
        double cap = GrappleConfig.COMBO_CAP * s.maxSpeed / GrappleConfig.MAX_SPEED;
        double sp = Math.min(cap, Math.max(hv, 0.45) * mult);
        p.setVelocity(fwd.x * sp, v.y + 0.06 * combo + (perfect ? 0.08 : 0), fwd.z * sp);
        CameraShake.add(perfect ? 0.1f : 0.05f);
    }
}
