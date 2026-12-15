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
import net.orbitbands.logic.Targets;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 몸 밖에 떠 있는 고리 진형 (모든 플레이어, 월드 좌표로 그림).
 *  - 공중 부유: 등 뒤 세로 원 위의 고리들이 제자리에서 돌며 위아래로 흔들린다
 *  - 회전 방어: 몸 앞 원판 위에서 고리들이 빠르게 공전 + 칼날처럼 기울어 회전, 가산 소용돌이 막
 *  - 일제 사격 충전: 시선 앞 큰 원으로 펼쳐지며 점점 빨리 돌고, 고리→중심으로 에너지 선이 모인다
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
            if (avail <= 0) continue;

            Vec3d pos = p.getLerpedPos(td);
            int light = WorldRenderer.getLightmapCoordinates(client.world, BlockPos.ofFloored(pos.add(0, p.getStandingEyeHeight(), 0)));
            boolean firstPersonSelf = p == client.player && client.options.getPerspective().isFirstPerson();

            if (isCharging(p, stack)) {
                charge(matrices, imm, cam, p, pos, td, time, tint, avail, light, stack);
            } else if (OrbitBandsItem.isGuarding(p)) {
                guard(matrices, imm, cam, p, pos, td, time, tint, avail, light);
            } else if (OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_ORBIT && !firstPersonSelf) {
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

        for (int i = 0; i < avail; i++) {
            double a = i * (Math.PI * 2 / BandsConfig.RING_COUNT);
            double bob = Math.sin(time * 0.08 + i * 0.7) * 0.04;
            Vec3d c = center.add(right.multiply(Math.cos(a) * 0.75)).add(0, Math.sin(a) * 0.75 + bob, 0);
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
