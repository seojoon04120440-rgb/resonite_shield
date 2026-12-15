package net.gatering.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.gatering.GateConfig;
import net.gatering.item.GateRingItem;
import net.gatering.logic.GateLogic;
import net.gatering.network.GateNet;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 웨이포인트 창 (U).
 * 위: 이름 칸. 가운데: 10칸 목록 — 칸마다 [열기] [저장] [이름] [삭제].
 *   열기 = 눈앞에 그 장소로 가는 관문 / 저장 = 지금 위치를 이 칸에 (덮어쓰기) / 이름 = 위 이름 칸의 글자로 바꾸기 / 삭제
 * 아래: X Y Z 직접 입력 + [좌표로 열기] (같은 차원).
 * 목록은 손에 든 반지의 NBT 를 매 프레임 읽어 그린다 (서버가 바꾸면 바로 반영).
 */
public class GateScreen extends Screen {
    private TextFieldWidget name, fx, fy, fz;
    private int left, top;
    private static final int W = 330, ROW = 19;

    public GateScreen() {
        super(Text.translatable("gui.gate_ring.title"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(6, (height - (52 + GateConfig.WAYPOINT_SLOTS * ROW + 46)) / 2);
        name = new TextFieldWidget(textRenderer, left + 52, top + 18, 150, 16, Text.translatable("gui.gate_ring.name"));
        name.setMaxLength(24);
        name.setPlaceholder(Text.translatable("gui.gate_ring.name_hint").formatted(Formatting.DARK_GRAY));
        addDrawableChild(name);

        int bx = left + W - 4 * 34;
        for (int i = 0; i < GateConfig.WAYPOINT_SLOTS; i++) {
            final int slot = i;
            int y = top + 42 + i * ROW;
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.gate_ring.open"), b -> {
                send(GateLogic.WP_OPEN, slot, "", 0, 0, 0);
                close();
            }).dimensions(bx, y, 32, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.gate_ring.save"), b -> send(GateLogic.WP_SAVE, slot, name.getText(), 0, 0, 0))
                    .dimensions(bx + 34, y, 32, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.gate_ring.rename"), b -> send(GateLogic.WP_RENAME, slot, name.getText(), 0, 0, 0))
                    .dimensions(bx + 68, y, 32, 16).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.gate_ring.delete"), b -> send(GateLogic.WP_DELETE, slot, "", 0, 0, 0))
                    .dimensions(bx + 102, y, 32, 16).build());
        }

        int y = top + 48 + GateConfig.WAYPOINT_SLOTS * ROW;
        fx = coord(left + 18, y, client != null && client.player != null ? client.player.getBlockX() : 0);
        fy = coord(left + 92, y, client != null && client.player != null ? client.player.getBlockY() : 64);
        fz = coord(left + 166, y, client != null && client.player != null ? client.player.getBlockZ() : 0);
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.gate_ring.open_coords"), b -> {
            try {
                double x = Double.parseDouble(fx.getText().trim()), yy = Double.parseDouble(fy.getText().trim()), z = Double.parseDouble(fz.getText().trim());
                send(GateLogic.WP_OPEN_COORDS, 0, "", x + 0.5, yy, z + 0.5);
                close();
            } catch (NumberFormatException ex) {
                fx.setEditableColor(0xFF6060);
            }
        }).dimensions(left + 236, y - 1, W - 236, 18).build());
        setInitialFocus(name);
    }

    private TextFieldWidget coord(int x, int y, int value) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, 56, 16, Text.empty());
        f.setMaxLength(9);
        f.setText(Integer.toString(value));
        addDrawableChild(f);
        return f;
    }

    private void send(int op, int slot, String text, double x, double y, double z) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(op);
        buf.writeVarInt(slot);
        buf.writeString(text == null ? "" : text, 64);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        ClientPlayNetworking.send(GateNet.C2S_WAYPOINT, buf);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx);
        ctx.fill(left - 6, top - 4, left + W + 6, top + 52 + GateConfig.WAYPOINT_SLOTS * ROW + 30, 0xC0140C04);
        ctx.drawBorder(left - 6, top - 4, W + 12, 56 + GateConfig.WAYPOINT_SLOTS * ROW + 30, 0xFFE0A030);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, top + 2, 0xFFD27A);
        ctx.drawTextWithShadow(textRenderer, Text.translatable("gui.gate_ring.name"), left, top + 22, 0xE8D3A8);

        ItemStack ring = client == null || client.player == null ? ItemStack.EMPTY : GateRingItem.held(client.player);
        for (int i = 0; i < GateConfig.WAYPOINT_SLOTS; i++) {
            int y = top + 42 + i * ROW;
            if ((i & 1) == 0) ctx.fill(left - 2, y - 2, left + W + 2, y + ROW - 3, 0x30FFB040);
            GateRingItem.Waypoint wp = ring.isEmpty() ? null : GateRingItem.get(ring, i);
            String label = (i + 1) + ". ";
            if (wp == null) {
                ctx.drawTextWithShadow(textRenderer, Text.literal(label).append(Text.translatable("gui.gate_ring.empty")), left, y + 4, 0x8A7A66);
            } else {
                String dim = wp.dim().replace("minecraft:", "");
                String line = label + wp.name();
                String pos = String.format("%s %d %d %d", dim, (int) Math.floor(wp.x()), (int) Math.floor(wp.y()), (int) Math.floor(wp.z()));
                ctx.drawTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(line, 92)), left, y + 4, 0xFFD27A);
                ctx.drawTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(pos, 92)), left + 96, y + 4, 0xBFB2A0);
            }
        }
        int y = top + 48 + GateConfig.WAYPOINT_SLOTS * ROW;
        ctx.drawTextWithShadow(textRenderer, "X", left + 8, y + 4, 0xE8D3A8);
        ctx.drawTextWithShadow(textRenderer, "Y", left + 82, y + 4, 0xE8D3A8);
        ctx.drawTextWithShadow(textRenderer, "Z", left + 156, y + 4, 0xE8D3A8);
        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
