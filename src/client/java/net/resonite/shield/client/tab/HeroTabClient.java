package net.resonite.shield.client.tab;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.resonite.shield.registry.ModItems;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * 영웅 무기고 크리에이티브 탭을 장비별·재료 구역으로 나누고, 구역마다 비워 둔 줄에 배너(162×18 그림 + 이름)를 그린다.
 * 배치는 클라이언트 화면에서만 바꾼다 (검색 탭·다른 탭은 그대로).
 */
public final class HeroTabClient {
    private HeroTabClient() {}

    private static final int COLUMNS = HeroTabLayout.COLUMNS;
    private static final int VISIBLE_ROWS = 5;
    private static final int BANNER_W = 162, BANNER_H = 18;
    private static final int SCREEN_W = 195, SCREEN_H = 136;
    /** 칸보다는 위, 마우스에 든 아이템과 설명 창보다는 아래 */
    private static final float DEPTH = 150f;

    private static Field selectedTab;

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof CreativeInventoryScreen creative) {
                ScreenEvents.beforeRender(screen).register((s, ctx, mx, my, delta) -> arrange(creative));
                ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> draw(creative, ctx));
            }
        });
    }

    /** 지금 고른 탭 (CreativeInventoryScreen 의 정적 필드를 타입으로 찾아 읽는다: 실행 중 이름이 달라도 동작) */
    private static boolean selected() {
        try {
            if (selectedTab == null) {
                for (Field f : CreativeInventoryScreen.class.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) && f.getType() == ItemGroup.class) {
                        f.setAccessible(true);
                        selectedTab = f;
                        break;
                    }
                }
                if (selectedTab == null) return false;
            }
            return selectedTab.get(null) == Registries.ITEM_GROUP.get(ModItems.GROUP);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 바닐라가 목록을 새로 채우면(첫 칸에 아이템이 있으면) 구역 배치로 바꾼다. */
    private static void arrange(CreativeInventoryScreen screen) {
        if (!selected()) return;
        List<ItemStack> list = screen.getScreenHandler().itemList;
        if (list.isEmpty() || list.get(0).isEmpty()) return;
        List<ItemStack> arranged = HeroTabLayout.arrange(List.copyOf(list));
        list.clear();
        list.addAll(arranged);
        screen.getScreenHandler().scrollItems(0f);
    }

    private static void draw(CreativeInventoryScreen screen, DrawContext ctx) {
        if (!selected()) return;
        List<ItemStack> list = screen.getScreenHandler().itemList;
        List<Slot> slots = screen.getScreenHandler().slots;
        int first = firstRow(list, slots);
        if (first < 0) return;
        int left = (screen.width - SCREEN_W) / 2, top = (screen.height - SCREEN_H) / 2;
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int start = (first + row) * COLUMNS;
            // 배너 줄은 비어 있고, 바로 다음 줄에 그 구역의 첫 아이템이 있다
            if (start + COLUMNS >= list.size() || !list.get(start).isEmpty() || list.get(start + COLUMNS).isEmpty()) continue;
            HeroTabLayout.Section sec = HeroTabLayout.sectionOf(list.get(start + COLUMNS).getItem());
            Slot slot = slots.get(row * COLUMNS);
            int x = left + slot.x - 1, y = top + slot.y - 1;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, DEPTH);
            ctx.drawTexture(new Identifier("hero_arsenal", "textures/gui/tab_banner/" + sec.id() + ".png"), x, y, 0f, 0f,
                    BANNER_W, BANNER_H, BANNER_W, BANNER_H);
            ctx.getMatrices().translate(0, 0, 1);
            ctx.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, Text.translatable(sec.translationKey()),
                    x + BANNER_W / 2, y + 5, 0xFFFFF4D6);
            ctx.getMatrices().pop();
        }
    }

    /** 화면 맨 윗줄이 목록의 몇 번째 줄인지. 알 수 없으면 -1 */
    private static int firstRow(List<ItemStack> list, List<Slot> slots) {
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            ItemStack shown = slots.get(row * COLUMNS).getStack();
            if (shown.isEmpty()) continue;
            for (int i = 0; i < list.size(); i += COLUMNS) if (list.get(i) == shown) return i / COLUMNS - row;
        }
        return -1;
    }
}
