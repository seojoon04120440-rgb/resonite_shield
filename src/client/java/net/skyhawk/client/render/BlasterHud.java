package net.skyhawk.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.skyhawk.client.SkyhawkFx;
import net.skyhawk.item.BlasterItem;

/** 블래스터를 들면 조준점 아래 작은 열 막대 (가득 차면 붉게 깜빡이며 과열). */
public final class BlasterHud {
    private BlasterHud() {}

    public static void render(DrawContext g, float td) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null || c.options.hudHidden || !BlasterItem.isBlaster(c.player.getMainHandStack())) return;
        float h = SkyhawkFx.heat(c.player.getId());
        if (h < 0.02f) return;
        int w = 30, x = g.getScaledWindowWidth() / 2 - w / 2, y = g.getScaledWindowHeight() / 2 + 10;
        g.fill(x - 1, y - 1, x + w + 1, y + 3, 0x90000000);
        int col = h > 0.85f ? ((c.world != null && (c.world.getTime() / 3) % 2 == 0) ? 0xFFFF3020 : 0xFFFFA040) : (h > 0.6f ? 0xFFFFB040 : 0xFFFFE6A0);
        g.fill(x, y, x + Math.round(w * Math.min(1f, h)), y + 2, col);
    }
}
