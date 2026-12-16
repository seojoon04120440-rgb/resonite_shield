package net.grapple.client.combat;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.grapple.client.render.FiberLayer;
import net.grapple.combat.WebbedEffectHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 클라이언트 전투 웹 연출.
 *  - 결박된 생물: 몸을 감싼 3D 거미줄 고치 (반투명 막 + 몸을 휘감는 섬유 띠 + 엇갈린 줄), 감길 때 조여들고 풀릴 때 느슨해짐
 *  - 감전 경직: 몸 둘레로 튀는 푸른 스파크 아크
 *  - 테이저 연쇄 아크, 그레네이드 폭발(사방으로 뻗는 거미줄 + 바닥 고리), 결박 파쇄 섬광, 블록 자국
 */
public final class CombatFxClient {
    private CombatFxClient() {}

    private record Held(int kind, long start, long end) {}

    private record Fx2(int type, List<Vec3d> pts, long start) {}

    private static final Map<Integer, Held> HELD = new HashMap<>();
    private static final List<Fx2> FX = new ArrayList<>();

    public static final float[] WEB = {0.95f, 0.97f, 1f};
    public static final float[] BLUE = {0.35f, 0.62f, 1f};

    public static void onWebbed(int id, int kind, int ticks) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        long now = c.world.getTime();
        if (kind == WebbedEffectHandler.KIND_NONE) {
            HELD.remove(id);
            return;
        }
        Held old = HELD.get(id);
        long start = old != null && old.kind == kind && now < old.end ? old.start : now;
        HELD.put(id, new Held(kind, start, now + ticks));
    }

    public static void onFx(int type, List<Vec3d> pts) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        FX.add(new Fx2(type, pts, c.world.getTime()));
    }

    public static boolean isWebbed(int id) {
        Held h = HELD.get(id);
        return h != null && h.kind == WebbedEffectHandler.KIND_WEBBED;
    }

    public static void tick(MinecraftClient c) {
        if (c.world == null) {
            HELD.clear();
            FX.clear();
            return;
        }
        long now = c.world.getTime();
        HELD.values().removeIf(h -> now > h.end + 2);
        FX.removeIf(f -> now - f.start > 24);
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null || ctx.matrixStack() == null || (HELD.isEmpty() && FX.isEmpty())) return;
        float td = ctx.tickDelta();
        float now = c.world.getTime() + td;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        VertexConsumer fiber = imm.getBuffer(FiberLayer.FIBER);
        for (Iterator<Map.Entry<Integer, Held>> it = HELD.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Held> en = it.next();
            Entity e = c.world.getEntityById(en.getKey());
            if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                it.remove();
                continue;
            }
            if (en.getValue().kind == WebbedEffectHandler.KIND_WEBBED && !(le == c.player && c.options.getPerspective().isFirstPerson())) {
                cocoon(fiber, mat, le, td, now, en.getValue(), cam);
            }
        }
        imm.draw(FiberLayer.FIBER);
        VertexConsumer glow = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        for (Map.Entry<Integer, Held> en : HELD.entrySet()) {
            if (en.getValue().kind != WebbedEffectHandler.KIND_SHOCKED) continue;
            Entity e = c.world.getEntityById(en.getKey());
            if (e instanceof LivingEntity le) sparks(glow, mat, le, td, now, cam);
        }
        for (Fx2 f : FX) {
            float age = now - f.start;
            switch (f.type) {
                case WebbedEffectHandler.FX_ARC -> arcs(glow, mat, f, age, cam);
                case WebbedEffectHandler.FX_SHATTER -> shatterGlow(glow, mat, f, age, cam);
                default -> { }
            }
        }
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
        fiber = imm.getBuffer(FiberLayer.FIBER);
        for (Fx2 f : FX) {
            float age = now - f.start;
            switch (f.type) {
                case WebbedEffectHandler.FX_BURST -> burst(fiber, mat, f, age, cam, c);
                case WebbedEffectHandler.FX_SHATTER -> shatterStrands(fiber, mat, f, age, cam);
                case WebbedEffectHandler.FX_SPLAT -> splat(fiber, mat, f, age, cam, c);
                default -> { }
            }
        }
        imm.draw(FiberLayer.FIBER);
        m.pop();
    }

    static float brightness(net.minecraft.world.World w, Vec3d at) {
        int packed = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(at));
        int bl = LightmapTextureManager.getBlockLightCoordinates(packed);
        float sky = LightmapTextureManager.getSkyLightCoordinates(packed) * (1f - w.getAmbientDarkness() / 11f);
        return 0.35f + 0.65f * Math.max(bl, sky) / 15f;
    }

    /** 3D 거미줄 고치 */
    private static void cocoon(VertexConsumer vc, Matrix4f mat, LivingEntity e, float td, float now, Held h, Vec3d cam) {
        Vec3d base = e.getLerpedPos(td);
        float w = e.getWidth(), ht = e.getHeight();
        float br = brightness(e.getWorld(), base.add(0, ht * 0.5, 0));
        float[] col = {WEB[0] * br, WEB[1] * br, WEB[2] * br};
        float grow = MathHelper.clamp((now - h.start) / 5f, 0f, 1f);
        float left = h.end - now;
        float fade = MathHelper.clamp(left / 15f, 0f, 1f);
        float loose = 1f + (1f - fade) * 0.25f;
        double rx = (w * 0.62 + 0.08) * (1.5 - 0.5 * grow) * loose, ry = ht * 0.56 * (1.3 - 0.3 * grow) * loose;
        Vec3d c = base.add(0, ht * 0.5, 0);
        float yaw = MathHelper.lerpAngleDegrees(td, e.prevBodyYaw, e.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Random r = new Random(e.getId() * 7919L);
        float alpha = grow * fade;
        // 반투명 막 (군데군데 얇고 두꺼움)
        int lat = 9, lon = 14;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = Math.PI * 2 * j / lon + yaw, p1 = Math.PI * 2 * (j + 1) / lon + yaw;
                float a = alpha * (0.12f + 0.22f * r.nextFloat());
                Vec3d q0 = ell(c, rx, ry, t0, p0), q1 = ell(c, rx, ry, t0, p1), q2 = ell(c, rx, ry, t1, p1), q3 = ell(c, rx, ry, t1, p0);
                Fx.v(vc, mat, q0, col, a); Fx.v(vc, mat, q1, col, a); Fx.v(vc, mat, q2, col, a); Fx.v(vc, mat, q3, col, a);
            }
        }
        // 몸을 휘감는 섬유 띠 (기울어진 고리 여러 겹)
        Vec3d camL = cam;
        for (int k = 0; k < 12; k++) {
            Vec3d axis = new Vec3d(r.nextGaussian() * 0.45, 1, r.nextGaussian() * 0.45).normalize();
            Vec3d[] b = Fx.basis(axis);
            double off = (r.nextDouble() - 0.5) * 1.3;
            Vec3d prev = null;
            int seg = 22;
            for (int s = 0; s <= seg; s++) {
                double a = Math.PI * 2 * s / seg;
                Vec3d dir = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a))).add(axis.multiply(off * 0.5));
                double len = Math.sqrt(dir.x * dir.x / (rx * rx) + dir.y * dir.y / (ry * ry) + dir.z * dir.z / (rx * rx));
                Vec3d p = c.add(dir.multiply(1.02 / Math.max(1.0E-3, len)));
                if (prev != null) Fx.strip(vc, mat, prev, p, camL, 0.022, col, 0.85f * alpha, 0.85f * alpha);
                prev = p;
            }
        }
        // 엇갈린 줄 (위아래로 비스듬히)
        for (int k = 0; k < 6; k++) {
            double a0 = Math.PI * 2 * k / 6 + yaw, a1 = a0 + Math.PI * (0.7 + r.nextDouble() * 0.4);
            Vec3d p0 = ell(c, rx, ry, Math.PI * 0.82, a0), p1 = ell(c, rx, ry, Math.PI * 0.18, a1);
            Fx.strip(vc, mat, p0, p1, camL, 0.016, col, 0.7f * alpha, 0.7f * alpha);
        }
        // 바닥에 들러붙은 끈
        for (int k = 0; k < 5; k++) {
            double a = Math.PI * 2 * k / 5 + yaw + r.nextDouble();
            Vec3d top = ell(c, rx, ry, Math.PI * 0.75, a);
            Vec3d foot = base.add(Math.cos(a) * rx * 1.7, 0.02, Math.sin(a) * rx * 1.7);
            Fx.strip(vc, mat, top, foot, camL, 0.014, col, 0.75f * alpha, 0.3f * alpha);
        }
    }

    private static Vec3d ell(Vec3d c, double rx, double ry, double theta, double phi) {
        return c.add(Math.sin(theta) * Math.cos(phi) * rx, Math.cos(theta) * ry, Math.sin(theta) * Math.sin(phi) * rx);
    }

    private static void sparks(VertexConsumer vc, Matrix4f mat, LivingEntity e, float td, float now, Vec3d cam) {
        Vec3d base = e.getLerpedPos(td);
        float w = e.getWidth(), h = e.getHeight();
        long seed = (long) (now / 2) * 31 + e.getId();
        Random r = new Random(seed);
        for (int i = 0; i < 3; i++) {
            Vec3d a = base.add((r.nextDouble() - 0.5) * w * 1.3, r.nextDouble() * h, (r.nextDouble() - 0.5) * w * 1.3);
            Vec3d b = base.add((r.nextDouble() - 0.5) * w * 1.3, r.nextDouble() * h, (r.nextDouble() - 0.5) * w * 1.3);
            Fx.lightning(vc, mat, a, b, cam, 0.15, 0.022, Fx.WHITE_HOT, BLUE, 0.9f, seed + i, 4);
        }
    }

    private static void arcs(VertexConsumer vc, Matrix4f mat, Fx2 f, float age, Vec3d cam) {
        if (age > 9) return;
        float a = 1f - age / 9f;
        long seed = (long) (age / 1.5f);
        for (int i = 0; i + 1 < f.pts.size(); i += 2) {
            Vec3d p0 = f.pts.get(i), p1 = f.pts.get(i + 1);
            Fx.lightning(vc, mat, p0, p1, cam, 0.35, 0.05, Fx.WHITE_HOT, BLUE, a, seed * 13 + i, 7);
            Fx.lightning(vc, mat, p0, p1, cam, 0.5, 0.025, Fx.WHITE_HOT, BLUE, a * 0.6f, seed * 29 + i + 7, 6);
            Fx.glowBall(vc, mat, p1, cam, 0.7, BLUE, 0.6f * a);
        }
    }

    private static void shatterGlow(VertexConsumer vc, Matrix4f mat, Fx2 f, float age, Vec3d cam) {
        if (age > 8) return;
        Vec3d c = f.pts.get(0);
        float a = 1f - age / 8f;
        Fx.glowBall(vc, mat, c, cam, 0.6 + age * 0.15, Fx.WHITE_HOT, 0.8f * a);
        Random r = new Random((long) (age / 2) * 17);
        for (int i = 0; i < 4; i++) {
            Vec3d d = new Vec3d(r.nextGaussian(), r.nextGaussian() * 0.6, r.nextGaussian()).normalize().multiply(0.6 + age * 0.1);
            Fx.lightning(vc, mat, c, c.add(d), cam, 0.15, 0.02, Fx.WHITE_HOT, BLUE, a, (long) age * 7 + i, 4);
        }
    }

    /** 결박 파쇄: 찢어진 섬유 조각이 사방으로 */
    private static void shatterStrands(VertexConsumer vc, Matrix4f mat, Fx2 f, float age, Vec3d cam) {
        if (age > 14) return;
        Vec3d c = f.pts.get(0);
        float a = 1f - age / 14f;
        Random r = new Random(c.hashCode());
        double k = 1 - Math.pow(1 - Math.min(1, age / 10.0), 3);
        for (int i = 0; i < 14; i++) {
            Vec3d d = new Vec3d(r.nextGaussian(), r.nextGaussian() * 0.7 + 0.2, r.nextGaussian()).normalize();
            Vec3d p0 = c.add(d.multiply(0.3 + 1.6 * k)).add(0, -age * age * 0.004, 0);
            Vec3d p1 = p0.add(d.multiply(0.35)).add(r.nextGaussian() * 0.1, -0.1, r.nextGaussian() * 0.1);
            Fx.strip(vc, mat, p0, p1, cam, 0.02, WEB, a, a * 0.5f);
        }
    }

    /** 그레네이드: 사방으로 뻗는 거미줄 + 방사형 바닥 그물 + 고리 */
    private static void burst(VertexConsumer vc, Matrix4f mat, Fx2 f, float age, Vec3d cam, MinecraftClient c) {
        Vec3d o = f.pts.get(0);
        double R = WebGrenadeRadius.R;
        double k = 1 - Math.pow(1 - Math.min(1, age / 6.0), 3);
        float a = MathHelper.clamp(1f - (age - 12f) / 12f, 0f, 1f);
        float br = brightness(c.world, o);
        float[] col = {WEB[0] * br, WEB[1] * br, WEB[2] * br};
        Random r = new Random(o.hashCode());
        int spokes = 22;
        Vec3d[] tips = new Vec3d[spokes];
        for (int i = 0; i < spokes; i++) {
            double th = Math.acos(1 - 2 * (i + 0.5) / spokes), ph = Math.PI * (1 + Math.sqrt(5)) * i;
            Vec3d d = new Vec3d(Math.sin(th) * Math.cos(ph), Math.cos(th) * 0.6, Math.sin(th) * Math.sin(ph));
            Vec3d tip = o.add(d.multiply(R * k * (0.8 + r.nextDouble() * 0.25)));
            tips[i] = tip;
            Fx.strip(vc, mat, o, tip, cam, 0.03, col, a, a * 0.7f);
        }
        // 이웃한 살을 잇는 가로줄 (그물)
        for (int i = 0; i < spokes; i++) {
            Vec3d t0 = tips[i], t1 = tips[(i + 3) % spokes];
            for (double s : new double[]{0.45, 0.8}) {
                Vec3d p0 = o.add(t0.subtract(o).multiply(s)), p1 = o.add(t1.subtract(o).multiply(s));
                Fx.strip(vc, mat, p0, p1, cam, 0.016, col, a * 0.8f, a * 0.8f);
            }
        }
        Vec3d up = new Vec3d(0, 1, 0);
        for (double s : new double[]{0.35, 0.65, 1.0}) {
            Fx.softRing(vc, mat, o.add(0, -0.25, 0), up, R * k * s, 0.04, col, 0.7f * a, 40, 0);
        }
        Fx.glowBall(vc, mat, o, cam, 0.5 + 0.6 * k, col, 0.5f * a);
    }

    private static void splat(VertexConsumer vc, Matrix4f mat, Fx2 f, float age, Vec3d cam, MinecraftClient c) {
        Vec3d o = f.pts.get(0);
        Vec3d n = f.pts.size() > 1 ? f.pts.get(1) : new Vec3d(0, 1, 0);
        if (n.lengthSquared() < 1.0E-4) n = new Vec3d(0, 1, 0);
        float a = MathHelper.clamp(1f - (age - 14f) / 10f, 0f, 1f);
        float br = brightness(c.world, o);
        float[] col = {WEB[0] * br, WEB[1] * br, WEB[2] * br};
        Vec3d at = o.add(n.multiply(0.02));
        Vec3d[] b = Fx.basis(n);
        Random r = new Random(o.hashCode());
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI * 2 * i / 8 + r.nextDouble() * 0.4;
            Vec3d d = b[0].multiply(Math.cos(ang)).add(b[1].multiply(Math.sin(ang)));
            Fx.strip(vc, mat, at, at.add(d.multiply(0.35 + r.nextDouble() * 0.3)), cam, 0.02, col, 0.9f * a, 0.1f * a);
        }
        Fx.softRing(vc, mat, at, n, 0.2, 0.03, col, 0.8f * a, 16, 0);
    }

    /** 그레네이드 반경 (서버 값과 같게) */
    private static final class WebGrenadeRadius {
        static final double R = net.grapple.entity.CombatWebProjectileEntity.GRENADE_RADIUS;
    }
}
