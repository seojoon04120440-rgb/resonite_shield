package net.skyhawk.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Arm;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.skyhawk.network.SkyhawkNet;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 월드 연출: 블래스터 탄도(트레이서)·총 반동 상태, 드론 펄스, 다이브 슬램 충격파 고리, 가드 섬광.
 */
public final class SkyhawkFx {
    private SkyhawkFx() {}

    private static final float[] TRACER_CORE = {1f, 0.93f, 0.7f}, TRACER_GLOW = {1f, 0.55f, 0.15f};
    private static final float[] PULSE = {1f, 0.18f, 0.1f}, DUST = {1f, 0.86f, 0.62f}, GUARD = {0.75f, 0.9f, 1f};

    private record Tracer(Vec3d from, Vec3d to, double t0) {}
    private record Ring(Vec3d c, double t0, double power, int kind) {}

    private static final List<Tracer> TRACERS = new ArrayList<>();
    private static final List<Tracer> PULSES = new ArrayList<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static final Map<Long, Double> SHOTS = new HashMap<>();
    private static final Map<Integer, double[]> HEAT = new HashMap<>();

    private static double now(float td) {
        MinecraftClient c = MinecraftClient.getInstance();
        return c.world == null ? 0 : c.world.getTime() + td;
    }

    private static long key(int id, int hand) {
        return ((long) id << 1) | hand;
    }

    public static float recoil(int id, int hand, float td) {
        Double t = SHOTS.get(key(id, hand));
        if (t == null) return 0;
        double a = now(td) - t;
        return a < 0 || a > 3 ? 0 : (float) Math.pow(1 - a / 3, 1.6);
    }

    public static float flash(int id, int hand, float td) {
        Double t = SHOTS.get(key(id, hand));
        if (t == null) return 0;
        double a = now(td) - t;
        return a < 0 || a > 1.4 ? 0 : (float) (1 - a / 1.4);
    }

    public static float heat(int id) {
        double[] h = HEAT.get(id);
        if (h == null) return 0;
        double a = now(0) - h[1];
        return (float) Math.max(0, h[0] - Math.max(0, a - 2) * 0.035);
    }

    /** 총구 위치 (월드): 1인칭 내 시점이면 화면 속 총 위치, 아니면 몸 기준으로 앞으로 든 양손 */
    public static Vec3d muzzle(PlayerEntity p, int hand, float td) {
        MinecraftClient c = MinecraftClient.getInstance();
        Arm arm = hand == 0 ? p.getMainArm() : p.getMainArm().getOpposite();
        double side = arm == Arm.RIGHT ? 1 : -1;
        Vec3d fwd = p.getRotationVec(td);
        Vec3d right = fwd.crossProduct(new Vec3d(0, 1, 0));
        right = right.lengthSquared() < 1.0E-6 ? new Vec3d(1, 0, 0) : right.normalize();
        Vec3d up = right.crossProduct(fwd).normalize();
        Vec3d eye = p.getCameraPosVec(td);
        if (p == c.player && c.options.getPerspective().isFirstPerson()) {
            return eye.add(right.multiply(side * 0.27)).add(up.multiply(-0.17)).add(fwd.multiply(0.7));
        }
        return eye.add(right.multiply(side * 0.36)).add(up.multiply(-0.22)).add(fwd.multiply(0.9));
    }

