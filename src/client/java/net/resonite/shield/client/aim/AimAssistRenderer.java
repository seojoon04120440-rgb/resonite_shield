package net.resonite.shield.client.aim;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.resonite.shield.client.render.ModRenderLayers;
import net.resonite.shield.logic.ShieldTrajectory;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 조준 보조 그리기.
 *  - 청록 점선: 지금 던지면 날아갈 경로, 흰 마름모: 벽에 튕기는 곳
 *  - 보라 고리 + 숫자: 맞힐 적과 순서
 *  - 금색 표적(벽 너머로도 보임): 가장 많이 맞히는 조준 지점. 십자선을 여기에 맞추고 좌클릭
 *  - 화면 가운데 아래: 예상 적중 수
 */
public final class AimAssistRenderer {
    private AimAssistRenderer() {}

    private static final float[] CYAN = {0.35f, 0.85f, 1.0f};
    private static final float[] WHITE = {0.9f, 0.97f, 1.0f};
    private static final float[] VIOLET = {0.75f, 0.42f, 1.0f};
    private static final float[] GOLD = {1.0f, 0.78f, 0.25f};
    private static final float[] GREEN = {0.4f, 1.0f, 0.55f};

    public static void renderWorld(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ShieldTrajectory.Result current = AimAssist.current;
        if (current == null || !AimAssist.isActive(client.player) || context.matrixStack() == null) return;

        Vec3d cam = context.camera().getPos();
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider.Immediate immediate = client.getBufferBuilders().getEntityVertexConsumers();
        float time = (client.world == null ? 0 : client.world.getTime()) + context.tickDelta();

        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = matrices.peek().getPositionMatrix();

        // 현재 경로 (점선) + 튕김 지점
        VertexConsumer ribbon = immediate.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        float[] pathColor = AimAssist.currentIsBest ? GREEN : CYAN;
        dashedPath(ribbon, mat, current.path(), cam, 0.045, pathColor, 0.8f, time);
        for (Vec3d b : current.bounces()) {
            diamond(ribbon, mat, b, cam, 0.16, WHITE, 0.9f);
        }

        // 최적 경로 (현재보다 많이 맞힐 때만, 흐릿하게)
        ShieldTrajectory.Result best = AimAssist.best;
        boolean showBest = best != null && !AimAssist.currentIsBest && best.hitCount() > current.hitCount();
        if (showBest) {
            dashedPath(ribbon, mat, best.path(), cam, 0.03, GOLD, 0.35f, time);
        }
        immediate.draw(ModRenderLayers.ENERGY_RIBBON);

        // 적 표시 + 최적 조준점 (벽 너머로도 보임)
        VertexConsumer xray = immediate.getBuffer(ModRenderLayers.ENERGY_RIBBON_XRAY);
        List<LivingEntity> hits = current.hits();
        for (LivingEntity e : hits) {
            Vec3d feet = e.getLerpedPos(context.tickDelta());
            ring(xray, mat, feet.add(0, 0.05, 0), Math.max(0.45, e.getWidth() * 0.8), 0.07, VIOLET, 0.85f, true);
        }
        if (showBest && AimAssist.bestAimPoint != null) {
            Vec3d p = AimAssist.bestAimPoint;
            float pulse = 0.75f + 0.25f * MathHelper.sin(time * 0.35f);
            double size = 0.35 + 0.012 * p.distanceTo(cam); // 멀어도 보이게
            billboardRing(xray, mat, p, cam, size * pulse, size * 0.18, GOLD, 0.95f);
            billboardCross(xray, mat, p, cam, size * 1.5, size * 0.09, GOLD, 0.9f);
            for (LivingEntity e : best.hits()) {
                if (hits.contains(e)) continue;
                ring(xray, mat, e.getLerpedPos(context.tickDelta()).add(0, 0.05, 0), Math.max(0.45, e.getWidth() * 0.8), 0.05, GOLD, 0.6f, true);
            }
        }
        immediate.draw(ModRenderLayers.ENERGY_RIBBON_XRAY);
        matrices.pop();

        // 순서 숫자 (적 머리 위)
        TextRenderer font = client.textRenderer;
        for (int i = 0; i < hits.size(); i++) {
            LivingEntity e = hits.get(i);
            Vec3d top = e.getLerpedPos(context.tickDelta()).add(0, e.getHeight() + 0.45, 0);
            label(matrices, immediate, font, context, top, String.valueOf(i + 1), 0xFFC08CFF, 1.0f);
        }
        if (showBest && AimAssist.bestAimPoint != null) {
            Vec3d p = AimAssist.bestAimPoint;
            double lift = 0.35 + 0.035 * p.distanceTo(context.camera().getPos()); // 표적 고리 바깥 위쪽
            label(matrices, immediate, font, context, p.add(0, lift, 0),
                    Text.translatable("hud.resonite_shield.aim_here", best.hitCount()).getString(), 0xFFFFC840, 0.7f);
        }
        immediate.draw();
    }

