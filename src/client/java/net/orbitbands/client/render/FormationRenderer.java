package net.orbitbands.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.BandsConfig;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 몸 밖에 떠 있는 고리 진형 (모든 플레이어, 월드 좌표로 그림).
 *  - 공중 부유: 등 뒤 세로 원 위의 고리들이 제자리에서 돌며 위아래로 흔들린다
 *  - 회전 방어: 몸 앞 원판 위에서 고리들이 빠르게 공전 + 칼날처럼 기울어 회전, 가산 소용돌이 막
 *  - 일제 사격 충전: 시선 앞 큰 원으로 펼쳐지며 점점 빨리 돌고, 고리→중심으로 에너지 선이 모인다
 *  - 푸른빛 번개 돔: 몸을 덮는 반구 막 (가장자리가 밝은 프레넬) + 표면을 기어다니는 번개 + 적도를 도는 고리
 *  - 뇌격 강하: 도약 중엔 머리 위에 고리가 겹쳐 쌓이고, 내리꽂을 땐 발밑에 송곳처럼 모인다
 *  - 손목 고리 빛 꼬리 (Trails)
 * 위치 공식은 서버 BandsLogic.haloSlot / fireVolley 와 같게 둔다 (돌아오는 고리가 제자리로 들어가 보이게).
 */
public final class FormationRenderer {
    private FormationRenderer() {}

    public static boolean isCharging(AbstractClientPlayerEntity p, ItemStack stack) {
        long start = OrbitBandsItem.getChargeStart(stack);
        if (start == 0L || p.getWorld() == null) return false;
        long t = p.getWorld().getTime() - start;
        return t >= 0 && t <= BandsConfig.VOLLEY_CHARGE_TICKS + 2;
    }

    public static void render(WorldRenderContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || ctx.matrixStack() == null) return;
        float td = ctx.tickDelta();
        Vec3d cam = ctx.camera().getPos();
        MatrixStack matrices = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = client.getBufferBuilders().getEntityVertexConsumers();
        float time = client.world.getTime() + td;

        for (AbstractClientPlayerEntity p : client.world.getPlayers()) {
            if (p.isInvisible() || p.isSpectator()) continue;
            ItemStack stack = OrbitBandsItem.held(p);
            if (stack.isEmpty()) continue;
            if (p.squaredDistanceTo(cam) > 96 * 96) continue;
            int tint = OrbitBandsItem.getTint(stack);
            int avail = OrbitBandsItem.available(stack);

            Vec3d pos = p.getLerpedPos(td);
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(pos.add(0, p.getStandingEyeHeight(), 0)));
            boolean firstPersonSelf = p == client.player && client.options.getPerspective().isFirstPerson();

