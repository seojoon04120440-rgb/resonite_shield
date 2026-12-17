package net.speedster.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.speedster.client.SpeedsterClientState;
import net.speedster.item.GogglesItem;

import java.util.Random;

/**
 * 화면 연출:
 *  - 블리츠 중: 은은한 은빛·푸른 틴트 + 가장자리 어둡게 (시간이 멈춘 느낌)
 *  - 고글 착용: 위아래 크롬 렌즈 테 + 가운데 콧등 그림자, 살짝 더 푸른 렌즈 빛
 *  - 고글 없이 빠르게 달리면: 가장자리 하얀 바람 번짐, 화면을 스치는 바람 줄기, 비·눈이면 더 세고 가끔 눈이 감긴 듯 깜빡
 *  - 각성: 은빛 섬광이 터졌다가 심장 박동에 맞춰 맥동
 */
public final class BlitzHud {
    private BlitzHud() {}

    public static void render(DrawContext ctx, float td) {
        MinecraftClient c = MinecraftClient.getInstance();
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null || c.options.hudHidden) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float t = c.world.getTime() + td;

        if (SpeedsterClientState.awakenTicks > 0) {
            float k = SpeedsterClientState.awakenTicks / 50f;
            float flash = k > 0.8f ? (k - 0.8f) / 0.2f : 0.25f * k * (0.5f + 0.5f * MathHelper.sin(t * 0.9f));
            ctx.fill(0, 0, w, h, argb(flash * 0.85f, 0.88f, 0.93f, 1f));
        }
        if (!SpeedsterClientState.localActive()) return;
        boolean goggles = GogglesItem.wearing(p);
        float since = c.world.getTime() - SpeedsterClientState.activatedAt + td;
        float in = MathHelper.clamp(since / 8f, 0f, 1f);
        // 틴트 + 비네트
        ctx.fill(0, 0, w, h, argb(0.16f * in, 0.55f, 0.66f, 0.82f));
        vignette(ctx, w, h, 0.45f * in, 0.05f, 0.08f, 0.14f, h / 4);
        if (goggles) {
            int band = h / 14;
            ctx.fillGradient(0, 0, w, band, argb(0.85f * in, 0.62f, 0.66f, 0.72f), argb(0f, 0.62f, 0.66f, 0.72f));
            ctx.fillGradient(0, h - band, w, h, argb(0f, 0.62f, 0.66f, 0.72f), argb(0.85f * in, 0.62f, 0.66f, 0.72f));
            int nb = w / 40;
            ctx.fillGradient(w / 2 - nb, 0, w / 2 + nb, h / 7, argb(0.6f * in, 0.2f, 0.22f, 0.26f), argb(0f, 0.2f, 0.22f, 0.26f));
            ctx.fill(0, 0, w, h, argb(0.06f * in, 0.3f, 0.5f, 1f));
            return;
        }
        double speed = Math.hypot(p.getVelocity().x, p.getVelocity().z);
        boolean weather = c.world.isRaining() && c.world.isSkyVisible(p.getBlockPos());
        float wind = (float) MathHelper.clamp((speed - 0.2) / 0.45, 0, 1) * (weather ? 1.6f : 1f);
        if (wind <= 0.01f) return;
        vignette(ctx, w, h, Math.min(0.75f, 0.5f * wind), 0.92f, 0.95f, 1f, h / 3);
        Random r = new Random((long) (t * 2));
        int n = (int) (14 * wind);
        for (int i = 0; i < n; i++) {
            boolean horizontal = r.nextBoolean();
            float a = 0.25f + 0.35f * r.nextFloat();
            if (horizontal) {
                int y = r.nextInt(h);
                int len = (int) (w * (0.08 + 0.12 * r.nextFloat()));
                boolean left = r.nextBoolean();
                int x0 = left ? 0 : w - len;
                ctx.fill(x0, y, x0 + len, y + 1, argb(a * wind, 1f, 1f, 1f));
            } else {
                int x = r.nextInt(w);
                int len = (int) (h * (0.06 + 0.1 * r.nextFloat()));
                boolean top = r.nextBoolean();
                int y0 = top ? 0 : h - len;
                ctx.fill(x, y0, x + 1, y0 + len, argb(a * wind, 1f, 1f, 1f));
            }
        }
        if (weather && ((long) t % 70) < 3) ctx.fill(0, 0, w, h, argb(0.45f, 0.05f, 0.05f, 0.08f));
    }

    private static void vignette(DrawContext ctx, int w, int h, float a, float r, float g, float b, int size) {
        if (a <= 0) return;
        ctx.fillGradient(0, 0, w, size, argb(a, r, g, b), argb(0, r, g, b));
        ctx.fillGradient(0, h - size, w, h, argb(0, r, g, b), argb(a, r, g, b));
        int steps = 12;
        for (int i = 0; i < steps; i++) {
            float k = a * (1f - i / (float) steps);
            int x = i * size / steps, x2 = (i + 1) * size / steps;
            ctx.fill(x, 0, x2, h, argb(k * 0.8f, r, g, b));
            ctx.fill(w - x2, 0, w - x, h, argb(k * 0.8f, r, g, b));
        }
    }

    private static int argb(float a, float r, float g, float b) {
        return ((int) (MathHelper.clamp(a, 0, 1) * 255) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }
}
