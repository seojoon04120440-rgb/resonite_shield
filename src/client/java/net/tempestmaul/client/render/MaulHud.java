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
    }
}
