package net.orbitbands.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.orbitbands.BandsConfig;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.Targets;

/**
 * 핫바 왼쪽 옆: 고리 10칸(남은 고리는 색, 날아간 고리는 회색) + 형태 글자 + 일제 사격 재사용 막대.
 * 화면 가운데는 비워 둔다 (방패 모드 조준 보조 때 받은 의견). 레조나이트 방패 표시는 핫바 오른쪽이라 겹치지 않는다.
 */
public final class BandsHud {
    private BandsHud() {}

    private static long volleyReadyAt, slamReadyAt;

    public static void onVolley() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world != null) volleyReadyAt = c.world.getTime() + BandsConfig.VOLLEY_COOLDOWN;
    }

    public static void onSlam() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        long now = c.world.getTime();
        // 도약(LEAP) 뒤에 내리꽂기(SLAM)가 이어 와도 재사용 시간은 처음 한 번만 잡는다
        if (now >= slamReadyAt - BandsConfig.SLAM_COOLDOWN + 40 || now >= slamReadyAt) slamReadyAt = now + BandsConfig.SLAM_COOLDOWN;
    }

    public static void render(DrawContext draw, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.world == null) return;
        ItemStack stack = OrbitBandsItem.held(client.player);
        if (stack.isEmpty()) return;

        int tint = OrbitBandsItem.getTint(stack);
        float[] c = Targets.core(tint);
        int color = 0xFF000000 | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
        int avail = OrbitBandsItem.available(stack);

        int cell = 7;
        int width = BandsConfig.RING_COUNT * cell;
        int x0 = draw.getScaledWindowWidth() / 2 - 91 - 6 - width;
        int y0 = draw.getScaledWindowHeight() - 14;
        if (x0 < 2) { x0 = 2; y0 = draw.getScaledWindowHeight() - 60; }

        for (int i = 0; i < BandsConfig.RING_COUNT; i++) {
            int x = x0 + i * cell;
            boolean on = i < avail;
            int ring = on ? color : 0xFF4A4A4A;
            // 작은 고리 모양 (5x5 테두리)
            draw.fill(x, y0, x + 5, y0 + 1, ring);
            draw.fill(x, y0 + 4, x + 5, y0 + 5, ring);
            draw.fill(x, y0 + 1, x + 1, y0 + 4, ring);
            draw.fill(x + 4, y0 + 1, x + 5, y0 + 4, ring);
            if (on) draw.fill(x + 2, y0 + 2, x + 3, y0 + 3, 0x80FFFFFF);
        }
        boolean azure = OrbitBandsItem.isAzure(stack);
        Text label = Text.translatable(OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_ORBIT
                ? "hud.orbit_bands.orbit" : "hud.orbit_bands.worn")
                .append(" · ").append(Text.translatable(azure ? "hud.orbit_bands.azure" : "hud.orbit_bands.ember"));
        draw.drawTextWithShadow(client.textRenderer, label, x0, y0 - 11, color & 0xFFFFFF);

        long now = client.world.getTime();
        long readyAt = azure ? slamReadyAt : volleyReadyAt;
        int cooldown = azure ? BandsConfig.SLAM_COOLDOWN : BandsConfig.VOLLEY_COOLDOWN;
        if (now < readyAt) {
            float f = (readyAt - now) / (float) cooldown;
            draw.fill(x0, y0 + 7, x0 + width - 2, y0 + 8, 0x60FFFFFF);
            draw.fill(x0, y0 + 7, x0 + (int) ((width - 2) * (1 - f)), y0 + 8, color);
        }
    }
}
