package net.tempestmaul.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.logic.Worthy;

/**
 * 핫바 오른쪽 위: 폭풍추 상태 한 줄 + 벼락 재사용 막대. 화면 가운데는 비워 둔다.
 * (레조나이트 방패 표시는 핫바 오른쪽 바로 옆 한 줄이라 그 위 줄에 그린다)
 */
public final class MaulHud {
    private MaulHud() {}

    private static long thunderReadyAt;
    /** 이번 체공 중 비행한 틱 (클라이언트 추정, 서버와 같은 규칙). */
    private static int flyTicks;

    public static void tick() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return;
        ItemStack s = TempestMaulItem.held(c.player);
        if (!s.isEmpty() && TempestMaulItem.isFlying(s)) flyTicks++;
        else if (c.player.isOnGround() || c.player.isTouchingWater() || c.player.isClimbing()) flyTicks = 0;
    }

    public static void onThunder() {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world != null) thunderReadyAt = c.world.getTime() + MaulConfig.THUNDER_COOLDOWN;
    }

    public static void render(DrawContext draw, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.world == null) return;
        ItemStack s = TempestMaulItem.held(client.player);
        if (s.isEmpty()) return;
        int x = draw.getScaledWindowWidth() / 2 + 98;
        int y = draw.getScaledWindowHeight() - 32;
        if (x + 90 > draw.getScaledWindowWidth()) {
            x = draw.getScaledWindowWidth() - 92;
            y = draw.getScaledWindowHeight() - 60;
        }
        String key;
        int color;
        if (!Worthy.canWield(client.player, s)) { key = "hud.tempest_maul.unworthy"; color = 0xFF5555; }
        else if (TempestMaulItem.isThrown(s)) { key = "hud.tempest_maul.thrown"; color = 0xFFDD55; }
        else if (TempestMaulItem.isFlying(s)) { key = "hud.tempest_maul.flying"; color = 0x88DDFF; }
        else { key = "hud.tempest_maul.ready"; color = 0x6CC8FF; }
        draw.drawTextWithShadow(client.textRenderer, Text.translatable(key), x, y, color);

        long now = client.world.getTime();
        int w = 60;
        draw.fill(x, y + 10, x + w, y + 11, 0x50FFFFFF);
        float f = now < thunderReadyAt ? 1f - (thunderReadyAt - now) / (float) MaulConfig.THUNDER_COOLDOWN : 1f;
        draw.fill(x, y + 10, x + (int) (w * f), y + 11, f >= 1f ? 0xFF8FE0FF : 0xFF4A7AA0);
        // 비행 게이지 (한 번 뜬 동안 쓸 수 있는 시간, 땅에 닿으면 다시 참)
        float fl = Math.max(0f, 1f - flyTicks / (float) MaulConfig.FLY_MAX_TICKS);
        draw.fill(x, y + 13, x + w, y + 15, 0x50FFFFFF);
        draw.fill(x, y + 13, x + (int) (w * fl), y + 15, fl > 0.25f ? 0xFFFFE14D : 0xFFFF6A4D);
    }
}