    public static void renderHud(DrawContext draw, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ShieldTrajectory.Result current = AimAssist.current;
        if (current == null || !AimAssist.isActive(client.player) || client.options.hudHidden) return;

        // 1.1.2: 십자선 바로 밑은 시야를 가려서 핫바 오른쪽 옆으로 옮겼다
        int x = draw.getScaledWindowWidth() / 2 + 98;
        int y = draw.getScaledWindowHeight() - 15;
        TextRenderer font = client.textRenderer;
        Text line;
        int color;
        ShieldTrajectory.Result best = AimAssist.best;
        if (AimAssist.currentIsBest) {
            line = Text.translatable("hud.resonite_shield.best", current.hitCount());
            color = 0x66FF8C;
        } else if (best != null && best.hitCount() > current.hitCount()) {
            line = Text.translatable("hud.resonite_shield.better", current.hitCount(), best.hitCount());
            color = 0xFFC840;
        } else {
            line = Text.translatable("hud.resonite_shield.hits", current.hitCount());
            color = 0x7FDFFF;
        }
        if (x + font.getWidth(line) > draw.getScaledWindowWidth() - 2) {
            // 창이 좁으면 핫바 위 오른쪽으로
            x = draw.getScaledWindowWidth() - font.getWidth(line) - 4;
            y = draw.getScaledWindowHeight() - 52;
        }
        draw.drawTextWithShadow(font, line, x, y, color);
    }

    // ───────────────────────── 도형 ─────────────────────────

    /**
     * 점선 경로. 1.1.3: 예전 방식(남은 거리만큼 t 를 더하기)은 부동소수점 오차로 t 가 더 이상 늘지 않는 경우가 있어
     * 렌더 스레드가 무한 루프에 빠져 게임이 멈췄다. 이제는 점선 칸 번호(k)를 정수로 세서 반드시 끝난다.
     */
    private static void dashedPath(VertexConsumer vc, Matrix4f mat, List<Vec3d> path, Vec3d cam, double halfWidth,
                                   float[] rgb, float alpha, float time) {
        final double dash = 0.55, period = 0.85;
        double offset = (time * 0.08) % period;
        double start = 0;
        for (int i = 0; i < path.size() - 1; i++) {
            Vec3d a = path.get(i), b = path.get(i + 1);
            double len = a.distanceTo(b);
            if (!(len > 1.0E-4) || len > 1000) continue;
            Vec3d dir = b.subtract(a).multiply(1.0 / len);
            double end = start + len;
            float fade = alpha * (float) Math.max(0.25, 1.0 - (i / (double) path.size()) * 0.6);
            long k = (long) Math.floor((start + offset) / period);
            for (int guard = 0; guard < 4096; guard++, k++) {
                double ds = k * period - offset;   // 이 점선 칸의 시작 (경로 누적 거리)
                if (ds >= end) break;
                double s0 = Math.max(ds, start), s1 = Math.min(ds + dash, end);
                if (s1 > s0) {
                    strip(vc, mat, a.add(dir.multiply(s0 - start)), a.add(dir.multiply(s1 - start)), cam, halfWidth, rgb, fade);
                }
            }
            start = end;
        }
    }

    /** 카메라를 향하는 얇은 띠 (가운데 밝고 가장자리 0). */
    private static void strip(VertexConsumer vc, Matrix4f mat, Vec3d a, Vec3d b, Vec3d cam, double hw, float[] rgb, float alpha) {
        Vec3d dir = b.subtract(a);
        Vec3d side = dir.crossProduct(a.add(b).multiply(0.5).subtract(cam));
        if (side.lengthSquared() < 1.0E-10) return;
        side = side.normalize().multiply(hw);
        v(vc, mat, a.subtract(side), rgb, 0); v(vc, mat, a, rgb, alpha); v(vc, mat, b, rgb, alpha); v(vc, mat, b.subtract(side), rgb, 0);
        v(vc, mat, a, rgb, alpha); v(vc, mat, a.add(side), rgb, 0); v(vc, mat, b.add(side), rgb, 0); v(vc, mat, b, rgb, alpha);
    }

