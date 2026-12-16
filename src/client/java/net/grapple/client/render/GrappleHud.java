package net.grapple.client.render;

import net.grapple.GrappleConfig;
import net.grapple.client.GrappleClientState;
import net.grapple.client.SwingController;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.logic.GrappleAim;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

/**
 * 조준점 옆 표시: 흰 모서리 = 스윙 가능, 하늘색 = 공중 보조 앵커, 금색 = 지면 슬링샷, 붉은 X = 걸 곳 없음(허공).
 * 슬링샷 충전 막대, 파쿠르 콤보 글자.
 */
public final class GrappleHud {
    private GrappleHud() {}

    public static void render(DrawContext ctx, float td) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null || c.world == null || c.options.hudHidden || c.currentScreen != null) return;
        if (!GrappleCuffsItem.isCuffs(c.player.getMainHandStack())) return;
        int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
        // 전투 웹 모드 (핫바 오른쪽): 색 아이콘 + 이름 + 쿨다운 막대
        {
            net.grapple.combat.CombatWebMode mode = GrappleCuffsItem.getMode(c.player.getMainHandStack());
            int x = cx + 96, y = ctx.getScaledWindowHeight() - 20;
            int col = 0xFF000000 | mode.rgb;
            ctx.fill(x - 1, y - 1, x + 11, y + 11, 0xAA000000);
            ctx.fill(x, y, x + 10, y + 10, col);
            ctx.fill(x + 3, y + 3, x + 7, y + 7, 0xFFFFFFFF);
            ctx.drawTextWithShadow(c.textRenderer, mode.displayName(), x + 14, y + 1, 0xFFFFFF);
            float cd = c.player.getItemCooldownManager().getCooldownProgress(c.player.getMainHandStack().getItem(), td);
            if (cd > 0) ctx.fill(x, y + 11, x + (int) (10 * (1 - cd)), y + 12, col);
        }
        GrappleLineEntity line = GrappleClientState.mainLine(c.player.getId());
        boolean attached = line != null && line.isAttached();
        if (!attached) {
            GrappleAim.Anchor a = SwingController.preview;
            if (a == null) {
                int col = 0x99FF5A5A;
                for (int i = -2; i <= 2; i++) {
                    ctx.fill(cx + 7 + i, cy + 7 + i, cx + 8 + i, cy + 8 + i, col);
                    ctx.fill(cx + 7 + i, cy + 7 - i, cx + 8 + i, cy + 8 - i, col);
                }
            } else {
                int col = a.kind() == GrappleAim.KIND_SLING ? 0xFFFFC23A : a.assisted() ? 0xFF7FE2FF : 0xFFF2F6FF;
                int r = 7;
                for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                    int x = cx + sx * r, y = cy + sy * r;
                    ctx.fill(Math.min(x, x - sx * 3), y, Math.max(x, x - sx * 3) + 1, y + 1, col);
                    ctx.fill(x, Math.min(y, y - sy * 3), x + 1, Math.max(y, y - sy * 3) + 1, col);
                }
            }
        } else if (line.getKind() == GrappleLineEntity.KIND_SLING && SwingController.useHeld()) {
            float k = SwingController.slingCharge() / (float) GrappleConfig.SLING_CHARGE;
            int w = 34, x0 = cx - w / 2, y0 = cy + 12;
            ctx.fill(x0 - 1, y0 - 1, x0 + w + 1, y0 + 3, 0x88000000);
            ctx.fill(x0, y0, x0 + (int) (w * k), y0 + 2, k >= 1f ? 0xFFFFE27A : 0xFFFFB02E);
        }
        long since = c.world.getTime() - SwingController.hudComboTime;
        if (since >= 0 && since < 30 && SwingController.hudCombo > 0) {
            float a = MathHelper.clamp(1f - (since - 18) / 12f, 0f, 1f);
            int alpha = (int) (a * 255) << 24;
            int y = cy + 20 - (int) Math.min(6, since * 0.6f);
            ctx.drawCenteredTextWithShadow(c.textRenderer, Text.translatable("hud.grapple.combo", SwingController.hudCombo), cx, y, 0x00E8F4FF | alpha);
            if (SwingController.hudPerfect) {
                ctx.drawCenteredTextWithShadow(c.textRenderer, Text.translatable("hud.grapple.perfect"), cx, y + 10, 0x00FFD45A | alpha);
            }
        }
    }
}