            int slam = OrbitBandsItem.getSlam(stack);
            boolean worn = OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_WORN;
            if (!firstPersonSelf) Trails.render(matrices, imm, cam, p, td, time, tint, worn);
            if (slam != OrbitBandsItem.SLAM_NONE) {
                slam(matrices, imm, cam, p, pos, td, time, slam, light, firstPersonSelf);
            } else if (avail > 0 && isCharging(p, stack)) {
                charge(matrices, imm, cam, p, pos, td, time, tint, avail, light, stack);
            } else if (OrbitBandsItem.isGuarding(p)) {
                if (tint == OrbitBandsItem.TINT_AZURE) dome(matrices, imm, cam, p, pos, td, time, avail, light);
                else guard(matrices, imm, cam, p, pos, td, time, tint, avail, light);
            } else if (avail > 0 && OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_ORBIT && !firstPersonSelf) {
                halo(matrices, imm, cam, p, pos, td, time, tint, avail, light);
            }
        }
        imm.draw();
    }

    // ───────────────────────── 진형 ─────────────────────────

    private static void halo(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                             Vec3d pos, float td, float time, int tint, int avail, int light) {
        float bodyYaw = MathHelper.lerpAngleDegrees(td, p.prevBodyYaw, p.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(bodyYaw), 0, MathHelper.cos(bodyYaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        double h = p.getHeight() * (p.isInSneakingPose() ? 0.62 : 0.72);
        Vec3d center = pos.add(0, h, 0).subtract(fwd.multiply(0.55));
        float[] rgb = Targets.core(tint);

        boolean ember = tint != OrbitBandsItem.TINT_AZURE;
        for (int i = 0; i < avail; i++) {
            double a = i * (Math.PI * 2 / BandsConfig.RING_COUNT);
            double bob = Math.sin(time * 0.08 + i * 0.7) * 0.04;
            Vec3d c = center.add(right.multiply(Math.cos(a) * 0.75)).add(0, Math.sin(a) * 0.75 + bob, 0);
            if (ember) {
                // 금빛: 고리들이 물에 뜬 듯 제각각 느리게 흘러다닌다 (영상에서 몸 주위를 떠도는 고리)
                c = c.add(right.multiply(Math.sin(time * 0.05 + i * 1.7) * 0.14))
                        .add(0, Math.cos(time * 0.043 + i * 1.3) * 0.12, 0)
                        .add(fwd.multiply(Math.sin(time * 0.037 + i * 2.1) * 0.12));
            }
            // 고리는 바깥(원의 바깥쪽)을 살짝 향하게 기울이고, 제자리에서 천천히 돈다
            Vec3d radial = right.multiply(Math.cos(a)).add(0, Math.sin(a), 0);
            Vec3d axis = fwd.multiply(-0.85).add(radial.multiply(0.5)).normalize();
            drawRing(m, imm, cam, c, axis, time * 2.2f + i * 31f, 0.16f, rgb, 0.85f, light, 32);
        }
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        Fx.softRing(vc, mat, center, fwd, 0.75, 0.05, Targets.edge(tint), 0.22f, 48, time * 0.02);
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }

    private static void guard(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                              Vec3d pos, float td, float time, int tint, int avail, int light) {
        float yaw = p.getYaw(td), pitch = p.getPitch(td);
        Vec3d look = Vec3d.fromPolar(MathHelper.clamp(pitch, -60f, 60f), yaw);
        Vec3d center = pos.add(0, p.getHeight() * 0.62, 0).add(look.multiply(0.85));
        Vec3d[] b = Fx.basis(look);
        float[] rgb = Targets.core(tint);
        double spin = time * 0.45;
        double r = 0.44;
        for (int i = 0; i < avail; i++) {
            double a = spin + i * Math.PI * 2 / avail;
            Vec3d dir = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a)));
            Vec3d tangent = b[0].multiply(-Math.sin(a)).add(b[1].multiply(Math.cos(a)));
            Vec3d c = center.add(dir.multiply(r));
            // 진행 방향(접선)으로 기울인 칼날 같은 고리
            Vec3d axis = look.multiply(0.45).add(tangent.multiply(0.9)).normalize();
            drawRing(m, imm, cam, c, axis, time * 9f + i * 20f, 0.17f, rgb, 1.0f, light, 32);
        }
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        float[] edge = Targets.edge(tint);
        // 회전 막: 안쪽 은은한 원판 + 바깥 테두리 + 소용돌이 살
        Fx.annulus(vc, mat, center, look, 0.62, 0.62, rgb, 0.18f, 0.05f, 40, 0);
        Fx.softRing(vc, mat, center, look, 0.62, 0.06, edge, 0.55f, 48, spin);
        for (int k = 0; k < 6; k++) {
            double a0 = spin * 1.6 + k * Math.PI / 3;
            Vec3d p0 = center.add(b[0].multiply(Math.cos(a0) * 0.12)).add(b[1].multiply(Math.sin(a0) * 0.12));
            Vec3d p1 = center.add(b[0].multiply(Math.cos(a0 + 0.9) * 0.6)).add(b[1].multiply(Math.sin(a0 + 0.9) * 0.6));
            Fx.strip(vc, mat, p0, p1, cam, 0.035, edge, 0.35f, 0f);
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }

    private static void charge(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                               Vec3d pos, float td, float time, int tint, int avail, int light, ItemStack stack) {
        long start = OrbitBandsItem.getChargeStart(stack);
        float prog = MathHelper.clamp((p.getWorld().getTime() + td - start) / BandsConfig.VOLLEY_CHARGE_TICKS, 0f, 1f);
        float ease = 1f - (1f - prog) * (1f - prog);
        float yaw = p.getYaw(td), pitch = p.getPitch(td);
        Vec3d look = Vec3d.fromPolar(pitch, yaw);
        Vec3d eye = pos.add(0, p.getStandingEyeHeight(), 0);
        Vec3d center = eye.add(look.multiply(1.4));
        Vec3d up = Math.abs(look.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d right = look.crossProduct(up).normalize();
        Vec3d up2 = right.crossProduct(look).normalize();
        float[] rgb = Targets.core(tint);
        float[] edge = Targets.edge(tint);
        double radius = BandsConfig.VOLLEY_FORMATION_RADIUS * (0.35 + 0.65 * ease);
        double spin = prog * prog * 6.0;   // 점점 빨라짐

        Vec3d[] at = new Vec3d[avail];
        for (int i = 0; i < avail; i++) {
            double a = Math.PI * 2 * i / BandsConfig.RING_COUNT + spin * 0.15;
            at[i] = center.add(right.multiply(Math.cos(a) * radius)).add(up2.multiply(Math.sin(a) * radius));
            drawRing(m, imm, cam, at[i], look, time * (6f + 30f * prog) + i * 36f, 0.2f, rgb, 0.7f + 0.6f * prog, light, 36);
        }
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        for (Vec3d a : at) Fx.strip(vc, mat, a, center, cam, 0.03 + 0.04 * prog, edge, 0.5f * prog, 0.8f * prog);
        Fx.softRing(vc, mat, center, look, radius, 0.08, rgb, 0.35f + 0.4f * prog, 64, -spin);
        Fx.glowBall(vc, mat, center, cam, 0.15 + 0.35 * prog, edge, 0.6f * prog);
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }

    private static void dome(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                             Vec3d pos, float td, float time, int avail, int light) {
        int tint = OrbitBandsItem.TINT_AZURE;
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        float used = p.getItemUseTime() + td;
        float g = MathHelper.clamp(used / BandsConfig.DOME_GROW_TICKS, 0f, 1f);
        // 살짝 넘쳤다가 자리 잡는 (ease-out-back) 펼쳐짐
        float c1 = 1.70158f, c3 = c1 + 1f;
        float grow = 1f + c3 * (float) Math.pow(g - 1f, 3) + c1 * (float) Math.pow(g - 1f, 2);
        double R = BandsConfig.DOME_RADIUS * Math.max(0.05f, grow);
        Vec3d c = pos;

        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();

        // 반구 막: 정면은 거의 투명, 가장자리(비스듬히 보이는 곳)는 밝게 + 위로 흐르는 띠
        int lat = 9, lon = 40;
        double spin = time * 0.01;
        for (int i = 0; i < lat; i++) {
            double t0 = Math.PI * 0.5 * i / lat, t1 = Math.PI * 0.5 * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double p0 = spin + Math.PI * 2 * j / lon, p1 = spin + Math.PI * 2 * (j + 1) / lon;
                Vec3d n00 = sph(t0, p0), n01 = sph(t0, p1), n11 = sph(t1, p1), n10 = sph(t1, p0);
                shell(vc, mat, c, n00, R, cam, core, time, t0, g);
                shell(vc, mat, c, n10, R, cam, core, time, t1, g);
                shell(vc, mat, c, n11, R, cam, core, time, t1, g);
                shell(vc, mat, c, n01, R, cam, core, time, t0, g);
            }
        }
        // 땅에 닿는 테두리
        Fx.softRing(vc, mat, c.add(0, 0.04, 0), new Vec3d(0, 1, 0), R, 0.16, edge, 0.75f * g, 64, 0);
        Fx.annulus(vc, mat, c.add(0, 0.03, 0), new Vec3d(0, 1, 0), R, R, core, 0.0f, 0.12f * g, 48, 0);
        // 표면을 기어다니는 번개 (2틱마다 모양이 바뀜)
        long seed = (long) (time / 2) * 131L + p.getId();
        java.util.Random r = new java.util.Random(seed);
        for (int k = 0; k < 7; k++) {
            double th = r.nextDouble() * 1.25, ph = r.nextDouble() * Math.PI * 2;
            double th2 = MathHelper.clamp(th + (r.nextDouble() - 0.5) * 0.9, 0.02, 1.5), ph2 = ph + (r.nextDouble() - 0.5) * 1.4;
            Vec3d prev = c.add(sph(th, ph).multiply(R * 1.005));
            int segs = 6;
            for (int q = 1; q <= segs; q++) {
                double f = q / (double) segs;
                double tq = MathHelper.lerp(f, th, th2) + (q < segs ? (r.nextDouble() - 0.5) * 0.12 : 0);
                double pq = MathHelper.lerp(f, ph, ph2) + (q < segs ? (r.nextDouble() - 0.5) * 0.12 : 0);
                Vec3d cur = c.add(sph(tq, pq).multiply(R * 1.005));
                Fx.strip(vc, mat, prev, cur, cam, 0.11, edge, 0.3f * g, 0.3f * g);
                Fx.strip(vc, mat, prev, cur, cam, 0.03, Fx.WHITE_HOT, 0.9f * g, 0.9f * g);
                prev = cur;
            }
        }
        // 손에서 막으로 뻗는 번개 두 줄기
        Vec3d rh = BandsLogic.handPosition(p, false).add(p.getLerpedPos(td).subtract(p.getPos()));
        Vec3d lh = BandsLogic.handPosition(p, true).add(p.getLerpedPos(td).subtract(p.getPos()));
        for (int k = 0; k < 2; k++) {
            Vec3d h = k == 0 ? rh : lh;
            Vec3d out = h.subtract(c.add(0, 0.3, 0)).normalize();
            Fx.lightning(vc, mat, h, c.add(out.multiply(R)), cam, 0.35, 0.03, Fx.WHITE_HOT, edge, 0.8f * g, seed * 7 + k, 6);
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);

        // 막 안쪽 둘레를 빠르게 도는 고리들
        float[] rgb = core;
        for (int i = 0; i < avail; i++) {
            double a = time * 0.22 + i * Math.PI * 2 / Math.max(1, avail);
            double h = 0.5 + 0.9 * (0.5 + 0.5 * Math.sin(time * 0.07 + i * 1.9));
            double rr = Math.sqrt(Math.max(0.1, R * R - h * h)) * 0.86;
            Vec3d at = c.add(Math.cos(a) * rr, h, Math.sin(a) * rr);
            Vec3d tangent = new Vec3d(-Math.sin(a), 0, Math.cos(a));
            drawRing(m, imm, cam, at, tangent.add(0, 0.25, 0).normalize(), time * 14f + i * 30f, 0.2f, rgb, 1.1f,
                    net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE, 32);
        }
    }

    private static Vec3d sph(double theta, double phi) {
        double cosT = Math.cos(theta);
        return new Vec3d(cosT * Math.cos(phi), Math.sin(theta), cosT * Math.sin(phi));
    }

    private static void shell(VertexConsumer vc, Matrix4f mat, Vec3d c, Vec3d n, double R, Vec3d cam, float[] rgb,
                              float time, double theta, float g) {
        Vec3d at = c.add(n.multiply(R));
        Vec3d view = at.subtract(cam);
        double len = view.length();
        double facing = len < 1.0E-4 ? 1.0 : Math.abs(n.dotProduct(view.multiply(1.0 / len)));
        double rim = Math.pow(1.0 - facing, 2.5);
        double band = Math.pow(Math.max(0.0, Math.sin(theta * 7.0 - time * 0.25)), 10.0);
        float a = (float) ((0.035 + 0.5 * rim + 0.12 * band) * g);
        Fx.v(vc, mat, at, rgb, a);
    }

    private static void slam(MatrixStack m, VertexConsumerProvider.Immediate imm, Vec3d cam, AbstractClientPlayerEntity p,
                             Vec3d pos, float td, float time, int phase, int light, boolean firstPersonSelf) {
        int tint = OrbitBandsItem.TINT_AZURE;
        float[] core = Targets.core(tint), edge = Targets.edge(tint);
        int lightMax = net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE;
        Vec3d up = new Vec3d(0, 1, 0);
        Vec3d[] at = new Vec3d[6];
        if (phase == OrbitBandsItem.SLAM_LEAP) {
            // 들어 올린 두 주먹 위로 고리가 겹겹이 쌓인다
            Vec3d top = pos.add(0, p.getHeight() + 0.35, 0);
            for (int i = 0; i < at.length; i++) {
                at[i] = top.add(0, i * 0.22, 0);
                if (!firstPersonSelf || i > 1) {
                    drawRing(m, imm, cam, at[i], up, time * 30f + i * 40f, 0.3f - i * 0.025f, core, 1.3f, lightMax, 32);
                }
            }
        } else {
            // 발밑에 송곳처럼 모여 땅을 향한다
            for (int i = 0; i < at.length; i++) {
                at[i] = pos.add(0, -0.1 - i * 0.28, 0);
                drawRing(m, imm, cam, at[i], up, time * 45f + i * 40f, 0.55f - i * 0.08f, core, 1.4f, lightMax, 32);
            }
        }
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        m.push();
        m.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        long seed = (long) (time / 2) * 211L + p.getId();
        for (int i = 0; i < at.length - 1; i++) {
            Fx.lightning(vc, mat, at[i], at[i + 1], cam, 0.25, 0.03, Fx.WHITE_HOT, edge, 0.9f, seed + i, 3);
        }
        Vec3d tipEnd = at[at.length - 1];
        Fx.glowBall(vc, mat, tipEnd, cam, phase == OrbitBandsItem.SLAM_DIVE ? 0.9 : 0.6, edge, 0.7f);
        if (phase == OrbitBandsItem.SLAM_DIVE) {
            // 몸을 감싸고 위로 길게 남는 번개 꼬리
            Vec3d body = pos.add(0, p.getHeight() * 0.5, 0);
            for (int k = 0; k < 3; k++) {
                Fx.lightning(vc, mat, body.add((k - 1) * 0.3, 0, 0), body.add((k - 1) * 0.4, 3.5, (k - 1) * 0.2), cam, 0.3, 0.035,
                        Fx.WHITE_HOT, edge, 0.6f, seed * 3 + k, 6);
            }
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }

    /** 월드 좌표 c 에 축 axis 방향으로 고리 하나. */
    public static void drawRing(MatrixStack m, VertexConsumerProvider vcp, Vec3d cam, Vec3d c, Vec3d axis, float spinDeg,
                                float radius, float[] rgb, float glow, int light, int seg) {
        m.push();
        m.translate(c.x - cam.x, c.y - cam.y, c.z - cam.z);
        m.multiply(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f((float) axis.x, (float) axis.y, (float) axis.z)));
        m.multiply(new Quaternionf().rotationZ(spinDeg * MathHelper.RADIANS_PER_DEGREE));
        m.scale(radius, radius, radius);
        RingMesh.render(m, vcp, light, rgb, glow, seg);
        m.pop();
    }
}