    private static void diamond(VertexConsumer vc, Matrix4f mat, Vec3d c, Vec3d cam, double r, float[] rgb, float alpha) {
        Vec3d[] axes = billboardAxes(c, cam);
        Vec3d right = axes[0].multiply(r), up = axes[1].multiply(r);
        v(vc, mat, c.add(up), rgb, alpha); v(vc, mat, c.add(right), rgb, alpha * 0.4f);
        v(vc, mat, c.subtract(up), rgb, alpha); v(vc, mat, c.subtract(right), rgb, alpha * 0.4f);
    }

    /** 바닥에 눕힌 고리. */
    private static void ring(VertexConsumer vc, Matrix4f mat, Vec3d c, double r, double w, float[] rgb, float alpha, boolean soft) {
        int n = 40;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3d o0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), o1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
            Vec3d i0 = c.add(Math.cos(a0) * (r - w), 0, Math.sin(a0) * (r - w)), i1 = c.add(Math.cos(a1) * (r - w), 0, Math.sin(a1) * (r - w));
            float ai = soft ? alpha * 0.25f : alpha;
            v(vc, mat, i0, rgb, ai); v(vc, mat, o0, rgb, alpha); v(vc, mat, o1, rgb, alpha); v(vc, mat, i1, rgb, ai);
        }
    }

    /** 카메라를 향하는 고리 (조준 표적). */
    private static void billboardRing(VertexConsumer vc, Matrix4f mat, Vec3d c, Vec3d cam, double r, double w, float[] rgb, float alpha) {
        Vec3d[] axes = billboardAxes(c, cam);
        int n = 48;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3d d0 = axes[0].multiply(Math.cos(a0)).add(axes[1].multiply(Math.sin(a0)));
            Vec3d d1 = axes[0].multiply(Math.cos(a1)).add(axes[1].multiply(Math.sin(a1)));
            v(vc, mat, c.add(d0.multiply(r - w)), rgb, alpha * 0.3f);
            v(vc, mat, c.add(d0.multiply(r)), rgb, alpha);
            v(vc, mat, c.add(d1.multiply(r)), rgb, alpha);
            v(vc, mat, c.add(d1.multiply(r - w)), rgb, alpha * 0.3f);
        }
    }

    /** 표적 가운데 십자 (가운데는 비움). */
    private static void billboardCross(VertexConsumer vc, Matrix4f mat, Vec3d c, Vec3d cam, double len, double w, float[] rgb, float alpha) {
        Vec3d[] axes = billboardAxes(c, cam);
        for (Vec3d d : new Vec3d[]{axes[0], axes[1], axes[0].negate(), axes[1].negate()}) {
            Vec3d perp = d == axes[0] || d.equals(axes[0].negate()) ? axes[1] : axes[0];
            Vec3d a = c.add(d.multiply(len * 0.35)), b = c.add(d.multiply(len * 0.75));
            Vec3d s = perp.multiply(w);
            v(vc, mat, a.subtract(s), rgb, alpha); v(vc, mat, b.subtract(s), rgb, alpha * 0.5f);
            v(vc, mat, b.add(s), rgb, alpha * 0.5f); v(vc, mat, a.add(s), rgb, alpha);
        }
    }

    private static Vec3d[] billboardAxes(Vec3d c, Vec3d cam) {
        Vec3d view = c.subtract(cam).normalize();
        Vec3d up = Math.abs(view.y) > 0.98 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d right = view.crossProduct(up).normalize();
        Vec3d up2 = right.crossProduct(view).normalize();
        return new Vec3d[]{right, up2};
    }

    private static void v(VertexConsumer vc, Matrix4f mat, Vec3d p, float[] rgb, float a) {
        vc.vertex(mat, (float) p.x, (float) p.y, (float) p.z).color(rgb[0], rgb[1], rgb[2], a).next();
    }

    /** 이름표처럼 항상 카메라를 보는 글자 (벽 너머로도 보임). */
    private static void label(MatrixStack matrices, VertexConsumerProvider vcp, TextRenderer font, WorldRenderContext context,
                              Vec3d pos, String text, int argb, float size) {
        Vec3d cam = context.camera().getPos();
        double dist = pos.distanceTo(cam);
        float scale = (float) (0.025 * size * Math.max(1.0, dist / 8.0));
        matrices.push();
        matrices.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
        matrices.multiply(context.camera().getRotation());
        matrices.scale(-scale, -scale, scale);
        Matrix4f m = matrices.peek().getPositionMatrix();
        float x = -font.getWidth(text) / 2f;
        font.draw(text, x, 0, argb, false, m, vcp, TextRenderer.TextLayerType.SEE_THROUGH, 0x40000000,
                LightmapTextureManager.MAX_LIGHT_COORDINATE);
        matrices.pop();
    }
}
