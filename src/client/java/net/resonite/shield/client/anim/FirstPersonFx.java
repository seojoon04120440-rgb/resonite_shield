package net.resonite.shield.client.anim;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.resonite.shield.network.ModPackets;

/**
 * 1인칭 방패 움직임 (1.1.4).
 * 바닐라는 방어(아이템 사용) 중에는 손 흔들기를 그리지 않아서, 1인칭에서 쉴드 배시·캐치가 아무 움직임 없이 보였다.
 * HeldItemRendererMixin 이 방패를 그리기 직전에 이 오프셋을 더한다.
 */
public final class FirstPersonFx {
    private FirstPersonFx() {}

    private static final float BASH_TICKS = 7f;
    private static final float CATCH_TICKS = 8f;
    private static float bashStart = -1000f;
    private static float catchStart = -1000f;
    private static float catchPower = 1f;

    private static float now(float tickDelta) {
        MinecraftClient c = MinecraftClient.getInstance();
        return c.world == null ? 0f : c.world.getTime() + tickDelta;
    }

    public static void onLocalAction(int animation) {
        float t = now(0f);
        switch (animation) {
            case ModPackets.ANIM_BASH -> bashStart = t;
            case ModPackets.ANIM_CATCH -> { catchStart = t; catchPower = 1.0f; }
            case ModPackets.ANIM_PERFECT_CATCH -> { catchStart = t; catchPower = 1.4f; }
            default -> { }
        }
    }

    /** @param rightHand 화면 오른쪽 손인지 (안쪽으로 비트는 방향에 씀) */
    public static void apply(MatrixStack matrices, boolean rightHand, float tickDelta) {
        float t = now(tickDelta);

        float b = (t - bashStart) / BASH_TICKS;
        if (b >= 0f && b < 1f) {
            // 빠르게 내밀고(0~25%) 천천히 거둬들임
            float k = b < 0.25f ? easeOut(b / 0.25f) : 1f - easeInOut((b - 0.25f) / 0.75f);
            float side = rightHand ? -1f : 1f;
            matrices.translate(0.06f * side * k, 0.04f * k, -0.42f * k);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-6f * k));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(8f * side * k));
        }

        float c = (t - catchStart) / CATCH_TICKS;
        if (c >= 0f && c < 1f) {
            // 받는 순간 손이 뒤로 밀렸다가 돌아옴
            float k = (1f - c) * (1f - c) * catchPower;
            matrices.translate(0f, -0.06f * k, 0.16f * k);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(5f * k));
        }
    }

    private static float easeOut(float x) {
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    private static float easeInOut(float x) {
        return x < 0.5f ? 4f * x * x * x : 1f - (float) Math.pow(-2f * x + 2f, 3) / 2f;
    }
}
