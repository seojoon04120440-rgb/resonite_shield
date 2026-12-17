package net.resonite.shield.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/**
 * 키 눌림을 직접 읽는다 (영웅 무기고의 모든 전용 키).
 * 마인크래프트는 같은 키에 묶인 바인딩 중 마지막 하나에만 입력을 넘겨서, JEI(R·U) 같은 다른 모드가
 * 같은 키를 쓰면 우리 키가 아예 안 눌린다. 그래서 바인딩에 지정된 실제 키의 상태를 GLFW 로 직접 보고
 * "이번 틱에 새로 눌림"을 판정한다. 한 틱에 한 번만 소비된다 (방패·커프·촉수가 같은 키를 나눠 쓰므로).
 */
public final class KeyEdge {
    private KeyEdge() {}

    /** 클라이언트 틱 카운터 (ResoniteShieldClient 의 첫 START 틱에서 증가) */
    public static long tick;

    private static final class State {
        long lastTick = -1;
        boolean prevDown, edge, consumed;
    }

    private static final Map<KeyBinding, State> STATES = new HashMap<>();

    private static boolean isDown(KeyBinding kb) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.currentScreen != null || c.getWindow() == null) return false;
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(kb);
        if (key == null || key.equals(InputUtil.UNKNOWN_KEY)) return false;
        long h = c.getWindow().getHandle();
        if (key.getCategory() == InputUtil.Type.MOUSE) return GLFW.glfwGetMouseButton(h, key.getCode()) == GLFW.GLFW_PRESS;
        if (key.getCategory() == InputUtil.Type.SCANCODE) return false;
        return InputUtil.isKeyPressed(h, key.getCode());
    }

    /** 지금 눌려 있나 (누르고 있는 동작용). 다른 키와 겹쳐도 실제 키 상태를 본다. */
    public static boolean held(KeyBinding kb) {
        return isDown(kb) || kb.isPressed();
    }

    /** 이번 틱에 새로 눌렸으면 true (한 번만). 바닐라 경로로 들어온 눌림도 함께 받는다. */
    public static boolean consume(KeyBinding kb) {
        State s = STATES.computeIfAbsent(kb, k -> new State());
        if (s.lastTick != tick) {
            boolean down = isDown(kb);
            boolean viaVanilla = false;
            while (kb.wasPressed()) viaVanilla = true;
            s.edge = (down && !s.prevDown) || viaVanilla;
            s.prevDown = down;
            s.lastTick = tick;
            s.consumed = false;
        }
        if (s.edge && !s.consumed) {
            s.consumed = true;
            return true;
        }
        return false;
    }
}