    public static void onTracer(int shooter, int hand, Vec3d end, int hit, float heat) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        double t = now(0);
        SHOTS.put(key(shooter, hand), t);
        HEAT.put(shooter, new double[]{heat, t});
        Entity e = c.world.getEntityById(shooter);
        if (!(e instanceof PlayerEntity p)) return;
        Vec3d from = muzzle(p, hand, 1f);
        TRACERS.add(new Tracer(from, end, t));
        var r = c.world.random;
        if (hit == SkyhawkNet.HIT_BLOCK) {
            for (int i = 0; i < 3; i++)
                c.world.addParticle(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, (r.nextDouble() - 0.5) * 0.3, r.nextDouble() * 0.2, (r.nextDouble() - 0.5) * 0.3);
            if (r.nextInt(3) == 0) c.world.addParticle(ParticleTypes.SMOKE, end.x, end.y, end.z, 0, 0.02, 0);
        } else if (hit == SkyhawkNet.HIT_ENTITY) {
            for (int i = 0; i < 3; i++)
                c.world.addParticle(ParticleTypes.CRIT, end.x, end.y, end.z, (r.nextDouble() - 0.5) * 0.4, r.nextDouble() * 0.3, (r.nextDouble() - 0.5) * 0.4);
        }
    }

    public static void onPulse(int droneId, Vec3d at) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        Entity d = c.world.getEntityById(droneId);
        if (d == null) return;
        PULSES.add(new Tracer(d.getPos().add(0, 0.15, 0), at, now(0)));
        RINGS.add(new Ring(at, now(0), 0.4, 2));
        for (int i = 0; i < 6; i++)
            c.world.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, (c.world.random.nextDouble() - 0.5) * 0.5, c.world.random.nextDouble() * 0.3, (c.world.random.nextDouble() - 0.5) * 0.5);
    }

    public static void slam(Vec3d c, double power) {
        RINGS.add(new Ring(c.add(0, 0.08, 0), now(0), power, 0));
        RINGS.add(new Ring(c.add(0, 0.12, 0), now(0) + 3, power * 0.7, 0));
    }

    public static void guardFlash(Vec3d c) {
        RINGS.add(new Ring(c, now(0), 1, 1));
    }

    public static void overheat(AbstractClientPlayerEntity p) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        for (int hand = 0; hand < 2; hand++) {
            Vec3d m = muzzle(p, hand, 1f);
            for (int i = 0; i < 6; i++)
                c.world.addParticle(ParticleTypes.CLOUD, m.x, m.y, m.z, (c.world.random.nextDouble() - 0.5) * 0.05, 0.05 + c.world.random.nextDouble() * 0.05, (c.world.random.nextDouble() - 0.5) * 0.05);
        }
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null || ctx.matrixStack() == null) return;
        if (TRACERS.isEmpty() && PULSES.isEmpty() && RINGS.isEmpty()) return;
        double t = now(ctx.tickDelta());
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        for (Iterator<Tracer> it = TRACERS.iterator(); it.hasNext(); ) {
            Tracer tr = it.next();
            double a = t - tr.t0;
            if (a > 4) {
                it.remove();
                continue;
            }
            if (a < 0) continue;
            float fade = (float) Math.max(0, 1 - a / 4);
            Vec3d d = tr.to.subtract(tr.from);
            // 희미한 전체 궤적 + 날아가는 밝은 탄두
            Fx.strip(vc, mat, tr.from, tr.to, cam, 0.025, TRACER_GLOW, 0.22f * fade, 0.08f * fade);
            double head = Math.min(1, a / 1.1), tail = Math.max(0, head - 3.5 / Math.max(1, d.length()));
            Vec3d h = tr.from.add(d.multiply(head)), tl = tr.from.add(d.multiply(tail));
            if (a < 1.6) {
                Fx.strip(vc, mat, tl, h, cam, 0.06, TRACER_GLOW, 0.1f, 0.65f);
                Fx.strip(vc, mat, tl, h, cam, 0.022, TRACER_CORE, 0.2f, 1f);
            }
            if (a < 1.2) Fx.glowBall(vc, mat, tr.from, cam, 0.12 * (1 - a / 1.2), TRACER_CORE, 0.8f);
        }
        for (Iterator<Tracer> it = PULSES.iterator(); it.hasNext(); ) {
            Tracer tr = it.next();
            double a = t - tr.t0;
            if (a > 7) {
                it.remove();
                continue;
            }
            float f = (float) Math.max(0, 1 - a / 7);
            Fx.strip(vc, mat, tr.from, tr.to, cam, 0.09 * f + 0.02, PULSE, 0.5f * f, 0.8f * f);
            Fx.strip(vc, mat, tr.from, tr.to, cam, 0.025, Fx.WHITE_HOT, 0.8f * f, 0.9f * f);
        }
        for (Iterator<Ring> it = RINGS.iterator(); it.hasNext(); ) {
            Ring r = it.next();
            double a = t - r.t0;
            double life = r.kind == 0 ? 13 : 6;
            if (a > life) {
                it.remove();
                continue;
            }
            if (a < 0) continue;
            double k = a / life;
            switch (r.kind) {
                case 0 -> {
                    double R = 0.6 + (2.8 + 3.5 * r.power) * Math.pow(k, 0.55);
                    Fx.softRing(vc, mat, r.c, new Vec3d(0, 1, 0), R, 0.35 + 0.4 * k, DUST, (float) (0.75 * (1 - k)), 40, 0);
                    Fx.annulus(vc, mat, r.c.add(0, 0.05, 0), new Vec3d(0, 1, 0), R * 0.92, 0.12, Fx.WHITE_HOT, 0f, (float) (0.6 * (1 - k)), 40, 0);
                }
                case 1 -> {
                    Fx.glowBall(vc, mat, r.c, cam, 0.7 * (1 - k * 0.5), GUARD, (float) (0.7 * (1 - k)));
                    Fx.softRing(vc, mat, r.c, r.c.subtract(cam), 0.3 + 1.2 * k, 0.12, GUARD, (float) (0.6 * (1 - k)), 24, 0);
                }
                default -> Fx.glowBall(vc, mat, r.c, cam, 0.5 * (1 - k), PULSE, (float) (0.8 * (1 - k)));
            }
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }

    public static void clear() {
        TRACERS.clear();
        PULSES.clear();
        RINGS.clear();
        SHOTS.clear();
        HEAT.clear();
    }
}
